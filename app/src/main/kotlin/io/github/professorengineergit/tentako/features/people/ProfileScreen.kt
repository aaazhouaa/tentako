package io.github.professorengineergit.tentako.features.people

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.professorengineergit.tentako.data.AppGraph
import io.github.professorengineergit.tentako.features.more.BlockDialog
import io.github.professorengineergit.tentako.features.more.BlockMenuItem
import io.github.professorengineergit.tentako.ui.listEnd
import io.github.professorengineergit.tentako.ui.underBars
import io.github.professorengineergit.tentako.features.more.MoreFeature
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.professorengineergit.tentako.R
import io.github.professorengineergit.tentako.ui.LocalCoveredEnd
import io.github.professorengineergit.tentako.ui.ToTop
import io.github.professorengineergit.tentako.core.Hosts
import io.github.professorengineergit.tentako.core.Loaded
import io.github.professorengineergit.tentako.features.issues.IssueIcons
import io.github.professorengineergit.tentako.features.repos.ReadableWidth
import io.github.professorengineergit.tentako.features.repos.repos
import io.github.professorengineergit.tentako.features.repos.RepoIcons
import io.github.professorengineergit.tentako.features.repos.compactCount
import io.github.professorengineergit.tentako.features.repos.shareText
import io.github.professorengineergit.tentako.ui.MainViewModel
import io.github.professorengineergit.tentako.ui.MarkdownFile
import io.github.professorengineergit.tentako.ui.ScreenScaffold
import io.github.professorengineergit.tentako.ui.SectionHeader
import io.github.professorengineergit.tentako.ui.TentakoIcons
import io.github.professorengineergit.tentako.ui.burstWhenOn
import io.github.professorengineergit.tentako.ui.grouped

/** user or org, decided by GitHub's answer */
@Composable
fun ProfileScreen(login: String, main: MainViewModel) {
    val loader = rememberLoader("profile:${login.lowercase()}") { PeopleApi.profile(login, it) }
    val state by loader.state.collectAsStateWithLifecycle()
    val profile = state.loaded?.value
    val options by PeopleSettings.state.collectAsStateWithLifecycle()
    // asked for together with the profile, not after it
    val readme = if (options.showProfileReadme && profile?.isOrganization != true) rememberReadme(login) else null
    if (options.showContributions && profile?.isOrganization != true) rememberContributions(login)
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var blocking by rememberSaveable { mutableStateOf(false) }
    if (blocking && profile != null) BlockDialog(profile.login) { blocking = false }
    val webUrl = profile?.url ?: "${Hosts.web}/$login"
    ScreenScaffold(
        login, main,
        actions = {
            IconButton(onClick = { shareText(context, webUrl) }) { Icon(Icons.Filled.Share, stringResource(R.string.share)) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.open_in_web)) }, onClick = { menu = false; main.webLink = webUrl })
                    if (profile != null && !profile.isOrganization && !profile.isViewer) {
                        if (!AppGraph.session.guest) BlockMenuItem(profile.login) { menu = false; blocking = it }
                        DropdownMenuItem(text = { Text(stringResource(R.string.more_report)) }, onClick = {
                            menu = false; main.webLink = "${Hosts.web}/contact/report-abuse?report=${profile.login}+%28user%29"
                        })
                    }
                }
            }
        },
    ) { padding ->
        LoadedBody(loader, main, webUrl, Modifier.underBars(padding), onRefresh = { readme?.load(true) }) { p -> ProfileBody(p, loader, readme, main) }
    }
}

@Composable
fun rememberReadme(login: String): Loader<String?> =
    rememberLoader("readme:${login.lowercase()}") { Loaded(PeopleApi.readme(login, it), System.currentTimeMillis(), null) }

/** about one screen of README, then the rest of the profile. nothing at all without one */
@Composable
fun ReadmeSection(login: String, readme: Loader<String?>, modifier: Modifier = Modifier) {
    val state by readme.state.collectAsStateWithLifecycle()
    val text = state.loaded?.value
    if (text.isNullOrBlank()) return
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    Column(modifier) {
        SectionHeader("README.md")
        Collapsible((window * 0.8f).coerceAtLeast(320.dp), Modifier.padding(horizontal = 20.dp)) {
            MarkdownFile(text, repository = "$login/$login")
        }
    }
}

