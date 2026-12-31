package io.github.professorengineergit.tentako.features.repos

import io.github.professorengineergit.tentako.features.people.PinnedDiscussions
import io.github.professorengineergit.tentako.features.issues.IssuesFeature
import io.github.professorengineergit.tentako.ui.fadingEdges
import io.github.professorengineergit.tentako.features.translate.TranslatedText
import androidx.compose.ui.platform.LocalWindowInfo
import io.github.professorengineergit.tentako.ui.TentakoLoader
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LeadingIconTab
import androidx.compose.material3.SecondaryScrollableTabRow
import io.github.professorengineergit.tentako.ui.oneLine
import io.github.professorengineergit.tentako.features.people.PeopleDemo
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Search
import io.github.professorengineergit.tentako.ui.PageButtons
import io.github.professorengineergit.tentako.ui.problem
import kotlinx.coroutines.CancellationException
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import io.github.professorengineergit.tentako.ui.LocalCoveredEnd
import io.github.professorengineergit.tentako.ui.underBars
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.draw.alpha
import io.github.professorengineergit.tentako.features.more.MoreFeature
import io.github.professorengineergit.tentako.features.more.OfflineChip
import io.github.professorengineergit.tentako.ui.ForkStep
import io.github.professorengineergit.tentako.ui.ForkScene
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import io.github.professorengineergit.tentako.background.ReleaseWatch
import io.github.professorengineergit.tentako.core.Hosts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowOverflow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.professorengineergit.tentako.R
import io.github.professorengineergit.tentako.ui.timeWithin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import io.github.professorengineergit.tentako.core.Loaded
import io.github.professorengineergit.tentako.data.AppGraph
import io.github.professorengineergit.tentako.ui.particleBurst
import io.github.professorengineergit.tentako.data.Freshness
import io.github.professorengineergit.tentako.data.Session
import io.github.professorengineergit.tentako.ui.GroupCard
import io.github.professorengineergit.tentako.ui.ProvideAnchors
import io.github.professorengineergit.tentako.ui.LocalScreenSettled
import io.github.professorengineergit.tentako.ui.LocalSettings
import io.github.professorengineergit.tentako.ui.MainViewModel
import io.github.professorengineergit.tentako.ui.MarkdownFile
import io.github.professorengineergit.tentako.ui.Route
import io.github.professorengineergit.tentako.ui.ScreenScaffold
import io.github.professorengineergit.tentako.ui.SectionHeader
import io.github.professorengineergit.tentako.ui.Snack
import io.github.professorengineergit.tentako.ui.Snacks
import io.github.professorengineergit.tentako.ui.Moments
import io.github.professorengineergit.tentako.ui.PopIcon
import io.github.professorengineergit.tentako.ui.burstWhenOn
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.RowScope
import io.github.professorengineergit.tentako.ui.TentakoIcons
import io.github.professorengineergit.tentako.ui.isDark
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private fun <T> now(value: T) = Loaded(value, System.currentTimeMillis(), null)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepoScreen(repo: String, main: MainViewModel) {
    val model: LoadModel<Repo> = viewModel(key = RepoModels.repoKey(repo)) { RepoModels.repo(repo) }
    val state by model.state.collectAsStateWithLifecycle()
    val repoSettings by ReposSettings.state.collectAsStateWithLifecycle()
    val loaded = state.loaded?.value
    val context = LocalContext.current
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Snacks.show(Snack(R.string.permission_denied))
    }
    var menu by remember { mutableStateOf(false) }
    var watchSheet by rememberSaveable { mutableStateOf(false) }
    var forkDialog by rememberSaveable { mutableStateOf(false) }
    var pulls by remember { mutableIntStateOf(0) }
    val session by AppGraph.session.state.collectAsStateWithLifecycle()
    val guest = session == Session.Kind.GUEST
    // whoever is here for the app wants to follow and report, not to fork
    val simple = LocalSettings.current.simple || guest
    val following by Apps.followed().collectAsStateWithLifecycle()
    val follow = rememberFollow()
    val star: LoadModel<Boolean> = viewModel(key = "repos:star:$repo:$guest") { LoadModel(autoLoad = false) { now(ReposSource.isStarred(repo)) } }
    val watch: LoadModel<WatchState> = viewModel(key = "repos:watch:$repo:$guest") { LoadModel(autoLoad = false) { now(ReposSource.watchState(repo)) } }
    val fork: LoadModel<Boolean> = viewModel(key = "repos:forked:$repo:$guest") { LoadModel(autoLoad = false) { now(ReposSource.forkedByMe(repo)) } }
    // the rest of the page follows the repo, so one tap does not send GitHub everything at once
    LaunchedEffect(loaded != null) {
        if (loaded == null || guest) return@LaunchedEffect
        listOf(star, watch, fork).forEach { if (it.state.value.loaded == null) it.load(false) }
    }
    val pending by AppGraph.outbox.state.collectAsStateWithLifecycle()
    val starState by star.state.collectAsStateWithLifecycle()
    val watchState by watch.state.collectAsStateWithLifecycle()
    val forkState by fork.state.collectAsStateWithLifecycle()
    val sent by Freshness.recent.collectAsStateWithLifecycle()
    val starred = rememberStarred(repo, load = false)
    // what GitHub has, without changes that still wait here
    val counted = ReposActions.shownStar(emptyList(), sent, repo, starState.loaded?.fetchedAt) ?: starState.loaded?.value
    val watching = ReposActions.shownWatch(pending, sent, repo, watchState.loaded?.fetchedAt) ?: watchState.loaded?.value
    val releaseSettings by ReleaseWatch.state.collectAsStateWithLifecycle()
    val releaseNotify = session == Session.Kind.ACCOUNT && repo in releaseSettings.repos
    val forked = forkState.loaded?.value == true ||
        pending.any { it.tag == ReposActions.forkTag(repo) && it.error == null } ||
        sent.any { it.item.tag == ReposActions.forkTag(repo) && it.at > (forkState.loaded?.fetchedAt ?: 0) }
    val me = if (AppGraph.session.demo) PeopleDemo.ME else AppGraph.login
    val scopes = remember(repo) { setOf(Freshness.repo(repo)) }
    if (!guest) {
        KeepFresh(star, scopes)
        KeepFresh(watch, scopes)
        KeepFresh(fork, scopes)
    }
    val scroll = rememberScrollState()
    val headerEnd = with(LocalDensity.current) { 64.dp.roundToPx() }
    // the page itself starts with the name
    val titled by remember(headerEnd) { derivedStateOf { scroll.value > headerEnd } }
    val title = loaded == null || titled

    // off the main thread: encoding the history and writing it would land in the middle of the opening animation
    LaunchedEffect(loaded?.fullName) { loaded?.let { withContext(Dispatchers.Default) { ReposHistory.visited(it) } } }
    io.github.professorengineergit.tentako.ui.PrefetchWhenIdle(loaded?.fullName) { owner ->
        val r = loaded ?: return@PrefetchWhenIdle
        if (r.hasIssues) io.github.professorengineergit.tentako.ui.Prefetch.issues(owner, repo)
    }

    /** changes need an account */
    fun change(action: () -> Unit) {
        if (guest) Snacks.show(Snack(R.string.repos_needs_account, action = R.string.guest_sign_in) { main.leaveGuest() }) else action()
    }

    ScreenScaffold(
        if (title) repo.substringAfter('/') else "", main, subtitle = if (title) repo.substringBefore('/') else null,
        // half the empty band under the icons, so the header starts closer to the bar
        barHeight = 44.dp,
        actions = {
            // GitHub looks into code for signed in people only
            if (!guest) IconButton(onClick = { main.repos(RepoPaths.search(SearchScope.CODE, "repo:$repo ")) }) { Icon(Icons.Outlined.Search, stringResource(R.string.repos_search_code)) }
            if (!narrowBar()) IconButton(onClick = { shareText(context, "${Hosts.web}/$repo") }) { Icon(Icons.Outlined.Share, stringResource(R.string.share)) }
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                val own = me != null && loaded?.owner.equals(me, ignoreCase = true)
                if (!simple && !own && !forked) DropdownMenuItem(text = { Text(stringResource(R.string.repos_fork)) }, onClick = {
                    menu = false
                    change { forkDialog = true }
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.copy_link)) }, onClick = {
                    menu = false
                    copyText(context, "link", "${Hosts.web}/$repo")
                })
                loaded?.defaultBranch?.let { branch ->
                    DropdownMenuItem(text = { Text(stringResource(R.string.repos_download_zip)) }, onClick = {
                        menu = false
                        val name = repo.substringAfter('/') + "-" + branch + ".zip"
                        if (Downloads.enqueue(context, Downloads.repoZip(repo, branch), name)) {
                            Snacks.show(Snack(R.string.repos_snack_downloading, listOf(name)))
                        } else main.webLink = "${Hosts.web}/$repo/archive/refs/heads/$branch.zip"
                    })
                }
                DropdownMenuItem(text = { Text(stringResource(R.string.more_activity)) }, onClick = {
                    menu = false
                    main.navigate(MoreFeature.screen(repo, "activity"))
                })
                if (!guest) DropdownMenuItem(text = { Text(stringResource(R.string.more_deployments)) }, onClick = {
                    menu = false
                    main.navigate(MoreFeature.screen(repo, "deployments"))
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.open_in_web)) }, onClick = {
                    menu = false
                    main.webLink = "${Hosts.web}/$repo"
                })
            }
        },
    ) { padding ->
        // also reloads counts and readme
        Loadable(
            model, Modifier.underBars(padding), onWeb = { main.webLink = "${Hosts.web}/$repo" }, scopes = scopes,
            onRefresh = {
                model.load(true)
                if (!guest) { star.load(true); watch.load(true); fork.load(true) }
                pulls++
            },
        ) { r ->
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= 720.dp
                val header: @Composable () -> Unit = {
                    // survives rotation, so a star still waiting here is not taken for a counted one
                    var atLoad by rememberSaveable(repo, model.loadedAt) { mutableStateOf<Boolean?>(null) }
                    if (atLoad == null && counted != null) atLoad = counted
                    val own = me != null && r.owner.equals(me, ignoreCase = true)
                    val watchKnown = guest || watching != null
                    val watchLabel = when (watching) {
                        WatchState.ALL -> R.string.repos_button_watching
                        WatchState.IGNORING -> R.string.repos_button_ignoring
                        else -> R.string.repos_button_watch
                    }
                    val watchAction: (@Composable () -> Unit)? = if (own || simple) null else {
                        {
                            IconButton(onClick = { if (watchKnown) change { watchSheet = true } else watch.load(true) }, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    if (releaseNotify) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                                    stringResource(if (watchKnown) watchLabel else R.string.repos_button_watch),
                                    tint = if (releaseNotify || (watching != null && watching != WatchState.IGNORING)) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                                )
                            }
                        }
                    }
                    val starKnown = guest || starred != null
                    val starAction: (@Composable () -> Unit)? = if (simple) null else {
                        {
                            IconButton(
                                onClick = { if (starKnown) change { ReposActions.star(repo, starred != true) } else star.load(true) },
                                enabled = starKnown || starState.problem != null,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    if (starred == true) RepoIcons.StarFilled else RepoIcons.Star,
                                    stringResource(if (starred == true) R.string.repos_unstar else R.string.repos_star),
                                    tint = if (starred == true) StarColor else LocalContentColor.current,
                                )
                            }
                        }
                    }
                    RepoHeader(
                        r, shownStars(r.stars, atLoad, starred), main, pulls, watchAction, starAction,
                        buttons = if (simple) {
                            { modifier, stacked ->
                                FollowButton(modifier, stacked, repo in following) { follow(repo) }
                                HeaderButton(TentakoIcons.Report, R.string.report_button, R.string.report_title, modifier, stacked) { main.navigate(IssuesFeature.screen(repo, "new")) }
                                StarButton(modifier, stacked, guest, starred, failed = starState.problem != null, onRetry = { star.load(true) }) { change { ReposActions.star(repo, starred != true) } }
                            }
                        } else null,
                    )
                    Entries(r, main, pulls)
                    if (repoSettings.showPinnedDiscussions && r.hasDiscussions) PinnedDiscussions(repo, main)
                    Column(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (r.topics.isNotEmpty()) TopicChips(r.fullName, r.topics) { topic ->
                            main.repos(RepoPaths.search(SearchScope.REPOSITORIES, "topic:$topic"))
                        }
                        LanguageBar(r.fullName, pulls)
                        Contributors(r.fullName, pulls) { main.repos(RepoPaths.section(r.fullName, RepoSection.CONTRIBUTORS)) }
                    }
                }
                if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        Column(Modifier.weight(0.42f).fillMaxSize().verticalScroll(scroll).padding(bottom = LocalCoveredEnd.current + 24.dp)) { header() }
                        val readmeScroll = rememberScrollState()
                        ProvideAnchors(readmeScroll, Modifier.weight(0.58f)) {
                            Column(Modifier.fillMaxSize().verticalScroll(readmeScroll).padding(end = 8.dp, bottom = LocalCoveredEnd.current + 24.dp)) { Readme(r, main, pulls) }
                            PageButtons(readmeScroll)
                        }
                    }
                } else {
                    ProvideAnchors(scroll) {
                        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = LocalCoveredEnd.current + 24.dp)) {
                            header()
                            Readme(r, main, pulls)
                        }
                        PageButtons(scroll)
                    }
                }
            }
        }
    }

    if (watchSheet) {
        WatchSheet(
            repo, watching, main,
            // nothing to tell guests and samples about
            releases = if (session == Session.Kind.ACCOUNT) releaseNotify else null,
            onReleases = {
                val on = ReleaseWatch.toggle(repo)
                if (on && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            },
            onDismiss = { watchSheet = false },
        ) { choice ->
            watchSheet = false
            if (choice != watching) {
                ReposActions.watch(repo, choice)
                if (AppGraph.session.demo) watch.edit { choice }
            }
        }
    }
    if (forkDialog) ForkDialog(repo, main) { forkDialog = false }
}

