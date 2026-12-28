package me.parham1995.notes.navigation

import android.content.Intent
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import me.parham1995.notes.R
import me.parham1995.notes.data.Destination
import me.parham1995.notes.data.StartScreen
import me.parham1995.notes.feature.board.BoardScreen
import me.parham1995.notes.feature.browser.BrowserScreen
import me.parham1995.notes.feature.calendar.CalendarScreen
import me.parham1995.notes.feature.capture.CaptureActivity
import me.parham1995.notes.feature.dates.DatesAheadScreen
import me.parham1995.notes.feature.graph.GraphScreen
import me.parham1995.notes.feature.home.HomeActions
import me.parham1995.notes.feature.home.HomeScreen
import me.parham1995.notes.feature.inbox.InboxScreen
import me.parham1995.notes.feature.jobs.JobSearchScreen
import me.parham1995.notes.feature.note.NoteScreen
import me.parham1995.notes.feature.review.GuidedReviewScreen
import me.parham1995.notes.feature.search.SearchScreen
import me.parham1995.notes.feature.shopping.ShoppingScreen
import me.parham1995.notes.feature.ssh.SshScreen
import me.parham1995.notes.feature.sync.SettingsHomeScreen
import me.parham1995.notes.feature.sync.SettingsPageScreen
import me.parham1995.notes.feature.tags.TagsScreen
import me.parham1995.notes.feature.tags.TagsViewModel
import me.parham1995.notes.feature.tasks.TaskView
import me.parham1995.notes.feature.tasks.TasksScreen
import me.parham1995.notes.feature.tasks.TasksSegments
import me.parham1995.notes.feature.tasks.TasksViewModel
import me.parham1995.notes.feature.tasks.UpcomingScreen
import me.parham1995.notes.feature.today.TodayScreen
import me.parham1995.notes.feature.trackers.TrackersScreen
import me.parham1995.notes.feature.work.EpicsScreen
import me.parham1995.notes.obsidian.DrawerPlaces
import me.parham1995.notes.obsidian.Period
import me.parham1995.notes.obsidian.Place
import me.parham1995.notes.obsidian.PlaceLink
import me.parham1995.notes.obsidian.Places
import me.parham1995.notes.obsidian.SettingsPage
import me.parham1995.notes.ui.FocusChips
import me.parham1995.notes.ui.FullScreen
import me.parham1995.notes.ui.LocalFullScreen
import me.parham1995.notes.ui.LocalNavAnimatedVisibilityScope
import me.parham1995.notes.ui.LocalReading
import me.parham1995.notes.ui.LocalSharedTransitionScope
import me.parham1995.notes.ui.missingMessage

/**
 * Routes are type-safe and a note is addressed by its **id**, never its path.
 * Paths in a real vault contain spaces, `#`, and non-Latin script, and run past
 * 200 characters; encoding them into route arguments is a bug factory an
 * integer sidesteps.
 */
@Serializable
data class BrowseRoute(
    /**
     * Where in the tree to open. Empty is the vault root, which is what the
     * tab itself navigates to; a path is how a folder with no note of its own
     * is opened from somewhere else.
     */
    val path: String = "",
)

/**
 * The page for no note open, as the Mac shows one in a window with no tabs:
 * the start destination on a phone, and no tab's own. On an expanded window
 * the pane beside the list is the home page instead, so here the list pane
 * shows the browser rather than a second home.
 */
@Serializable
object HomeRoute

/** The Tasks tab, on [view] when a link names one (`ready`, `waiting`, `board`, `epics`); empty keeps the last. */
@Serializable
data class TasksRoute(
    val view: String = "",
)

/** Today (`redesign.md` in daftar-linux's `docs/specs/`, section 7), pushed above what opened it. */
@Serializable
object TodayRoute

/** The Inbox (`redesign.md`, section 3.4), pushed above what opened it. */
@Serializable
object InboxRoute

/** The next seven days (`redesign.md` in daftar-linux's `docs/specs/`, section 5), pushed above what opened it. */
@Serializable
object UpcomingRoute

/** The tasks as a board, pushed over the Tasks tab the way Tags is over Browse. */
@Serializable
object BoardRoute

/** The epics as a board (`work-items.md`, section 5.4), from the drawer, the tasks and `daftar://open?path=epics`. */
@Serializable
object EpicsRoute

/** The job search by stage (`job-board.md`), from the drawer, Today and `daftar://open?path=job-search`. */
@Serializable
object JobSearchRoute

/** The trackers (`trackers.md`), at [tracker]'s field when a widget's row asked for one. */
@Serializable
data class TrackersRoute(
    val tracker: String? = null,
)

/** The days the notes mark (`dates-ahead.md`), from the drawer, Today and `daftar://open?path=dates-ahead`. */
@Serializable
object DatesAheadRoute

/** The shopping list (`shopping-list.md`), from the drawer, its launcher shortcut and `daftar://open?path=shopping`. */
@Serializable
object ShoppingRoute

