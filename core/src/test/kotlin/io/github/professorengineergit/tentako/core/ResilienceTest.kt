package io.github.professorengineergit.tentako.core

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class ResilienceTest {
    private val server = MockWebServer()
    private lateinit var dir: File
    private var now = 1_000_000L
    private lateinit var api: GitHubApi
    private lateinit var limits: RateLimits

    private val notification = """[{"id":"1","unread":true,"reason":"mention","updated_at":"2026-01-02T03:04:05Z",
        "subject":{"title":"Hi","type":"Issue","url":"https://api.github.com/repos/o/r/issues/1"},
        "repository":{"full_name":"o/r"}}]"""

    @Before fun setUp() {
        server.start()
        dir = Files.createTempDirectory("tentako").toFile()
        limits = RateLimits(isApi = { true }, clock = { now })
        val client = Http.client(File(dir, "http"), limits)
        api = GitHubApi({ "token" }, client, ResponseStore(File(dir, "store")), server.url("").toString().trimEnd('/'), clock = { now })
    }

    @After fun tearDown() {
        runCatching { server.close() }
        dir.deleteRecursively()
    }

    private fun ok(body: String) = MockResponse.Builder().code(200).body(body)
        .addHeader("Cache-Control", "private, max-age=0").addHeader("ETag", "\"v1\"").build()

    @Test fun unchangedAnswersAreRevalidatedWithTheETag() = runTest {
        server.enqueue(ok(notification))
        server.enqueue(MockResponse.Builder().code(304).addHeader("ETag", "\"v1\"").build())
        api.notifications(includeRead = true)
        val second = api.notifications(includeRead = true, refresh = true)
        server.takeRequest()
        assertEquals("\"v1\"", server.takeRequest().headers["If-None-Match"])
        assertEquals("Hi", second.value.single().title)
        assertNull(second.stale)
    }

    @Test fun searchesAreKeptButAlwaysAskedAgain() = runTest {
        fun search(title: String) = MockResponse.Builder().code(200).addHeader("Cache-Control", "no-cache")
            .body("""{"total_count":1,"items":[{"number":1,"title":"$title","state":"open","updated_at":"2026-01-02T03:04:05Z",
                "repository_url":"https://api.github.com/repos/o/r","html_url":"https://github.com/o/r/issues/1","user":{"login":"a"}}]}""").build()
        val path = "/search/issues?q=x"
        server.enqueue(search("one"))
        server.enqueue(search("two"))
        fun title(body: String) = body.substringAfter("title\":\"").substringBefore('"')
        assertEquals("one", api.read(path, parse = ::title).value)
        assertEquals("one", withContext(SavedOnly()) { api.read(path, parse = ::title) }.value)
        assertEquals("two", api.read(path, parse = ::title).value)
        server.close()
        val offline = api.read(path, refresh = true, parse = ::title)
        assertEquals("two", offline.value)
        assertEquals(Staleness.OFFLINE, offline.stale)
    }

    @Test fun withoutAConnectionTheSavedCopyIsShown() = runTest {
        server.enqueue(ok(notification))
        api.notifications(includeRead = true)
        server.close()
        val offline = api.notifications(includeRead = true, refresh = true)
        assertEquals(Staleness.OFFLINE, offline.stale)
        assertEquals("Hi", offline.value.single().title)
    }

    @Test fun withoutAConnectionAndNothingSavedItSaysOffline() = runTest {
        server.close()
        try {
            api.notifications(includeRead = true)
            fail()
        } catch (_: OfflineException) {
        }
    }

    @Test fun aUsedUpLimitStopsFurtherRequestsAndUsesTheSavedCopy() = runTest {
        server.enqueue(ok(notification))
        server.enqueue(
            MockResponse.Builder().code(403).body("""{"message":"API rate limit exceeded"}""")
                .addHeader("X-RateLimit-Limit", "60").addHeader("X-RateLimit-Remaining", "0")
                .addHeader("X-RateLimit-Reset", "${(now + 600_000) / 1000}").build(),
        )
        api.notifications(includeRead = true)
        val limited = api.notifications(includeRead = true, refresh = true)
        assertEquals(Staleness.RATE_LIMITED, limited.stale)
        val again = api.notifications(includeRead = true, refresh = true)
        assertEquals(Staleness.RATE_LIMITED, again.stale)
        assertEquals("no third request while blocked", 2, server.requestCount)
        try {
            api.thread("o/r", 1)
            fail()
        } catch (e: RateLimitException) {
            assertEquals(now + 600_000, e.resetAt)
        }
        now += 601_000
        server.enqueue(ok(notification))
        assertNull(api.notifications(includeRead = true, refresh = true).stale)
    }

    @Test fun aDroppedConnectionIsAskedAgain() = runTest {
        server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build())
        server.enqueue(ok(notification))
        assertEquals("Hi", api.notifications(includeRead = true).value.single().title)
        assertEquals(2, server.requestCount)
    }

    @Test fun aSecondaryLimitWithoutHintsPausesForAMinuteAndSaysSo() = runTest {
        server.enqueue(ok(notification))
        api.notifications(includeRead = true)
        var paused = 0
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { limits.paused.collect { paused++ } }
        server.enqueue(
            MockResponse.Builder().code(403)
                .body("""{"message":"You have exceeded a secondary rate limit. Please wait a few minutes before you try again."}""").build(),
        )
        assertEquals(Staleness.RATE_LIMITED, api.notifications(includeRead = true, refresh = true).stale)
        assertEquals(1, paused)
        // no request goes out during the pause
        assertEquals(Staleness.RATE_LIMITED, api.notifications(includeRead = true, refresh = true).stale)
        assertEquals(2, server.requestCount)
        now += 61_000
        server.enqueue(ok(notification))
        assertNull(api.notifications(includeRead = true, refresh = true).stale)
    }

    @Test fun theInboxLeavesOutWhatIsDoneOnGitHub() = runTest {
        for (read in listOf(true, false)) {
            server.enqueue(ok(notification))
            api.notifications(includeRead = read)
            val asked = server.takeRequest().url
            assertEquals("$read", asked.queryParameter("all"))
            assertEquals("false", asked.queryParameter("is_done"))
        }
    }

    @Test fun followsPages() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body(notification).addHeader("Link", "<${server.url("/next")}>; rel=\"next\"").build())
        server.enqueue(MockResponse.Builder().code(200).body(notification.replace("\"1\"", "\"2\"")).build())
        assertEquals(listOf("1", "2"), api.notifications(includeRead = true).value.map { it.id })
    }

    @Test fun graphqlFallsBackToTheLastAnswer() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body(
            """{"data":{"viewer":{"login":"me","contributionsCollection":{"contributionCalendar":{"totalContributions":3,
               "weeks":[{"contributionDays":[{"date":"2026-01-01","contributionCount":3,"contributionLevel":"FOURTH_QUARTILE"}]}]}}}}}""",
        ).build())
        assertEquals(4, api.contributions(null).value.weeks.single().single().level)
        server.close()
        val saved = api.contributions(null)
        assertEquals(Staleness.OFFLINE, saved.stale)
        assertEquals(3, saved.value.total)
    }

    @Test fun aBusyGitHubIsAskedAgain() = runTest {
        server.enqueue(MockResponse.Builder().code(503).body("""{"message":"No server is currently available to service your request."}""").build())
        server.enqueue(ok("""{"a":1}"""))
        val loaded = api.read("/repos/o/r") { it }
        assertEquals("""{"a":1}""", loaded.value)
        assertNull(loaded.stale)
        assertEquals(2, server.requestCount)
    }

    @Test fun whenGitHubStaysBusyTheSavedCopyIsShown() = runTest {
        server.enqueue(ok(notification))
        api.notifications(includeRead = true)
        repeat(3) { server.enqueue(MockResponse.Builder().code(503).body("""{"message":"busy"}""").build()) }
        val again = api.notifications(includeRead = true, refresh = true)
        assertEquals(Staleness.OFFLINE, again.stale)
        assertEquals("Hi", again.value.single().title)
        assertEquals(4, server.requestCount)
    }

    @Test fun aBusyGraphQlIsAskedAgainAndFallsBackToTheLastAnswer() = runTest {
        fun answer(login: String) = """{"data":{"viewer":{"login":"$login"}}}"""
        server.enqueue(ok(answer("me")))
        assertEquals(answer("me"), api.query("query { viewer { login } }", key = "viewer").value)
        server.enqueue(MockResponse.Builder().code(503).body("""{"message":"busy"}""").build())
        server.enqueue(ok(answer("you")))
        assertEquals(answer("you"), api.query("query { viewer { login } }", key = "viewer").value)
        repeat(3) { server.enqueue(MockResponse.Builder().code(503).body("""{"message":"busy"}""").build()) }
        val saved = api.query("query { viewer { login } }", key = "viewer")
        assertEquals(Staleness.OFFLINE, saved.stale)
        assertEquals(answer("you"), saved.value)
    }

    @Test fun badThreadIdsNeverReachTheNetwork() = runTest {
        try {
            api.markDone("1/../../user")
            fail()
        } catch (_: IllegalArgumentException) {
        }
        assertTrue(server.requestCount == 0)
    }

    @Test fun generalAccessOnlyAcceptsApiPaths() = runTest {
        for (path in listOf("https://evil.example/x", "//evil.example/x", "/repos/o/r/../../user", "/repos/o/r/%2e%2e/x", "relative")) {
            try {
                api.read(path) { it }
                fail("accepted $path")
            } catch (_: IllegalArgumentException) {
            }
        }
        assertEquals(0, server.requestCount)
        server.enqueue(ok("""{"a":1}"""))
        assertEquals("""{"a":1}""", api.read("/repos/o/r") { it }.value)
    }

    @Test fun failedGraphQlMutationsAreErrorsDespite200() = runTest {
        server.enqueue(ok("""{"data":null,"errors":[{"message":"Could not resolve to a node"}]}"""))
        try {
            api.write("POST", "/graphql", """{"query":"mutation { x }"}""")
            fail("accepted a failed mutation")
        } catch (e: GitHubException) {
            assertEquals(422, e.code)
            assertEquals("Could not resolve to a node", e.message)
        }
    }

    @Test fun theSavedCopyComesWithoutAskingGitHub() = runTest {
        try {
            withContext(SavedOnly()) { api.notifications(includeRead = true) }
            fail()
        } catch (_: NothingSaved) {
        }
        assertEquals(0, server.requestCount)
        server.enqueue(ok(notification))
        api.notifications(includeRead = true)
        val saved = withContext(SavedOnly()) { api.notifications(includeRead = true) }
        assertEquals("Hi", saved.value.single().title)
        assertEquals(1, server.requestCount)
    }

    @Test fun numberedPagesAreKnownInAdvance() {
        val link = """<https://x/c?per_page=100&page=2>; rel="next", <https://x/c?per_page=100&page=4>; rel="last""""
        assertEquals(listOf(2, 3, 4).map { "https://x/c?per_page=100&page=$it" }, GitHubApi.numberedPages(link, 10))
        assertEquals(2, GitHubApi.numberedPages(link, 3)?.size)
        assertNull(GitHubApi.numberedPages("""<https://x/c?after=abc>; rel="next"""", 10))
        assertNull(GitHubApi.numberedPages(null, 10))
    }

    @Test fun aWriteThatBreaksOffIsSentOnce() = runTest {
        server.enqueue(MockResponse.Builder().onRequestStart(mockwebserver3.SocketEffect.CloseSocket()).build())
        server.enqueue(ok("{}"))
        try {
            api.write("POST", "/repos/o/r/issues", "{}")
            fail()
        } catch (e: OfflineException) {
            assertTrue(e.sent)
        }
        assertEquals(1, server.requestCount)
    }

    @Test fun anUnreachableServerNeverGotTheWrite() = runTest {
        server.close()
        try {
            api.write("POST", "/repos/o/r/issues", "{}")
            fail()
        } catch (e: OfflineException) {
            assertEquals(false, e.sent)
        }
    }

    @Test fun aThreadThatMovedBetweenPagesIsListedOnce() = runTest {
        server.enqueue(ok(notification).newBuilder().addHeader("Link", "<${server.url("/notifications?page=2")}>; rel=\"next\"").build())
        server.enqueue(ok(notification))
        assertEquals(1, api.notifications(includeRead = true).value.size)
        assertEquals(2, server.requestCount)
    }

    @Test fun aVeryLongThreadKeepsItsNewestComments() = runTest {
        val asked = java.util.Collections.synchronizedList(mutableListOf<Int>())
        server.dispatcher = object : mockwebserver3.Dispatcher() {
            override fun dispatch(request: mockwebserver3.RecordedRequest): MockResponse {
                val url = request.url
                if (!url.encodedPath.endsWith("/comments")) return ok("""{"number":7,"title":"Long","state":"closed","state_reason":"duplicate","body":"b","created_at":"2026-01-02T03:04:05Z","html_url":"https://github.com/o/r/issues/7","user":{"login":"mona"}}""")
                val page = url.queryParameter("page")?.toInt() ?: 1
                asked += page
                fun at(n: Int, rel: String) = "<${url.newBuilder().setQueryParameter("page", "$n")}>; rel=\"$rel\""
                val body = """[{"id":$page,"body":"c$page","created_at":"2026-01-02T03:04:05Z","html_url":"","user":{"login":"mona"}}]"""
                return ok(body).newBuilder().apply { if (page < 15) addHeader("Link", at(page + 1, "next") + ", " + at(15, "last")) }.build()
            }
        }
        val thread = api.thread("o/r", 7).value
        assertEquals(listOf(1L) + (7L..15L), thread.comments.map { it.id })
        assertEquals(LeftOut(after = 1, count = 500), thread.leftOut)
        assertEquals(ItemState.NOT_PLANNED, thread.state)
        assertEquals(10, asked.size)
        val whole = api.thread("o/r", 7, whole = true).value
        assertEquals((1L..15L).toList(), whole.comments.map { it.id })
        assertNull(whole.leftOut)
    }
}