@Composable
private fun PulledWith(pulls: Int, model: LoadModel<*>) {
    val first = remember { pulls }
    LaunchedEffect(pulls) { if (pulls != first) model.load(true) }
}

val StarColor = androidx.compose.ui.graphics.Color(0xFFE3B341)
private val StarBurst = listOf(androidx.compose.ui.graphics.Color(0xFFF2CC60), StarColor, androidx.compose.ui.graphics.Color(0xFFDB8B3A), androidx.compose.ui.graphics.Color(0xFFE3B341))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepoHeader(
    r: Repo, stars: Int, main: MainViewModel, pulls: Int,
    watch: (@Composable () -> Unit)?, starAction: (@Composable () -> Unit)?,
    buttons: (@Composable RowScope.(Modifier, Boolean) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(r.owner, r.ownerAvatar, 44.dp, profile = true)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            r.fullName.substringAfter('/'),
                            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp), fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                        )
                        // each 36dp button pads its icon by 6dp; the overlap keeps the two icons as far apart as the name is from the bell
                        if (watch != null || starAction != null) CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 36.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                                watch?.invoke()
                                starAction?.invoke()
                            }
                        }
                    }
                    Text(
                        r.owner, style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp, lineHeight = 17.sp), color = colors.onSurfaceVariant,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { main.openLink("${Hosts.web}/${r.owner}") }.padding(vertical = 1.dp),
                    )
                }
            }
            // GitHub shows who starred or watches only to people with write access
            fun list(section: RepoSection) = { main.repos(RepoPaths.section(r.fullName, section)) }
            FlowRow(Modifier.padding(start = 44.dp + 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Count(pluralStringResource(R.plurals.repos_n_stars, stars, compactCount(stars)), list(RepoSection.STARGAZERS).takeIf { r.canPush })
                Count(pluralStringResource(R.plurals.repos_n_forks, r.forks, compactCount(r.forks)), list(RepoSection.FORKS).takeIf { r.forks > 0 })
                Count(pluralStringResource(R.plurals.repos_n_watchers, r.watchers, compactCount(r.watchers)), list(RepoSection.WATCHERS).takeIf { r.canPush })
            }
            if (buttons != null) HeaderButtons(buttons)
        }
        if (r.isPrivate || r.archived) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (r.isPrivate) Badge(stringResource(R.string.repos_private))
            if (r.archived) Badge(stringResource(R.string.repos_archived))
        }
        r.parent?.let { parent ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.repos_forked_from, parent), style = MaterialTheme.typography.bodySmall, color = colors.primary,
                    modifier = Modifier.clickable { main.repos(RepoPaths.repo(parent)) },
                )
                if (r.canPush && !r.archived) ForkSync(r, parent)
            }
        }
        r.description?.let { TranslatedText(it, style = MaterialTheme.typography.bodyLarge) }
        r.homepage?.let { site ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { main.openLink(if (site.startsWith("http")) site else "https://$site") }.padding(vertical = 4.dp)) {
                Icon(RepoIcons.Link, null, Modifier.size(16.dp), tint = colors.primary)
                Text(
                    site.removePrefix("https://").removePrefix("http://").removeSuffix("/"), style = MaterialTheme.typography.bodyMedium, color = colors.primary, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
        FactRow {
            r.license?.let { license ->
                val scope = rememberCoroutineScope()
                val context = LocalContext.current
                Box(
                    if (AppGraph.session.demo) Modifier else Modifier.clip(CircleShape).clickable {
                        scope.launch {
                            try {
                                main.repos(RepoPaths.code(r.fullName, CodeKind.BLOB, r.defaultBranch, ReposSource.licensePath(r.fullName)))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                val why = e.problem(context)
                                Snacks.show(Snack(why.text, listOfNotNull(why.arg)))
                            }
                        }
                    }.padding(vertical = 8.dp),
                ) { Stat(RepoIcons.Law, license) }
            }
            r.pushedAt?.let { Text(stringResource(R.string.repos_pushed, timeWithin(it)), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant) }
            OfflineChip(r.fullName, r.defaultBranch, main)
        }
    }
}