/** The late tasks one at a time, then the week ahead (`guided-review.md`), from the drawer and Today. */
@Serializable
object GuidedReviewRoute

@Serializable
object CalendarRoute

@Serializable
data class SearchRoute(
    /**
     * What to search for on arrival -- a bookmarked search, or one another app
     * asked for. Empty is the tab itself, which keeps whatever was typed last.
     */
    val query: String = "",
)

@Serializable
object SettingsRoute

@Serializable
object SshRoute

/**
 * One page of the settings (`redesign.md`, section 14), by its name, which is
 * stable across reordering; [highlight] is the key of a row a search chose.
 */
@Serializable
data class SettingsPageRoute(
    val page: String,
    val highlight: String? = null,
)

/**
 * The tags of a vault, or the notes under one tag when [tag] names it.
 *
 * [vaultId] is the vault a tag was tapped in, so a note from one vault never
 * lists another's; [TagsViewModel.ACTIVE_VAULT] means the one being browsed.
 */
@Serializable
data class TagsRoute(
    val tag: String = "",
    val vaultId: Long = TagsViewModel.ACTIVE_VAULT,
)

@Serializable
data class GraphRoute(
    val id: Long,
)

/**
 * Shows a note, in the single note destination there is.
 *
 * Notes are tabs now, so the back stack must not also keep a list of them --
 * two records of what is open disagree, and the one that wins is whichever
 * screen happens to still be composed. The symptom is a strip that says one
 * note is selected while the page below it shows another.
 *
 * Any note already on the stack is replaced, so there is exactly one note
 * screen and back leaves the reader rather than walking a second history.
 */
private fun NavController.openNote(
    id: Long,
    newTab: Boolean = false,
    fresh: Boolean = false,
    heading: String? = null,
    edit: Boolean = false,
    line: Int? = null,
) = navigate(NoteRoute(id, newTab, fresh, heading, edit, line)) {
    popUpTo<NoteRoute> { inclusive = true }
    launchSingleTop = true
}

/** The browser's root, as its tab would open it: for a vault just switched to. */
private fun NavController.browseRoot() =
    navigate(BrowseRoute()) {
        popUpTo(graph.findStartDestination().id)
        launchSingleTop = true
    }

/**
 * The search tab, asked to look for [query].
 *
 * Single-top, so a search already on screen takes the new query rather than
 * stacking a second search screen under the first.
 */
private fun NavController.search(query: String) = switchTab(SearchRoute(query), restore = false)

/**
 * Onto a tab's own screen the way the bar gets there: back to the start
 * destination first, keeping the tab being left as it was.
 *
 * Pushed on top instead -- a search from a link, a shortcut's screen -- the
 * stack held two tabs' roots at once, and the bar, which works out the tab in
 * use from the one root above the start, lit Tasks under a search. [restore]
 * brings back the tab as it was left; a search that carries its own query
 * does not want the old one back.
 */
private fun NavController.switchTab(
    route: Any,
    restore: Boolean = true,
) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = restore
}

@Serializable
data class NoteRoute(
    val id: Long,
    /**
     * Beside what is already open, rather than in place of it.
     *
     * Arriving from the browser or a search is starting a new thread of
     * reading, so it replaces what was being read -- otherwise a session's
     * worth of browsing leaves a row of twenty tabs nobody asked for. Holding
     * a row asks for the other thing.
     */
    val newTab: Boolean = false,
    /**
     * Whether the reader is being entered from outside it.
     *
     * The browser, a search result, a task and a launcher shortcut all start a
     * new thread of reading, so the tab they land in begins again at this note
     * and back returns to the list the note was picked from. A link followed
     * inside the reader -- a wikilink, a backlink, an entry in a folder note --
     * is the next step of the thread already being read, and pushes.
     */
    val fresh: Boolean = false,
    /** A heading to land on, for a bookmark that names one. */
    val heading: String? = null,
    /** Straight into the editor: a note just made from the creation menu. */
    val edit: Boolean = false,
    /** With [edit], the line (from 0) to put the editor's caret on: an Inbox item's first line. */
    val line: Int? = null,
)

internal data class Tab(
    /** The place's id (`redesign.md` in daftar-linux's `docs/specs/`, section 3.1, and Android's bar). */
    val id: String,
    val route: Any,
    @param:StringRes val label: Int,
    /** A Lucide name, so the bar matches the glyphs used everywhere else. */
    val icon: String,
)

/**
 * The four tabs of `redesign.md` (daftar-linux's `docs/specs/`, section 4.3),
 * in its order. Settings is the gear on Home's bar, and Calendar the button
 * beside it: Home's Today card already shows the day's meetings.
 */
internal fun barTabs(): List<Tab> =
    listOf(
        Tab("home", HomeRoute, R.string.home_title, "house"),
        Tab("tasks", TasksRoute(), R.string.tasks_title, "list-todo"),
        Tab("notes", BrowseRoute(), R.string.nav_notes, "folder-tree"),
        Tab("search", SearchRoute(), R.string.nav_search, "search"),
    )

