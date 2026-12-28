package me.parham1995.notes.feature.home

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.TonightsNote
import me.parham1995.notes.data.calendar.TodayCalendar
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.feature.create.CreateActions
import me.parham1995.notes.feature.create.CreationViewModel
import me.parham1995.notes.feature.drawer.FileDrawerSheet
import me.parham1995.notes.feature.drawer.FileDrawerViewModel
import me.parham1995.notes.feature.today.TodayUiState
import me.parham1995.notes.feature.today.TodayViewModel
import me.parham1995.notes.feature.trackers.TrackersCard
import me.parham1995.notes.feature.trackers.TrackersUiState
import me.parham1995.notes.feature.trackers.TrackersViewModel
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.Inbox
import me.parham1995.notes.markdown.PageHeader
import me.parham1995.notes.obsidian.Beautitab
import me.parham1995.notes.obsidian.Home
import me.parham1995.notes.obsidian.PartOfDay
import me.parham1995.notes.obsidian.Place
import me.parham1995.notes.obsidian.Tracker
import me.parham1995.notes.ui.AutoDirection
import me.parham1995.notes.ui.SaidEffect
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.inPersianFont
import me.parham1995.notes.ui.inScript
import me.parham1995.notes.ui.summaryOf
import me.parham1995.notes.ui.text
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

/** Where the Home tab's own buttons go (`redesign.md` in daftar-linux's `docs/specs/`, section 4.3). */
class HomeActions(
    val onOpenSettings: () -> Unit,
    /** The calendar's agenda, which has no tab of its own. */
    val onOpenCalendar: () -> Unit,
    val onOpenUpcoming: () -> Unit,
    val onOpenToday: () -> Unit,
    val onOpenInbox: () -> Unit,
    /** A place of the drawer by its id (`redesign.md`, section 4.3). */
    val onOpenPlace: (String) -> Unit,
    val onOpenFolder: (String) -> Unit,
    val onOpenEpics: () -> Unit,
    val onToday: () -> Unit,
    /** A note just made from the creation menu, to open in the editor. */
    val onOpenNew: (Long) -> Unit,
)

/**
 * The page for no note open: the phone's start screen, and a tablet's pane
 * beside the list until a note is picked. It replaces Obsidian's Beautitab
 * new tab and follows its settings in the vault, as the Mac's home does.
 * The drawer button is at the start of its bar and Settings' gear at the
 * end, and the creation menu at the bottom end.
 */