/** topics folded to one line until asked to show the rest */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopicChips(key: Any, topics: List<String>, onClick: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var expanded by rememberSaveable(key) { mutableStateOf(false) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        maxLines = if (expanded) Int.MAX_VALUE else 1,
        overflow = if (expanded) FlowRowOverflow.Clip else FlowRowOverflow.expandIndicator {
            TopicArrow(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.md_expand)) { expanded = true }
        },
    ) {
        topics.forEach { topic ->
            Text(
                topic, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                modifier = Modifier.clip(CircleShape).background(colors.surfaceContainerHigh)
                    .clickable { onClick(topic) }.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        if (expanded) TopicArrow(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.md_collapse)) { expanded = false }
    }
}

@Composable
private fun TopicArrow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Icon(
        icon, label, tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick).padding(3.dp).size(18.dp),
    )
}

/** "1.284 Sterne". [onClick] opens the list behind it */
@Composable
private fun Count(text: String, onClick: (() -> Unit)?) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp, lineHeight = 17.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
        modifier = Modifier.clip(CircleShape).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 4.dp),
    )
}

/** three equal buttons in one row. all put the sign over the label when one label, in any state, needs it */
@Composable
private fun HeaderButtons(buttons: @Composable RowScope.(Modifier, stacked: Boolean) -> Unit) {
    val labels = listOf(
        R.string.repos_button_star, R.string.repos_button_starred, R.string.repos_button_watch,
        R.string.repos_button_watching, R.string.repos_button_ignoring, R.string.repos_button_fork,
        R.string.apps_follow, R.string.apps_following, R.string.report_button,
    ).map { stringResource(it) }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val gap = 6.dp
    BoxWithConstraints(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
        val density = LocalDensity.current
        val widest = remember(labels, style, density) { with(density) { labels.maxOf { measurer.measure(it, style, maxLines = 1).size.width }.toDp() } }
        val stacked = widest + ButtonSign + ButtonGap + ButtonEdge * 2 + 2.dp > (maxWidth - gap * 2) / 3
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) { buttons(Modifier.weight(1f), stacked) }
    }
}