/**
 * The tab a screen belongs to, whether it is the tab's own root or something
 * pushed on top of it -- Tags over the browser, a settings section over
 * Settings.
 *
 * Switching tabs always pops back to the start destination first, so the
 * stack is the start tab, at most one other tab's root, and whatever was
 * pushed on that. Asking the destination on screen cannot answer it: Tags
 * is no tab's route, the bar highlighted nothing, and a tap on Browse
 * restored the browser's saved stack with Tags still on top of it.
 */
internal fun <T> tabInUse(
    tabs: List<T>,
    start: T?,
    onStack: (T) -> Boolean,
): T? = tabs.firstOrNull { it != start && onStack(it) } ?: start

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun NotesNavHost(
    openScreen: StateFlow<String?> = MutableStateFlow(null),
    openNote: StateFlow<Long?> = MutableStateFlow(null),
    openLink: StateFlow<String?> = MutableStateFlow(null),
    startScreen: StartScreen = StartScreen.HOME,
) {
    val navController = rememberNavController()

    // Read once. A NavHost given a different start destination builds a new
    // graph, which resets the back stack: changing the setting in Settings
    // threw the person out of the screen they changed it in. The new choice
    // applies from the next launch, which is what a start screen is.
    val start = rememberSaveable { startScreen }

    // Whether launch has already decided where to be: either the note that was
    // being read has been reopened, or something outside the app asked for a
    // screen or a note of its own. Declared first because the requests below
    // settle it too.
    var resumed by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val jumps: JumpViewModel = hiltViewModel()
    val dailyPeriod by jumps.dailyPeriod.collectAsStateWithLifecycle()
    val resume: ResumeViewModel = hiltViewModel()

    // A note beside the list, or in place of it. An expanded window -- a
    // tablet, a phone on its side -- holds the note next to whatever it was
    // picked from; a phone upright navigates to it and back. The tabs are
    // the same either way; what differs is whether opening one is a
    // navigation.
    val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
    val twoPane = directive.maxHorizontalPartitions > 1
    // Read by the graph, which is built once and would otherwise keep the
    // value it was first composed with.
    val inTwoPanes = rememberUpdatedState(twoPane)
    var paneHeading by remember { mutableStateOf<String?>(null) }
    var paneEdit by remember { mutableStateOf(false) }
    var paneLine by remember { mutableStateOf<Int?>(null) }
    // The home page in the pane beside the list, over the tab that is open:
    // until the next note is opened, which closes it again.
    var paneHome by rememberSaveable { mutableStateOf(false) }
    // The list beside the note put away, for the note to have the width.
    var listHidden by rememberSaveable { mutableStateOf(false) }
    val open =
        Opening { id, newTab, fresh, heading, edit, line ->
            if (twoPane) {
                paneHome = false
                paneHeading = heading
                paneEdit = edit
                paneLine = line
                resume.openInPane(id, inNewTab = newTab, fresh = fresh)
            } else {
                navController.openNote(id, newTab = newTab, fresh = fresh, heading = heading, edit = edit, line = line)
            }
        }

    // Crossing the line between the two: a note being read stays on screen.
    // Narrow to wide, the note route comes off the stack and the pane shows
    // the same tab; wide to narrow, the tab being read is navigated to.
    var wasTwoPane by rememberSaveable { mutableStateOf(twoPane) }
    LaunchedEffect(twoPane) {
        if (twoPane == wasTwoPane) return@LaunchedEffect
        wasTwoPane = twoPane
        if (twoPane) {
            navController.popBackStack<NoteRoute>(inclusive = true)
        } else {
            resume.activeNote()?.let { navController.openNote(it) }
        }
    }

    // Today's daily note, found and never made: the app does not write notes,
    // so a day without one says where it would be and leaves it at that.
    fun openToday() =
        scope.launch {
            when (val found = jumps.today()) {
                is Destination.Note -> open.note(found.noteId, fresh = true)
                is Destination.NoDailyNote ->
                    snackbar.showSnackbar(resources.getString(found.period.missingMessage(), found.path))
                // A day is only ever a note or the lack of one.
                else -> Unit
            }
        }

    // A one-shot: consumed so that rotating the phone afterwards does not yank
    // the person back to wherever they were sent half an hour ago.
    val requested by openScreen.collectAsStateWithLifecycle()
    LaunchedEffect(requested) {
        val asked = requested
        if (asked != null && asked.startsWith(PLACE_PREFIX)) {
            resumed = true
            val message = openPlace(navController, asked.removePrefix(PLACE_PREFIX), resources)
            message?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
            (openScreen as? MutableStateFlow)?.value = null
            return@LaunchedEffect
        }
        if (asked != null && asked.startsWith(TRACKER_PREFIX)) {
            resumed = true
            navController.navigate(TrackersRoute(asked.removePrefix(TRACKER_PREFIX))) { launchSingleTop = true }
            (openScreen as? MutableStateFlow)?.value = null
            return@LaunchedEffect
        }
        if (requested == SCREEN_TODAY) {
            resumed = true
            openToday()
            (openScreen as? MutableStateFlow)?.value = null
            return@LaunchedEffect
        }
        if (requested == SCREEN_CALENDAR) {
            // No tab of its own any more: pushed above Home, as Upcoming is.
            resumed = true
            navController.navigate(CalendarRoute) { launchSingleTop = true }
            (openScreen as? MutableStateFlow)?.value = null
            return@LaunchedEffect
        }
        if (requested == SCREEN_VAULTS) {
            resumed = true
            navController.navigate(SettingsPageRoute(SettingsPage.VAULTS.name)) { launchSingleTop = true }
            (openScreen as? MutableStateFlow)?.value = null
            return@LaunchedEffect
        }
        val destination =
            when (requested) {
                "tasks" -> TasksRoute()
                "search" -> SearchRoute()
                else -> null
            }
        if (destination != null) {
            // Asked for by name, so reopening the last note on top of it would
            // bury exactly what was asked for.
            resumed = true
            navController.switchTab(destination)
            (openScreen as? MutableStateFlow)?.value = null
        }
    }

    val requestedNote by openNote.collectAsStateWithLifecycle()
    LaunchedEffect(requestedNote) {
        requestedNote?.let { id ->
            // A launcher shortcut or a widget: outside the reader, so it starts
            // its own thread rather than landing on the end of the last one.
            // The resume below steps aside: the tabs finish restoring after
            // this, and reopening the last note then replaced the one tapped.
            resumed = true
            open.note(id, fresh = true)
            (openNote as? MutableStateFlow)?.value = null
        }
    }
    // An obsidian:// link from another app, followed in the vault it names.
    // Whatever cannot be followed still opens the app, and says why.
    val requestedLink by openLink.collectAsStateWithLifecycle()
    LaunchedEffect(requestedLink) {
        val uri = requestedLink ?: return@LaunchedEffect
        resumed = true
        // Cleared only once the link has been followed. The link is this
        // effect's key: clearing it first recomposed, cancelled the effect in
        // the middle of looking the note up, and every link did nothing.
        val message =
            when (val found = jumps.follow(uri)) {
                is Destination.Note -> {
                    open.note(found.noteId, fresh = true, heading = found.heading)
                    null
                }
                is Destination.Search -> {
                    navController.search(found.query)
                    null
                }
                is Destination.Vault -> {
                    navController.browseRoot()
                    null
                }
                is Destination.UnknownNote -> {
                    navController.browseRoot()
                    resources.getString(R.string.link_unknown_note, found.file)
                }
                is Destination.UnknownVault -> resources.getString(R.string.link_unknown_vault, found.name)
                is Destination.NoDailyNote, null -> resources.getString(R.string.link_not_followed)
            }
        message?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
        (openLink as? MutableStateFlow)?.value = null
    }

    // Reopen the note that was being read, once and only at launch.
    //
    // The tabs are restored from storage asynchronously, so this waits for
    // that rather than guessing, and a saved flag keeps a rotation from
    // yanking someone back to a note they have since left. With nothing open
    // the start screen setting decides, as before.
    val restored by resume.restored.collectAsStateWithLifecycle()
    LaunchedEffect(restored) {
        if (!restored || resumed) return@LaunchedEffect
        resumed = true
        resume.activeNote()?.let { open.note(it) }
    }

    val tabs = barTabs()
    val todayCount by jumps.todayCount.collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    // The note screen is pushed on top of a tab rather than being one, so the
    // bar hides there and back returns to where the link was followed. The
    // graph is reached only from a note and goes back to it, so it belongs on
    // the same side of that line -- with the bar it flashes in for one screen
    // and offers a way out of the reader that back already is.
    val showBar =
        destination?.hasRoute(NoteRoute::class) != true &&
            destination?.hasRoute(GraphRoute::class) != true &&
            // Its answers are at the bottom, under the thumb, where the bar would be.
            destination?.hasRoute(GuidedReviewRoute::class) != true

    // Keyed on the entry on screen so it is asked again after every move. Null
    // until the NavHost below has set its graph: reading the graph before that
    // throws, and did, on every launch.
    val inUse =
        remember(backStackEntry, twoPane) {
            if (backStackEntry == null) return@remember null
            val start = navController.graph.findStartDestination()
            // Beside a note the list pane shows the browser in Home's place,
            // so Notes is lit there.
            val startTab =
                if (twoPane && start.hasRoute(HomeRoute::class)) {
                    tabs.first { it.route is BrowseRoute }
                } else {
                    tabs.firstOrNull { start.hasRoute(it.route::class) }
                }
            tabInUse(
                tabs = tabs,
                start = startTab,
            ) { tab -> runCatching { navController.getBackStackEntry(tab.route::class) }.isSuccess }
        }

    // Above the frame: a tap on the page hides the rail as well as the bars
    // over the note.
    val fullScreen = remember { FullScreen() }
    CompositionLocalProvider(LocalFullScreen provides fullScreen) {
        TabFrame(
            tabs =
                tabs.map { tab ->
                    TabEntry(
                        label = stringResource(tab.label),
                        icon = tab.icon,
                        selected = tab == inUse,
                        badge = if (tab.route == HomeRoute) todayCount else 0,
                        onClick = {
                            if (tab.route == HomeRoute && twoPane) {
                                // Beside the list, Home is the pane with no note.
                                paneHome = true
                            } else if (tab == inUse) {
                                // Already here: back to the tab's own root, the
                                // way every other app's bar answers a second tap.
                                navController.popBackStack(tab.route::class, inclusive = false)
                            } else {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                    )
                },
            showTabs = showBar && !fullScreen.on,
            railHidden = LocalReading.current.hideRail,
            onRailHidden = resume::setRailHidden,
            snackbar = snackbar,
        ) { placement ->
            // One layout for every element shared across a navigation -- a note's
            // title moving from the row it was tapped in to the bar above the
            // page -- so a destination asks for the scope rather than being given
            // it. Movable, so that the window growing or shrinking moves the
            // host between the pane and the whole screen without rebuilding it.
            val host =
                remember {
                    movableContentOf { modifier: Modifier ->
                        SharedTransitionLayout(modifier) {
                            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                                NavHost(
                                    navController = navController,
                                    startDestination =
                                        when (start) {
                                            StartScreen.HOME -> HomeRoute
                                            StartScreen.BROWSE -> BrowseRoute()
                                            StartScreen.TASKS -> TasksRoute()
                                            StartScreen.SEARCH -> SearchRoute()
                                        },
                                ) {
                                    graph(
                                        navController,
                                        open,
                                        dailyPeriod,
                                        paneEdit = { paneEdit },
                                        twoPane = { inTwoPanes.value },
                                        goHome = {
                                            if (inTwoPanes.value) {
                                                paneHome = true
                                            } else {
                                                navController.switchTab(HomeRoute)
                                            }
                                        },
                                    ) { openToday() }
                                }
                            }
                        }
                    }
                }
            if (!twoPane) {
                host(placement)
            } else {
                val tabs by resume.open.collectAsStateWithLifecycle()
                val navigator = rememberListDetailPaneScaffoldNavigator<Nothing>(scaffoldDirective = directive)
                // The note, or the home page with none open. Movable, so that
                // hiding the list beside it keeps the note as it is being read.
                val detail =
                    remember {
                        movableContentOf { noteId: Long?, listShown: Boolean ->
                            // Somewhere the list shows: the list comes back for it.
                            fun inList(go: () -> Unit) {
                                listHidden = false
                                fullScreen.on = false
                                go()
                            }
                            if (noteId == null) {
                                // No tab open: the home page, as an empty window is on the Mac.
                                HomeScreen(
                                    onOpenNote = { id, heading -> open.note(id, fresh = true, heading = heading) },
                                    onSearch = { inList { navController.search(it) } },
                                    actions =
                                        HomeActions(
                                            onOpenSettings = { inList { navController.navigate(SettingsRoute) } },
                                            onOpenCalendar = { inList { navController.navigate(CalendarRoute) } },
                                            onOpenUpcoming = { inList { navController.navigate(UpcomingRoute) } },
                                            onOpenToday = { inList { navController.navigate(TodayRoute) } },
                                            onOpenInbox = { inList { navController.navigate(InboxRoute) } },
                                            onOpenPlace = { inList { navController.openPlaceRow(it) } },
                                            onOpenFolder = { inList { navController.navigate(BrowseRoute(it)) } },
                                            onOpenEpics = { inList { navController.navigate(EpicsRoute) } },
                                            onToday = { openToday() },
                                            onOpenNew = { open.note(it, fresh = true, edit = true) },
                                        ),
                                )
                            } else {
                                NoteScreen(
                                    noteId = noteId,
                                    openInNewTab = false,
                                    heading = paneHeading,
                                    startEditing = paneEdit,
                                    editLine = paneLine,
                                    // Closing the last tab empties the pane; there
                                    // is nowhere to go back to from beside a list.
                                    onBack = {},
                                    onOpenGraph = { navController.navigate(GraphRoute(it)) },
                                    onOpenNote = { open.note(it) },
                                    onOpenFolder = { inList { navController.navigate(BrowseRoute(it)) } },
                                    onSearch = { inList { navController.search(it) } },
                                    onOpenTag = { vaultId, tag ->
                                        inList { navController.navigate(TagsRoute(tag, vaultId)) }
                                    },
                                    listShown = listShown,
                                    onToggleList = {
                                        if (listShown) listHidden = true else inList {}
                                    },
                                    onOpenEpics = { inList { navController.navigate(EpicsRoute) } },
                                    onOpenPlace = { inList { navController.openPlaceRow(it) } },
                                    onOpenSettings = { inList { navController.navigate(SettingsRoute) } },
                                )
                            }
                        }
                    }
                val noteId = tabs.current?.noteId?.takeUnless { paneHome }
                // The home page always has the list beside it: with no note
                // there is nothing to give the width to.
                val listShown = noteId == null || !(listHidden || fullScreen.on)
                if (listShown) {
                    ListDetailPaneScaffold(
                        directive = navigator.scaffoldDirective,
                        value = navigator.scaffoldValue,
                        modifier = placement,
                        listPane = { AnimatedPane { host(Modifier) } },
                        detailPane = { AnimatedPane { detail(noteId, true) } },
                    )
                } else {
                    Box(placement) {
                        // Still composed, at no size: the list's screens and
                        // where they were are kept for when it comes back.
                        host(Modifier.requiredSize(0.dp))
                        detail(noteId, false)
                    }
                }
            }
        }
    }
}

/** How a note is opened from a list: by navigating to it, or into the pane beside the list. */
private class Opening(
    private val open: (id: Long, newTab: Boolean, fresh: Boolean, heading: String?, edit: Boolean, line: Int?) -> Unit,
) {
    fun note(
        id: Long,
        newTab: Boolean = false,
        fresh: Boolean = false,
        heading: String? = null,
        edit: Boolean = false,
        line: Int? = null,
    ) = open(id, newTab, fresh, heading, edit, line)
}

/**
 * Opens the place [id] a `daftar://` link names (`redesign.md`, section
 * 3.7), and says what is to be said: a place this app has not built yet
 * opens Today with a notice naming it; an id no app knows opens nothing.
 */
private fun openPlace(
    navController: NavController,
    id: String,
    resources: android.content.res.Resources,
): String? =
    when (val link = Places.link(id)) {
        is PlaceLink.Open -> {
            when (link.place) {
                Place.UPCOMING -> navController.navigate(UpcomingRoute) { launchSingleTop = true }
                Place.TODAY -> navController.navigate(TodayRoute) { launchSingleTop = true }
                Place.INBOX -> navController.navigate(InboxRoute) { launchSingleTop = true }
                Place.JOB_SEARCH -> navController.navigate(JobSearchRoute) { launchSingleTop = true }
                Place.TRACKERS -> navController.navigate(TrackersRoute()) { launchSingleTop = true }
                Place.DATES_AHEAD -> navController.navigate(DatesAheadRoute) { launchSingleTop = true }
                Place.SHOPPING -> navController.navigate(ShoppingRoute) { launchSingleTop = true }
                Place.READY, Place.WAITING, Place.BOARD, Place.EPICS ->
                    navController.switchTab(
                        TasksRoute(link.place.id),
                        restore = false,
                    )
                else -> navController.switchTab(TasksRoute())
            }
            null
        }
        is PlaceLink.NotBuilt -> {
            navController.navigate(TodayRoute) { launchSingleTop = true }
            resources.getString(R.string.place_not_built, resources.getString(link.place.label()))
        }
        is PlaceLink.Unknown -> resources.getString(R.string.place_unknown, link.id)
    }

/**
 * The Tasks tab: the view the segments chose (`redesign.md`, section 4.3),
 * Ready and Waiting as lists, the board and the Epics board in place, each
 * with the segments and the focus under its top bar.
 */
@Composable
private fun TasksTab(
    navController: NavController,
    open: Opening,
) {
    val tasks: TasksViewModel = hiltViewModel()
    val view by tasks.view.collectAsStateWithLifecycle()
    val state by tasks.state.collectAsStateWithLifecycle()
    val header: @Composable () -> Unit = {
        Column {
            TasksSegments(view, onShow = tasks::show)
            FocusChips(state.places.areas.areas, state.places.focus, onFocus = tasks::setFocus)
        }
    }
    when (view) {
        TaskView.BOARD ->
            BoardScreen(
                onBack = null,
                onOpenNote = { id, heading -> open.note(id, fresh = true, heading = heading) },
                header = header,
            )
        TaskView.EPICS ->
            EpicsScreen(
                onBack = null,
                onOpenNote = { open.note(it, fresh = true) },
                onOpenNew = { open.note(it, fresh = true, edit = true) },
                header = header,
            )
        TaskView.READY, TaskView.WAITING ->
            TasksScreen(
                onOpenHeading = { id, heading -> open.note(id, fresh = true, heading = heading) },
                onOpenUpcoming = { navController.navigate(UpcomingRoute) { launchSingleTop = true } },
                viewModel = tasks,
            )
    }
}

/** A row of the drawer's places, by its id: its own screen, or the Tasks tab. */
private fun NavController.openPlaceRow(id: String) {
    when (id) {
        Place.INBOX.id -> navigate(InboxRoute) { launchSingleTop = true }
        Place.TODAY.id -> navigate(TodayRoute) { launchSingleTop = true }
        Place.UPCOMING.id -> navigate(UpcomingRoute) { launchSingleTop = true }
        Place.JOB_SEARCH.id -> navigate(JobSearchRoute) { launchSingleTop = true }
        Place.TRACKERS.id -> navigate(TrackersRoute()) { launchSingleTop = true }
        Place.DATES_AHEAD.id -> navigate(DatesAheadRoute) { launchSingleTop = true }
        Place.SHOPPING.id -> navigate(ShoppingRoute) { launchSingleTop = true }
        DrawerPlaces.REVIEW_LATE -> navigate(GuidedReviewRoute) { launchSingleTop = true }
        else -> switchTab(TasksRoute(), restore = false)
    }
}

/** A place's name, for a place the phone has not built yet. */
@StringRes
private fun Place.label(): Int =
    when (this) {
        Place.INBOX -> R.string.place_inbox
        Place.JOB_SEARCH -> R.string.place_job_search
        Place.REVIEW -> R.string.place_review
        Place.WEEKLY_REVIEW -> R.string.place_weekly_review
        Place.REVIEW_CARDS -> R.string.place_review_cards
        Place.UPDATES -> R.string.place_updates
        Place.TODAY -> R.string.tasks_view_today
        Place.UPCOMING -> R.string.upcoming_title
        Place.TASKS -> R.string.tasks_title
        Place.READY -> R.string.tasks_view_ready
        Place.WAITING -> R.string.tasks_view_waiting
        Place.BOARD -> R.string.board_title
        Place.EPICS -> R.string.epics_title
        Place.TRACKERS -> R.string.place_trackers
        Place.DATES_AHEAD -> R.string.place_dates_ahead
        Place.SHOPPING -> R.string.place_shopping
    }

/**
 * A destination that hands its own visibility down, so anything on it can
 * share an element with the screen before or after it.
 */
private inline fun <reified T : Any> NavGraphBuilder.screen(
    noinline content: @Composable (NavBackStackEntry) -> Unit,
) = composable<T> { entry ->
    CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) { content(entry) }
}