@Composable
fun HomeScreen(
    onOpenNote: (id: Long, heading: String?) -> Unit,
    onSearch: (String) -> Unit,
    actions: HomeActions,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picture by viewModel.picture.collectAsStateWithLifecycle()
    val tonight by viewModel.tonight.collectAsStateWithLifecycle()
    val now by rememberMinute()
    val scope = rememberCoroutineScope()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val files: FileDrawerViewModel = hiltViewModel()
    val drawerState by files.state.collectAsStateWithLifecycle()
    val creation: CreationViewModel = hiltViewModel()
    val creating by creation.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val said = creating.message?.text()
    LaunchedEffect(said) {
        said?.let {
            snackbar.showSnackbar(it)
            creation.dismissMessage()
        }
    }
    // The Today card's ticks, with Undo (`redesign.md`, section 7.8).
    val todayModel: TodayViewModel = hiltViewModel()
    val today by todayModel.state.collectAsStateWithLifecycle()
    val calendar by todayModel.calendar.collectAsStateWithLifecycle()
    SaidEffect(today.said, snackbar, onUndo = todayModel::undo, onShown = todayModel::dismiss)
    val trackersModel: TrackersViewModel = hiltViewModel()
    val trackers by trackersModel.state.collectAsStateWithLifecycle()
    SaidEffect(trackers.said, snackbar, onUndo = trackersModel::undo, onShown = trackersModel::dismiss)

    fun closeThen(action: () -> Unit) {
        scope.launch { drawer.close() }
        action()
    }
    // Back shuts the drawer before it leaves Home.
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    ModalNavigationDrawer(
        drawerState = drawer,
        // An edge swipe is the system back gesture; once open, a swipe shuts it.
        gesturesEnabled = drawer.isOpen,
        drawerContent = {
            FileDrawerSheet(
                state = drawerState,
                viewModel = files,
                onOpenNote = { id -> closeThen { onOpenNote(id, null) } },
                onOpenNoteInNewTab = { id -> closeThen { onOpenNote(id, null) } },
                onBrowseFolder = { path -> closeThen { actions.onOpenFolder(path) } },
                onOpenHeading = { id, heading -> closeThen { onOpenNote(id, heading) } },
                onSearch = { query -> closeThen { onSearch(query) } },
                onOpenEpics = { closeThen(actions.onOpenEpics) },
                onOpenPlace = { id -> closeThen { actions.onOpenPlace(id) } },
                onOpenSettings = { closeThen(actions.onOpenSettings) },
            )
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            HomePage(
                state = state,
                picture = picture,
                now = now,
                onOpenNote = onOpenNote,
                onSearch = onSearch,
                onOpenDrawer = { scope.launch { drawer.open() } },
                onOpenSettings = actions.onOpenSettings,
                onOpenCalendar = actions.onOpenCalendar,
                onOpenUpcoming = actions.onOpenUpcoming,
                tonight = tonight,
                onAnotherRead = viewModel::anotherRead,
                cards =
                    HomeTodayCards(
                        today = today,
                        calendar = calendar,
                        onOpenToday = actions.onOpenToday,
                        onOpenInbox = actions.onOpenInbox,
                        onComplete = todayModel::complete,
                        onFocus = todayModel::setFocus,
                    ),
                trackers = trackers,
                onOpenTrackers = { actions.onOpenPlace(Place.TRACKERS.id) },
                onLogTracker = { tracker, value -> trackersModel.log(tracker, trackers.today, value) },
            )
            CreateActions(
                state = creating,
                viewModel = creation,
                folder = "",
                onToday = actions.onToday,
                onOpenNew = actions.onOpenNew,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** The time, turned over at the top of each minute rather than polled. */
@Composable
private fun rememberMinute() =
    produceState(LocalDateTime.now()) {
        while (true) {
            val next = value.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)
            delay(ChronoUnit.MILLIS.between(LocalDateTime.now(), next).coerceAtLeast(0) + 1)
            value = LocalDateTime.now()
        }
    }

/** The page itself, given everything it shows. */
@Composable
internal fun HomePage(
    state: HomeUiState,
    picture: ImageBitmap?,
    now: LocalDateTime,
    onOpenNote: (id: Long, heading: String?) -> Unit,
    onSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** The drawer button at the start of the bar; null draws none. */
    onOpenDrawer: (() -> Unit)? = null,
    /** Settings' gear at the end of the bar; null draws none. */
    onOpenSettings: (() -> Unit)? = null,
    /** The calendar's button, before the gear; null draws none. */
    onOpenCalendar: (() -> Unit)? = null,
    onOpenUpcoming: () -> Unit = {},
    /** The Inbox and Today cards above Upcoming; null draws neither. */
    cards: HomeTodayCards? = null,
    /** The note to read tonight; null draws no card. */
    tonight: TonightsNote? = null,
    onAnotherRead: () -> Unit = {},
    /** The trackers asked for today, a card after Today's; none draws no card. */
    trackers: TrackersUiState = TrackersUiState(),
    onOpenTrackers: () -> Unit = {},
    onLogTracker: (Tracker, String) -> Unit = { _, _ -> },
) {
    val settings = state.settings
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag(HOME_TAG)) {
        if (picture != null) {
            Image(
                bitmap = picture,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().testTag(PICTURE_TAG),
            )
            Scrim()
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= WIDE
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        // At least the window's height, so a short page sits in its middle.
                        .heightIn(min = maxHeight)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            ) {
                if (settings.showTime || settings.showGreeting) Clock(settings, now, wide)
                Column(
                    Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (settings.showSearch) SearchField(onSearch)
                    tonight?.let { TonightCard(it, { onOpenNote(it.noteId, null) }, onAnotherRead) }
                    val lists =
                        listOfNotNull(
                            state.recent.takeIf { it.isNotEmpty() }?.let { recent ->
                                ListCard(
                                    title = stringResource(R.string.drawer_recent),
                                    icon = "clock",
                                    rows =
                                        recent.map {
                                            HomeRow(
                                                it.title.ifBlank { it.name },
                                                it.path.substringBeforeLast('/', ""),
                                            ) { onOpenNote(it.id, null) }
                                        },
                                )
                            },
                            state.bookmarks.takeIf { it.isNotEmpty() }?.let { marks ->
                                ListCard(
                                    title = stringResource(R.string.bookmarks_title),
                                    icon = "bookmark",
                                    rows =
                                        marks.map {
                                            HomeRow(
                                                it.title,
                                                it.heading.orEmpty(),
                                            ) { onOpenNote(it.noteId, it.heading) }
                                        },
                                )
                            },
                        )
                    if (wide && lists.size > 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            lists.forEach { NoteCard(it, Modifier.weight(1f)) }
                        }
                    } else {
                        lists.forEach { NoteCard(it, Modifier.fillMaxWidth()) }
                    }
                    cards?.let { home ->
                        val inbox =
                            home.today.places.inbox
                                ?.let(Inbox::items)
                        if (!inbox.isNullOrEmpty()) {
                            InboxCard(
                                HomeInbox(inbox.size, inbox.take(INBOX_SHOWN)),
                                home.onOpenInbox,
                            )
                        }
                        if (!home.today.loading) {
                            TodayHomeCard(
                                state = home.today,
                                calendar = home.calendar,
                                now = now.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
                                onOpen = home.onOpenToday,
                                onComplete = home.onComplete,
                                onFocus = home.onFocus,
                            )
                        }
                    }
                    TrackersCard(trackers, onOpenTrackers, onLogTracker)
                    state.upcoming?.let { UpcomingCard(it, onOpenUpcoming) }
                    state.quote?.let { QuoteCard(it) }
                }
            }
        }
        if (onOpenDrawer != null || onOpenSettings != null) {
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                onOpenDrawer?.let {
                    IconButton(onClick = it) {
                        LucideGlyph(
                            "panel-left",
                            size = 22.dp,
                            contentDescription = stringResource(R.string.drawer_title),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                onOpenCalendar?.let {
                    IconButton(onClick = it) {
                        LucideGlyph(
                            "calendar-days",
                            size = 22.dp,
                            contentDescription = stringResource(R.string.calendar_title),
                        )
                    }
                }
                onOpenSettings?.let {
                    IconButton(onClick = it) {
                        LucideGlyph(
                            "settings",
                            size = 22.dp,
                            contentDescription = stringResource(R.string.command_app_settings),
                        )
                    }
                }
            }
        }
    }
}

/** What Home's Inbox and Today cards show, and where they go. */
class HomeTodayCards(
    val today: TodayUiState,
    val calendar: TodayCalendar,
    val onOpenToday: () -> Unit,
    val onOpenInbox: () -> Unit,
    val onComplete: (TaskRow) -> Unit,
    val onFocus: (Focus?) -> Unit,
)

/** How many of the inbox's items its card shows. */
private const val INBOX_SHOWN = 3

/** What the next seven days hold, one line; a tap opens Upcoming. */
@Composable
private fun UpcomingCard(
    count: Int,
    onOpen: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = CARD_ALPHA),
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth().testTag(UPCOMING_CARD_TAG),
    ) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 16.dp).semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LucideGlyph(name = "calendar-clock", size = 16.dp, tint = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.upcoming_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                summaryOf(PageHeader.Page.Upcoming(count)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
        }
    }
}