private val ButtonSign = 18.dp
private val ButtonGap = 4.dp
private val ButtonEdge = 8.dp

@Composable
private fun StarButton(modifier: Modifier, stacked: Boolean, guest: Boolean, starred: Boolean?, failed: Boolean, onRetry: () -> Unit, onClick: () -> Unit) {
    val known = guest || starred != null
    HeaderButton(
        null, if (!known) null else if (starred == true) R.string.repos_button_starred else R.string.repos_button_star,
        if (starred == true) R.string.repos_starred_button else R.string.repos_star,
        // gold dust when a star lands, the icon gives the feeling to it
        modifier.burstWhenOn(starred, StarBurst, haptic = false),
        stacked, on = starred == true, enabled = known || failed, onClick = if (known) onClick else onRetry,
        sign = { PopIcon(starred, RepoIcons.StarFilled, RepoIcons.Star, StarColor, LocalContentColor.current, null, ButtonSign, Moments.starSweep) },
    )
}

@Composable
private fun FollowButton(modifier: Modifier, stacked: Boolean, following: Boolean, onClick: () -> Unit) =
    HeaderButton(TentakoIcons.Apps, if (following) R.string.apps_following else R.string.apps_follow, if (following) R.string.apps_unfollow else R.string.apps_follow_full, modifier, stacked, on = following, onClick = onClick)

/** [label] is short, null while unknown. [full] is what it means, for TalkBack */
@Composable
private fun HeaderButton(
    icon: ImageVector?, label: Int?, full: Int, modifier: Modifier, stacked: Boolean, on: Boolean = false, enabled: Boolean = true,
    sign: @Composable () -> Unit = { Icon(icon!!, null, Modifier.size(ButtonSign)) }, onClick: () -> Unit,
) {
    val description = stringResource(full)
    val text: @Composable (Modifier) -> Unit = {
        val style = MaterialTheme.typography.labelLarge
        Text(
            if (label == null) "…" else stringResource(label), it.clearAndSetSemantics { contentDescription = description }, maxLines = 1, softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp), style = style,
        )
    }
    val padding = PaddingValues(horizontal = ButtonEdge, vertical = 8.dp)
    val content: @Composable RowScope.() -> Unit = {
        if (stacked) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            sign()
            text(Modifier)
        } else {
            sign()
            text(Modifier.padding(start = ButtonGap))
        }
    }
    Surface(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(12.dp),
        color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        modifier = modifier.semantics { role = Role.Button },
    ) {
        Row(
            Modifier.padding(padding).defaultMinSize(minHeight = 36.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, content = content,
        )
    }
}