/** Every destination, with what each needs from the host. */
private fun NavGraphBuilder.graph(
    navController: NavController,
    open: Opening,
    dailyPeriod: Period,
    paneEdit: () -> Boolean,
    twoPane: () -> Boolean,
    goHome: () -> Unit,
    openToday: () -> Unit,
) {
    @Composable
    fun browser(initialPath: String) =
        BrowserScreen(
            initialPath = initialPath,
            onOpenNote = { open.note(it, fresh = true) },
            onOpenNoteInNewTab = { open.note(it, newTab = true) },
            onOpenAdvancedSettings = {
                navController.navigate(
                    SettingsPageRoute(SettingsPage.GENERAL.name),
                )
            },
            onOpenHeading = { id, heading -> open.note(id, fresh = true, heading = heading) },
            onSearch = { navController.search(it) },
            onToday = { openToday() },
            todayPeriod = dailyPeriod,
            onOpenTags = { navController.navigate(TagsRoute()) },
            onHome = goHome,
            onOpenNew = { open.note(it, fresh = true, edit = true) },
        )
    screen<HomeRoute> {
        if (twoPane()) {
            browser("")
        } else {
            HomeScreen(
                onOpenNote = { id, heading -> open.note(id, fresh = true, heading = heading) },
                onSearch = { navController.search(it) },
                actions =
                    HomeActions(
                        onOpenSettings = { navController.navigate(SettingsRoute) { launchSingleTop = true } },
                        onOpenCalendar = { navController.navigate(CalendarRoute) { launchSingleTop = true } },
                        onOpenUpcoming = { navController.navigate(UpcomingRoute) { launchSingleTop = true } },
                        onOpenToday = { navController.navigate(TodayRoute) { launchSingleTop = true } },
                        onOpenInbox = { navController.navigate(InboxRoute) { launchSingleTop = true } },
                        onOpenPlace = { navController.openPlaceRow(it) },
                        onOpenFolder = { navController.navigate(BrowseRoute(it)) },
                        onOpenEpics = { navController.navigate(EpicsRoute) { launchSingleTop = true } },
                        onToday = openToday,
                        onOpenNew = { open.note(it, fresh = true, edit = true) },
                    ),
            )
        }
    }
    screen<BrowseRoute> { entry -> browser(entry.toRoute<BrowseRoute>().path) }
    screen<TagsRoute> { entry ->
        val route = entry.toRoute<TagsRoute>()
        TagsScreen(
            tag = route.tag,
            vaultId = route.vaultId,
            onBack = { navController.popBackStack() },
            onOpenNote = { open.note(it, fresh = true) },
        )
    }
    screen<TasksRoute> { TasksTab(navController, open) }
    screen<TrackersRoute> { entry ->
        TrackersScreen(
            onBack = { navController.popBackStack() },
            onOpenHeading = { id, heading -> open.note(id, fresh = true, heading = heading) },
            asked = entry.toRoute<TrackersRoute>().tracker,
        )
    }
    screen<DatesAheadRoute> {
        DatesAheadScreen(
            onBack = { navController.popBackStack() },
            onOpenHeading = { id, heading -> open.note(id, fresh = true, heading = heading) },
        )
    }
    screen<ShoppingRoute> { ShoppingScreen(onBack = { navController.popBackStack() }) }
    screen<GuidedReviewRoute> {
        GuidedReviewScreen(
            onBack = { navController.popBackStack() },
            onOpenHeading = { id, heading -> open.note(id, fresh = true, heading = heading) },
        )
    }
    screen<TodayRoute> {
        TodayScreen(
            onBack = { navController.popBackStack() },
            onOpenHeading = { id, heading -> open.note(id, fresh = true, heading = heading) },
            onOpenNote = { open.note(it, fresh = true) },
            onOpenUpcoming = { navController.navigate(UpcomingRoute) { launchSingleTop = true } },
            onOpenPlace = { navController.openPlaceRow(it) },
            onOpenJobSearch = { navController.navigate(JobSearchRoute) { launchSingleTop = true } },
        )
    }
    screen<InboxRoute> {
        val context = LocalContext.current
        InboxScreen(
            onBack = { navController.popBackStack() },
            onOpenNote = { open.note(it, fresh = true) },
            onEditNote = { id, line -> open.note(id, fresh = true, edit = true, line = line) },
            onCapture = {
                context.startActivity(Intent(context, CaptureActivity::class.java).setAction(Intent.ACTION_VIEW))
            },
        )
    }
    screen<UpcomingRoute> {
        UpcomingScreen(
            onBack = { navController.popBackStack() },
            onOpenHeading = { id, heading -> open.note(id, fresh = true, heading = heading) },
        )
    }
    screen<JobSearchRoute> {
        JobSearchScreen(
            onBack = { navController.popBackStack() },
            onOpenNote = { open.note(it, fresh = true) },
            onOpenNew = { open.note(it, fresh = true, edit = true) },
        )
    }
    screen<EpicsRoute> {
        EpicsScreen(
            onBack = { navController.popBackStack() },
            onOpenNote = { open.note(it, fresh = true) },
            onOpenNew = { open.note(it, fresh = true, edit = true) },
        )
    }
    screen<BoardRoute> {
        BoardScreen(
            onBack = { navController.popBackStack() },
            // At the task's own heading: the nearest place in the note the
            // reader can be sent to by name.
            onOpenNote = { id, heading -> open.note(id, fresh = true, heading = heading) },
        )
    }
    screen<CalendarRoute> {
        CalendarScreen(
            onBack = { navController.popBackStack() },
            onOpenNote = { open.note(it, fresh = true) },
            onOpenSettings = { navController.navigate(SettingsPageRoute(SettingsPage.CALENDAR.name)) },
        )
    }
    screen<SearchRoute> { entry ->
        SearchScreen(
            initialQuery = entry.toRoute<SearchRoute>().query,
            onOpenNote = { open.note(it, fresh = true) },
            onOpenNoteInNewTab = { open.note(it, newTab = true) },
            onOpenNew = { open.note(it, fresh = true, edit = true) },
        )
    }
    screen<SettingsRoute> {
        SettingsHomeScreen(
            onOpenPage = { page, key -> navController.navigate(SettingsPageRoute(page.name, key)) },
        )
    }
    screen<SettingsPageRoute> { entry ->
        val route = entry.toRoute<SettingsPageRoute>()
        SettingsPageScreen(
            page = SettingsPage.entries.firstOrNull { it.name == route.page } ?: SettingsPage.GENERAL,
            highlight = route.highlight,
            onBack = { navController.popBackStack() },
            onManageSshKeys = { navController.navigate(SshRoute) },
        )
    }
    screen<GraphRoute> { entry ->
        GraphScreen(
            noteId = entry.toRoute<GraphRoute>().id,
            onBack = { navController.popBackStack() },
            onOpenNote = { open.note(it) },
        )
    }
    screen<SshRoute> {
        SshScreen(onBack = { navController.popBackStack() })
    }
    screen<NoteRoute> { entry ->
        val route = entry.toRoute<NoteRoute>()
        NoteScreen(
            noteId = route.id,
            openInNewTab = route.newTab,
            fresh = route.fresh,
            heading = route.heading,
            startEditing = route.edit,
            editLine = route.line,
            onOpenGraph = { navController.navigate(GraphRoute(it)) },
            onBack = { navController.popBackStack() },
            onOpenNote = { open.note(it) },
            onOpenFolder = { navController.navigate(BrowseRoute(it)) },
            onSearch = { navController.search(it) },
            onOpenTag = { vaultId, tag -> navController.navigate(TagsRoute(tag, vaultId)) },
            onOpenEpics = { navController.navigate(EpicsRoute) { launchSingleTop = true } },
            onOpenPlace = { navController.openPlaceRow(it) },
            onOpenSettings = { navController.navigate(SettingsRoute) { launchSingleTop = true } },
        )
    }
}