/**
 * The page's own background colour over the picture, thin at the top and
 * thick at the bottom, so the time reads on a bright sky and the lists on
 * anything -- in either theme, because it is the theme's colour.
 */
@Composable
private fun Scrim() {
    val base = MaterialTheme.colorScheme.background
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(base.copy(alpha = 0.2f), base.copy(alpha = 0.35f), base.copy(alpha = 0.7f)),
                ),
            ),
    )
}

@Composable
private fun Clock(
    settings: Beautitab,
    now: LocalDateTime,
    wide: Boolean,
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val twentyFour = settings.twentyFourHour ?: DateFormat.is24HourFormat(context)
    // A glow of the page's own colour, as on the Mac: the scrim is thin at the
    // top, and a bright sky behind the time would otherwise wash it out.
    val glow = Shadow(MaterialTheme.colorScheme.background.copy(alpha = 0.7f), blurRadius = 16f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        if (settings.showTime) {
            Text(
                now.format(DateTimeFormatter.ofPattern(if (twentyFour) "HH:mm" else "h:mm a", locale)),
                style =
                    MaterialTheme.typography.displayLarge.copy(
                        fontSize = if (wide) 112.sp else 88.sp,
                        lineHeight = if (wide) 120.sp else 96.sp,
                        fontWeight = FontWeight.Light,
                        shadow = glow,
                    ),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                now.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)),
                style = MaterialTheme.typography.titleMedium.copy(shadow = glow),
                // Not the theme's faint variant: on a picture that was too faint to read.
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
            )
        }
        if (settings.showGreeting) {
            val part = PartOfDay.of(now.hour)
            Text(
                Home.greeting(settings.greetingText, stringResource(part.word), stringResource(part.greeting)),
                style =
                    MaterialTheme.typography.headlineSmall
                        .inScript()
                        .copy(shadow = glow),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = if (settings.showTime) 12.dp else 0.dp),
            )
        }
    }
}