@Composable
private fun languagesModel(repo: String): LoadModel<List<Pair<String, Long>>> = viewModel(key = "repos:languages:$repo") { LoadModel { ReposSource.languages(repo, it) } }

// one bar like github.com
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageBar(repo: String, pulls: Int) {
    val model = languagesModel(repo)
    PulledWith(pulls, model)
    val state by model.state.collectAsStateWithLifecycle()
    val languages = state.loaded?.value.orEmpty()
    val total = languages.sumOf { it.second }.toDouble()
    if (total <= 0) return
    val shown = languages.filter { it.second / total >= 0.005 }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape)) {
            shown.forEach { (name, bytes) -> Spacer(Modifier.weight((bytes / total).toFloat()).fillMaxSize().background(Languages.color(name))) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            shown.take(6).forEach { (name, bytes) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LanguageDot(name, 8.dp)
                    Text(
                        "$name ${share(bytes.toDouble() / total.toDouble())}", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }
    }
}

/** "2", or "30+" when there is more than one page of them */
internal fun peopleCount(people: List<Person>): String = if (people.size < ReposSource.PAGE) "${people.size}" else "${ReposSource.PAGE}+"

/** the ones with the most commits, by picture and name. The first page of the list behind it, so that one opens at once */
@Composable
private fun Contributors(repo: String, pulls: Int, onClick: () -> Unit) {
    val model: LoadModel<Chunk<Person>> = viewModel(key = "repos:contributors:$repo") { LoadModel { ReposSource.contributors(repo, 1, it) } }
    PulledWith(pulls, model)
    val state by model.state.collectAsStateWithLifecycle()
    val people = state.loaded?.value?.items.orEmpty()
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (people.isEmpty()) Icon(RepoIcons.People, null, Modifier.padding(6.dp).size(20.dp), tint = colors.onSurfaceVariant)
        else Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            people.take(4).forEach { Box(Modifier.background(colors.surface, CircleShape).padding(2.dp).clearAndSetSemantics {}) { Avatar(it.login, it.avatar, 28.dp) } }
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Row {
                Text(stringResource(R.string.repos_contributors), style = MaterialTheme.typography.labelLarge)
                if (people.isNotEmpty()) Text(peopleCount(people), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
            }
            if (people.isNotEmpty()) Text(
                people.take(10).joinToString { it.login }, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Entries(r: Repo, main: MainViewModel, pulls: Int) {
    val counts: LoadModel<Pair<Int, Int>?> = viewModel(key = RepoModels.countsKey(r.fullName)) { RepoModels.counts(r.fullName) }
    val countState by counts.state.collectAsStateWithLifecycle()
    KeepFresh(counts, remember(r.fullName) { setOf(Freshness.repo(r.fullName)) })
    PulledWith(pulls, counts)
    val (issues, pulls) = countState.loaded?.value ?: (null to null)
    val repo = r.fullName
    val web = "${Hosts.web}/$repo"
    val marks = CodeBookmarks.state.collectAsStateWithLifecycle().value.count { it.isIn(repo) }
    val items = buildList {
        add(Section(TentakoIcons.Release, stringResource(R.string.repos_releases)) { main.repos(RepoPaths.section(repo, RepoSection.RELEASES)) })
        add(Section(RepoIcons.Code, stringResource(R.string.repos_code), r.defaultBranch) { main.repos(RepoPaths.code(repo, CodeKind.TREE, r.defaultBranch)) })
        if (r.hasIssues) add(Section(TentakoIcons.IssueOpen, stringResource(R.string.repos_issues), issues?.let { menuCount(it) }) { main.navigate(Route.Screen("issues", listOf(repo, "issues"))) })
        if (marks > 0) add(Section(RepoIcons.Bookmark, stringResource(R.string.repos_bookmarks), "$marks") { main.repos(listOf("bookmarks", repo)) })
        add(Section(TentakoIcons.Commit, stringResource(R.string.repos_commits)) { main.repos(RepoPaths.code(repo, CodeKind.COMMITS, r.defaultBranch)) })
        add(Section(RepoIcons.Branch, stringResource(R.string.repos_branches)) { main.repos(RepoPaths.section(repo, RepoSection.BRANCHES)) })
        add(Section(RepoIcons.Tag, stringResource(R.string.repos_tags)) { main.repos(RepoPaths.section(repo, RepoSection.TAGS)) })
        if (r.hasPulls) add(Section(TentakoIcons.PullRequest, stringResource(R.string.repos_pulls), pulls?.let { menuCount(it) }) { main.repos(RepoPaths.section(repo, RepoSection.PULLS)) })
        add(Section(TentakoIcons.Checks, stringResource(R.string.repos_actions)) { main.navigate(Route.Screen("actions", listOf(repo))) })
        if (r.hasDiscussions) add(Section(TentakoIcons.Discussion, stringResource(R.string.repos_discussions)) { main.openLink("$web/discussions") })
        if (r.canPush) add(Section(io.github.professorengineergit.tentako.features.issues.IssueIcons.Project, stringResource(R.string.repos_projects)) { main.repos(listOf("projects", "repo", repo)) })
        if (r.hasWiki) add(Section(RepoIcons.Wiki, stringResource(R.string.repos_wiki)) { main.repos(listOf(repo, "wiki")) })
        add(Section(RepoIcons.Shield, stringResource(R.string.repos_security)) { main.repos(listOf(repo, "security")) })
        add(Section(RepoIcons.Graph, stringResource(R.string.repos_insights)) { main.repos(listOf(repo, "insights")) })
        if (r.isAdmin) add(Section(Icons.Outlined.Settings, stringResource(R.string.repos_settings_repo)) { main.repos(listOf(repo, "settings")) })
    }
    val bar = ReposSettings.state.collectAsStateWithLifecycle().value.sectionBar
    if (bar) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.title }) { item ->
                AssistChip(
                    onClick = item.onClick,
                    label = { Text(if (item.detail != null && item.icon != RepoIcons.Code) "${item.title} ${item.detail}" else item.title) },
                    leadingIcon = { Icon(item.icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) },
                    shape = RoundedCornerShape(50),
                )
            }
        }
    } else {

        GroupCard {
            EntryGrid(items)
        }
    }
}