@Composable
private fun ProfileBody(p: Profile, loader: Loader<Profile>, readme: Loader<String?>?, main: MainViewModel) {
    val options by PeopleSettings.state.collectAsStateWithLifecycle()
    val tag = "follow:${p.login}"
    OnSent(tag) { loader.load(true) }
    val pending = pendingWith(tag).lastOrNull { it.error == null }
    val following = pending?.let { it.method == "PUT" } ?: p.viewerIsFollowing
    val readable = Modifier.widthIn(max = ReadableWidth).fillMaxWidth()
    val list = rememberLazyListState()
    val follow: (@Composable () -> Unit)? =
        if (!p.isOrganization && !p.isViewer && (p.viewerCanFollow || p.viewerIsFollowing || PeopleApi.demo)) {
            { FollowButton(p, following, loader) }
        } else null
    val achievements: (@Composable () -> Unit)? = if (!p.isOrganization) {
        { AchievementsAction(p, main) }
    } else null
    val actions: (@Composable () -> Unit)? = if (follow != null || achievements != null) {
        {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                achievements?.invoke()
                follow?.invoke()
            }
        }
    } else null
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, horizontalAlignment = Alignment.CenterHorizontally, contentPadding = listEnd()) {
            item(key = "head") {
                Column(readable) {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProfileHeader(p, main, showLogin = false, extraFollowers = if (following == p.viewerIsFollowing) 0 else if (following) 1 else -1, action = actions)
                        FailedChanges(tag)
                    }
                    ProfileEntries(p, main, Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp))
                }
            }
            if (readme != null) item(key = "readme") { ReadmeSection(p.login, readme, readable) }
            if (p.pinned.isNotEmpty()) {
                item(key = "pinned") {
                    Column(readable) {
                        SectionHeader(stringResource(R.string.people_pinned))
                        PinnedCards(p.pinned, p.login, main, Modifier.padding(horizontal = 12.dp))
                    }
                }
            } else if (p.popular.isNotEmpty()) {
                // instead of pinned ones, as on github.com: together they show the same repositories twice
                item(key = "popular") { Box(readable) { SectionHeader(stringResource(R.string.people_popular)) } }
                itemsIndexed(p.popular, key = { _, it -> "popular:" + it.fullName }) { index, repo ->
                    Box(readable.grouped(index, p.popular.size)) { RepoRow(repo, main, owner = p.login) }
                }
            }
            if (!p.isOrganization && options.showContributions) {
                item(key = "contributions") {
                    ContributionSection(p.login, main) { graph ->
                        Column(readable) {
                            SectionHeader(stringResource(R.string.people_contributions_title))
                            Box(Modifier.padding(horizontal = 20.dp)) { graph() }
                        }
                    }
                }
            }
            if (!p.isOrganization) item(key = "orgs") { Box(readable) { OrganizationSection(p, p.isViewer, main) } }
        }
        ToTop(list, Modifier.align(Alignment.BottomEnd).padding(bottom = LocalCoveredEnd.current))
    }
}

private class ProfileEntry(val icon: ImageVector, val title: String, val count: Int? = null, val onClick: () -> Unit)

@Composable
private fun ProfileEntries(p: Profile, main: MainViewModel, modifier: Modifier = Modifier) {
    val entries = buildList {
        add(ProfileEntry(RepoIcons.Repo, stringResource(R.string.people_repositories), p.repositoryCount) { main.navigate(PeopleFeature.screen("repos", p.login)) })
        if (!p.isViewer) add(ProfileEntry(IssueIcons.Project, stringResource(R.string.people_projects)) { main.repos(listOf("projects", if (p.isOrganization) "org" else "user", p.login)) })
        if (p.isOrganization) {
            add(ProfileEntry(TentakoIcons.Accounts, stringResource(R.string.people_people)) { main.navigate(PeopleFeature.screen("members", p.login)) })
            if (p.viewerIsMember) add(ProfileEntry(RepoIcons.People, stringResource(R.string.people_teams)) { main.navigate(MoreFeature.screen("teams", p.login)) })
        } else {
            add(ProfileEntry(RepoIcons.Star, stringResource(R.string.people_starred), p.starredCount) { main.navigate(PeopleFeature.screen("starred", p.login)) })
            add(ProfileEntry(RepoIcons.Code, stringResource(R.string.people_gists), p.gistCount) { main.navigate(PeopleFeature.screen("gists", p.login)) })
        }
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        entries.forEach { ProfileEntryCell(it, Modifier.weight(1f)) }
    }
}

@Composable
private fun ProfileEntryCell(entry: ProfileEntry, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.clip(shape).border(1.dp, colors.outlineVariant, shape).clickable(onClick = entry.onClick).padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(entry.icon, null, Modifier.size(18.dp), tint = colors.primary)
        Text(
            listOfNotNull(entry.title, entry.count?.let { compactCount(it) }).joinToString(" "),
            style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelSmall.fontSize, stepSize = 0.5.sp),
        )
    }
}

/** says what is, not what a tap would do. optimistic; the change sits in the outbox for the undo window */
@Composable
private fun FollowButton(p: Profile, following: Boolean, loader: Loader<Profile>) {
    fun toggle() {
        val next = !following
        if (PeopleApi.demo) loader.edit { it.copy(viewerIsFollowing = next, followers = it.followers + if (next) 1 else -1) }
        sendFollow(p.login, next)
    }
    Box(Modifier.burstWhenOn(following)) {
        val shape = RoundedCornerShape(50)
        val padding = PaddingValues(horizontal = 16.dp)
        if (following) FilledTonalButton(onClick = ::toggle, shape = shape, contentPadding = padding) {
            Icon(TentakoIcons.Done, null, Modifier.size(18.dp))
            Text(stringResource(R.string.people_following_state), Modifier.padding(start = 8.dp), maxLines = 1)
        }
        else Button(onClick = ::toggle, shape = shape, contentPadding = padding) { Text(stringResource(R.string.people_follow), maxLines = 1) }
    }
}

@Composable
private fun AchievementsAction(p: Profile, main: MainViewModel) {
    OutlinedButton(
        onClick = { main.webLink = "${Hosts.web}/${p.login}?tab=achievements" },
        shape = RoundedCornerShape(50), contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        Icon(PeopleIcons.Trophy, null, Modifier.size(18.dp))
        Text(stringResource(R.string.people_achievements), Modifier.padding(start = 6.dp), maxLines = 1)
    }
}