/**
 * A field that hands what is typed to the search screen: the app's own
 * search is where words are found, so the page does not grow a second one.
 */
@Composable
private fun SearchField(onSearch: (String) -> Unit) {
    val text = rememberTextFieldState()
    val submit = {
        onSearch(text.text.trim().toString())
        text.clearText()
    }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = CARD_ALPHA),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            LucideGlyph(
                name = "search",
                size = 20.dp,
                contentDescription = stringResource(R.string.nav_search),
                modifier = Modifier.clip(CircleShape).clickable(onClick = submit),
            )
            Box(Modifier.weight(1f).padding(start = 12.dp)) {
                val style =
                    MaterialTheme.typography.bodyLarge.inScript().copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                if (text.text.isEmpty()) {
                    Text(
                        stringResource(R.string.home_search_hint),
                        style = style,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    state = text,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = style,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    onKeyboardAction = { submit() },
                    modifier = Modifier.fillMaxWidth().testTag(SEARCH_TAG),
                )
            }
        }
    }
}

private class HomeRow(
    val title: String,
    /** Faint after the title: the folder, or the heading a bookmark names. */
    val detail: String,
    val onClick: () -> Unit,
)

private class ListCard(
    val title: String,
    val icon: String,
    val rows: List<HomeRow>,
)

@Composable
private fun NoteCard(
    card: ListCard,
    modifier: Modifier,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = CARD_ALPHA),
        modifier = modifier,
    ) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 6.dp).semantics { heading() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LucideGlyph(name = card.icon, size = 16.dp, tint = MaterialTheme.colorScheme.primary)
                Text(
                    card.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            card.rows.forEach { row ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = row.onClick)
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        row.title,
                        style = MaterialTheme.typography.bodyLarge.inScript(),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (row.detail.isNotEmpty()) {
                        Text(
                            row.detail,
                            style = MaterialTheme.typography.bodySmall.inScript(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuoteCard(quote: Beautitab.Quote) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = CARD_ALPHA),
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    ) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Each line in its own direction and script: in a left-to-right
            // line, the marks of a Persian quote land at the wrong ends.
            // Persian has no italic, so it stays upright.
            AutoDirection(quote.text) {
                Text(
                    quote.quoted.inPersianFont(),
                    style = MaterialTheme.typography.titleMedium.inScript(),
                    fontStyle = if (quote.isRtl) FontStyle.Normal else FontStyle.Italic,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (quote.author.isNotEmpty()) {
                AutoDirection(quote.author) {
                    Text(
                        "— ${quote.author}".inPersianFont(),
                        style = MaterialTheme.typography.bodyMedium.inScript(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

private val PartOfDay.greeting: Int
    get() =
        when (this) {
            PartOfDay.MORNING -> R.string.home_good_morning
            PartOfDay.AFTERNOON -> R.string.home_good_afternoon
            PartOfDay.EVENING -> R.string.home_good_evening
        }

/** The part of the day as `{{greeting}}` in the person's own greeting says it. */
private val PartOfDay.word: Int
    get() =
        when (this) {
            PartOfDay.MORNING -> R.string.home_morning
            PartOfDay.AFTERNOON -> R.string.home_afternoon
            PartOfDay.EVENING -> R.string.home_evening
        }

/** Wide enough for the lists side by side and a larger clock: a tablet, or a phone on its side. */
private val WIDE = 600.dp

/** The cards let the picture through, a little. */
internal const val CARD_ALPHA = 0.82f

internal const val HOME_TAG = "home"
internal const val PICTURE_TAG = "home-picture"
internal const val SEARCH_TAG = "home-search"
internal const val UPCOMING_CARD_TAG = "home-upcoming"