private class Section(val icon: ImageVector, val title: String, val detail: String? = null, val onClick: () -> Unit)

/** 3 -> "3", 1234 -> "1.2k", 53199 -> "5.3w", in every language */
private fun menuCount(n: Int, locale: Locale = Locale.getDefault()): String {
    if (n < 1000) return n.toString()
    val (step, unit) = if (n < 10_000) 1_000L to "k" else 10_000L to "w"
    val tenths = n.toLong() * 10 / step
    val number = if (tenths % 10 == 0L) "${tenths / 10}" else DecimalFormat("0.#", DecimalFormatSymbols.getInstance(locale)).format(tenths / 10.0)
    return number + unit
}

@Composable
private fun EntryGrid(items: List<Section>) {
    if (items.isEmpty()) return
    val columns = 5
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { item -> EntryCell(item, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun EntryCell(item: Section, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = item.onClick).padding(horizontal = 2.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(item.icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        val colors = MaterialTheme.colorScheme
        Text(
            buildAnnotatedString {
                append(item.title)
                item.detail?.let {
                    append(" ")
                    withStyle(SpanStyle(color = colors.onSurfaceVariant)) { append(it) }
                }
            },
            style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelSmall.fontSize, stepSize = 0.5.sp),
        )
    }
}

private data class ReadmeKey(val repo: String, val branch: String, val dark: Boolean, val path: String, val text: String)

/** the last few, so a page one comes back to has its full height at once and the place in it is kept */
private val rewrittenReadmes = android.util.LruCache<ReadmeKey, String>(6)

/** the README and, like on the website, what belongs next to it */
@Composable
private fun Readme(r: Repo, main: MainViewModel, pulls: Int) {
    val model: LoadModel<Pair<String, String>?> = viewModel(key = RepoModels.readmeKey(r.fullName)) { RepoModels.readme(r.fullName) }
    val state by model.state.collectAsStateWithLifecycle()
    val more: LoadModel<List<Paper>> = viewModel(key = RepoModels.papersKey(r.fullName)) { RepoModels.papers(r.fullName, r.defaultBranch) }
    val papers = more.state.collectAsStateWithLifecycle().value.loaded?.value.orEmpty()
    KeepFresh(model, remember(r.fullName) { setOf(Freshness.repo(r.fullName)) })
    PulledWith(pulls, model)
    PulledWith(pulls, more)
    if (state.loaded == null) state.problem?.let { ProblemLine(it, Modifier.padding(top = 8.dp)) { model.load(true) } }
    // the README decides where things are, tabs that come before it would jump
    if (state.loaded == null && state.problem == null) return
    val readme = state.loaded?.value
    var chosen by rememberSaveable(r.fullName) { mutableStateOf<String?>(null) }
    var switched by rememberSaveable(r.fullName) { mutableStateOf(false) }
    val paper = papers.firstOrNull { it.path == chosen } ?: papers.firstOrNull().takeIf { readme == null }
    val path = paper?.path ?: readme?.first ?: return
    val open = { main.repos(RepoPaths.code(r.fullName, CodeKind.BLOB, r.defaultBranch, path)) }
    if (papers.isEmpty()) {
        Row(Modifier.padding(top = 8.dp).fillMaxWidth().clickable(onClick = open).padding(end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionHeader(path.substringAfterLast('/'), Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.padding(top = 10.dp).size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else PaperTabs(r, readme != null, papers, paper, open) { chosen = it?.path; switched = true }
    // a short text would let the page slide down and the tabs away from the finger
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    Box(if (switched) Modifier.heightIn(min = window) else Modifier) {
        Surface(
            shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).padding(bottom = 24.dp),
        ) {
            if (paper != null) key(paper.path) { PaperText(r, paper, pulls) }
            else if (readme != null) RepoMarkdown(r, readme.first, readme.second)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaperTabs(r: Repo, readme: Boolean, papers: List<Paper>, chosen: Paper?, onOpen: () -> Unit, onChoose: (Paper?) -> Unit) {
    val tabs = if (readme) listOf<Paper?>(null) + papers else papers
    val severalLicenses = papers.count { it.kind == PaperKind.LICENSE } > 1
    val scroll = rememberScrollState()
    Row(Modifier.padding(top = 16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SecondaryScrollableTabRow(
            tabs.indexOf(chosen).coerceAtLeast(0), Modifier.weight(1f).fadingEdges(scroll), scroll, containerColor = Color.Transparent, edgePadding = 12.dp, divider = {},
        ) {
            tabs.forEach { tab ->
                LeadingIconTab(
                    selected = tab == chosen, onClick = { onChoose(tab) },
                    text = { Text(paperTitle(r, tab, severalLicenses), maxLines = 1) },
                    icon = { Icon(paperIcon(tab), null, Modifier.size(18.dp)) },
                    selectedContentColor = MaterialTheme.colorScheme.primary, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onOpen, modifier = Modifier.padding(end = 8.dp)) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, stringResource(R.string.repos_open_file), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun paperTitle(r: Repo, paper: Paper?, severalLicenses: Boolean): String = when (paper?.kind) {
    null -> "README"
    PaperKind.CONDUCT -> stringResource(R.string.repos_conduct)
    PaperKind.CONTRIBUTING -> stringResource(R.string.repos_contributing)
    PaperKind.LICENSE -> when {
        severalLicenses -> paper.path
        r.license != null && r.license.length <= 14 -> stringResource(R.string.repos_license_named, r.license)
        else -> stringResource(R.string.repos_license)
    }
    PaperKind.SECURITY -> stringResource(R.string.repos_security)
}

private fun paperIcon(paper: Paper?): ImageVector = when (paper?.kind) {
    null -> RepoIcons.Book
    PaperKind.CONDUCT, PaperKind.CONTRIBUTING -> RepoIcons.People
    PaperKind.LICENSE -> RepoIcons.Law
    PaperKind.SECURITY -> RepoIcons.Shield
}

@Composable
private fun PaperText(r: Repo, paper: Paper, pulls: Int) {
    val model: LoadModel<String> = viewModel(key = "repos:paper:${r.fullName}:${paper.path}") { RepoModels.paper(r.fullName, r.defaultBranch, paper.path) }
    val state by model.state.collectAsStateWithLifecycle()
    PulledWith(pulls, model)
    val text = state.loaded?.value
    when {
        text == null -> state.problem?.let { ProblemLine(it, Modifier.padding(vertical = 8.dp)) { model.load(true) } }
            ?: Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) { TentakoLoader() }
        RepoPapers.isMarkdown(paper.path) -> RepoMarkdown(r, paper.path, text)
        else -> {
            val paragraphs = remember(text) { RepoPapers.paragraphs(text) }
            SelectionContainer {
                Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
                    paragraphs.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}

@Composable
private fun RepoMarkdown(r: Repo, path: String, source: String) {
    val dark = isDark(LocalSettings.current, isSystemInDarkTheme())
    val key = remember(r.fullName, r.defaultBranch, dark, path, source) { ReadmeKey(r.fullName, r.defaultBranch, dark, path, source) }
    val text by produceState(rewrittenReadmes[key], key) {
        value = rewrittenReadmes[key] ?: withContext(Dispatchers.Default) { ReadmeLinks.rewrite(key.text, key.repo, key.branch, path.substringBeforeLast('/', ""), dark) }.also { rewrittenReadmes.put(key, it) }
    }
    // the markdown is the heaviest part of the page: build it once the slide has arrived
    val settled by LocalScreenSettled.current
    if (settled) text?.let { MarkdownFile(it, Modifier.padding(16.dp), repository = null, title = r.description?.takeIf(String::isNotBlank)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WatchSheet(repo: String, current: WatchState?, main: MainViewModel, releases: Boolean?, onReleases: () -> Unit, onDismiss: () -> Unit, onChoose: (WatchState) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text(stringResource(R.string.repos_watch_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            listOf(
                Triple(WatchState.PARTICIPATING, R.string.repos_watch_participating, R.string.repos_watch_participating_text),
                Triple(WatchState.ALL, R.string.repos_watch_all, R.string.repos_watch_all_text),
                Triple(WatchState.IGNORING, R.string.repos_watch_ignore, R.string.repos_watch_ignore_text),
            ).forEach { (state, title, text) ->
                Row(
                    Modifier.fillMaxWidth().selectable(selected = current == state, role = Role.RadioButton) { onChoose(state) }.padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = current == state, onClick = null)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (releases != null) Row(
                Modifier.fillMaxWidth().toggleable(releases, role = Role.Switch) { onReleases() }.padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.rel_notify), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.repos_watch_releases_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(releases, onCheckedChange = null)
            }
            Row(
                Modifier.fillMaxWidth().clickable { onDismiss(); main.webLink = "${Hosts.web}/$repo" }.padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(TentakoIcons.OpenInNew, null, Modifier.size(24.dp).padding(2.dp))
                Column(Modifier.padding(start = 16.dp)) {
                    Text(stringResource(R.string.repos_watch_custom), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.repos_watch_custom_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// waits until GitHub finished the copy, then opens it
@Composable
private fun ForkDialog(repo: String, main: MainViewModel, onDismiss: () -> Unit) {
    var sending by rememberSaveable { mutableStateOf<String?>(null) }
    var step by rememberSaveable { mutableStateOf(ForkStep.READY) }
    var more by rememberSaveable { mutableStateOf(false) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf(repo.substringAfter('/')) }
    val scope = rememberCoroutineScope()
    val orgs = viewModel<LoadModel<List<Person>>>(key = "repos:orgs") { LoadModel { ReposSource.orgs(it) } }.state.collectAsStateWithLifecycle().value.loaded?.value.orEmpty().map { it.login }
    val source = repo.substringBefore('/')
    val me = if (AppGraph.session.demo) PeopleDemo.ME else AppGraph.login
    // nobody can have both the original and its fork
    val owners = (listOfNotNull(me) + orgs).filterNot { it.equals(source, ignoreCase = true) }
    val owner = chosen ?: owners.firstOrNull() ?: me
    val finalName = RepoNames.normalize(name)
    LaunchedEffect(sending) {
        val id = sending ?: return@LaunchedEffect
        if (settled(id)) {
            // GitHub picks another name when this one is taken
            val answer = AppGraph.outbox.results.value[id]
            val copy = answer?.let { runCatching { ReposJson.repo(it).fullName }.getOrNull() }
            step = ForkStep.DONE
            delay(FORK_DONE_MS)
            Snacks.show(Snack(R.string.repos_forked, listOf(copy ?: repo.substringAfter('/'))))
            onDismiss()
            if (copy != null) main.repos(RepoPaths.repo(copy))
        } else onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.repos_fork_title, repo)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!more || step != ForkStep.READY) ForkScene(step, Modifier.fillMaxWidth())
                // both keep their room, the dialog must not jump
                Box {
                    val shown = if (step == ForkStep.READY) R.string.repos_fork_text else if (step == ForkStep.DONE) R.string.repos_fork_done else R.string.repos_forking
                    listOf(R.string.repos_fork_text, R.string.repos_forking, R.string.repos_fork_done).forEach {
                        val foreign = owner.takeIf { _ -> it == R.string.repos_fork_text && owner != me }
                        Text(if (foreign != null) stringResource(R.string.repos_fork_text_org, foreign) else stringResource(it), if (it == shown) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier.alpha(0f).clearAndSetSemantics {})
                    }
                }
                if (step == ForkStep.READY) {
                    // who it will belong to is said before, changing it is one tap away
                    if (!more) Text(
                        stringResource(R.string.repos_fork_target, listOfNotNull(owner, finalName).joinToString("/")), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { more = true }.heightIn(min = 48.dp).wrapContentHeight(),
                    ) else {
                        var ownerMenu by remember { mutableStateOf(false) }
                        Box {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(enabled = owners.size > 1) { ownerMenu = true }.heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                owner?.let { Avatar(it, null, 28.dp, square = it != me) }
                                Text(owner ?: "…", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp).weight(1f))
                                if (owners.size > 1) Icon(RepoIcons.Down, stringResource(R.string.repos_owner))
                            }
                            DropdownMenu(ownerMenu, { ownerMenu = false }) {
                                owners.forEach { login ->
                                    DropdownMenuItem(text = { Text(login) }, leadingIcon = { Avatar(login, null, 24.dp, square = login != me) }, onClick = { chosen = login; ownerMenu = false })
                                }
                            }
                        }
                        OutlinedTextField(
                            name, { name = it.oneLine() }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.repos_repo_name)) },
                            isError = !RepoNames.isValid(finalName), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                            supportingText = if (finalName != name.trim() && RepoNames.isValid(finalName)) ({ Text(stringResource(R.string.repos_name_becomes, finalName)) }) else null,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = step == ForkStep.READY && RepoNames.isValid(finalName), onClick = {
                if (AppGraph.session.demo) scope.launch {
                    step = ForkStep.COPYING
                    delay(1_800)
                    step = ForkStep.DONE
                    delay(FORK_DONE_MS)
                    onDismiss()
                    Snacks.show(Snack(R.string.repos_demo_not_sent))
                } else {
                    sending = ReposActions.fork(repo, owner?.takeIf { it != me }, finalName.takeIf { it != repo.substringAfter('/') })?.id
                    if (sending != null) step = ForkStep.COPYING
                }
            }) { Text(stringResource(R.string.repos_fork)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}


/** long enough to see the new end light up */
private const val FORK_DONE_MS = 1_100L

/** false when it was refused or taken back */
private suspend fun settled(id: String): Boolean {
    val refused = AppGraph.outbox.state.first { items -> items.none { it.id == id } || items.any { it.id == id && it.error != null } }.any { it.id == id }
    return !refused && ReposEdits.delivered(id)
}

@Composable
private fun ForkSync(r: Repo, parent: String) {
    val colors = MaterialTheme.colorScheme
    var divergence by remember(r.fullName) { mutableStateOf<Pair<Int, Int>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var synced by remember { mutableIntStateOf(0) }
    var confirming by rememberSaveable(r.fullName) { mutableStateOf(false) }
    var sending by rememberSaveable(r.fullName) { mutableStateOf<String?>(null) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(r.fullName, reload) { divergence = ReposSource.parentDivergence(r.fullName, parent, r.defaultBranch, refresh = reload > 0) }
    LaunchedEffect(sending) {
        val id = sending ?: return@LaunchedEffect
        val done = settled(id)
        sending = null
        if (done) {
            synced++
            Snacks.show(Snack(R.string.repos_synced, listOf(parent)))
            delay(950)
            divergence = 0 to 0
            reload++
        } else haptics.performHapticFeedback(HapticFeedbackType.Reject)
    }
    val (ahead, behind) = divergence ?: return
    if (behind == 0) return
    Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.repos_divergence, ahead, behind),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = colors.onSurfaceVariant,
        )
        Icon(
            Icons.Outlined.Refresh, stringResource(R.string.repos_sync_fork),
            Modifier.padding(start = 10.dp).particleBurst(synced).size(20.dp).clickable(enabled = sending == null) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                confirming = true
            },
            tint = colors.primary,
        )
    }
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text(stringResource(R.string.repos_sync_fork)) },
        text = { Text(stringResource(R.string.repos_sync_confirm_text, parent)) },
        confirmButton = {
            TextButton(onClick = {
                confirming = false
                sending = ReposActions.syncFork(r.fullName, r.defaultBranch)?.id
                if (sending == null) { divergence = 0 to 0; Snacks.show(Snack(R.string.repos_synced, listOf(parent))) }
            }) { Text(stringResource(R.string.repos_sync_confirm)) }
        },
        dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun share(part: Double): String =
    java.text.NumberFormat.getPercentInstance().apply { minimumFractionDigits = 1; maximumFractionDigits = 1 }.format(part)
