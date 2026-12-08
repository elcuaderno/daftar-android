package me.parham1995.notes.markdown

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * What a place says when it has nothing to show (`redesign.md` in
 * daftar-linux's `docs/specs/`, section 11): an icon, a title, one line, and
 * at most one action. The words are the spec's, said in English by [title]
 * and [line]; the app says the same [kind] with its own string resources, so
 * a Persian phone reads them in Persian, and a test holds the two together.
 *
 * [name] is the one text the state names (a query, a note, a task, a status
 * symbol, a folder), [count] its number and [day] its day, which [line] says
 * relative to [today].
 */
data class EmptyState(
    val kind: EmptyKind,
    val action: EmptyAction? = null,
    val name: String = "",
    val count: Int = 0,
    val day: LocalDate? = null,
    val today: LocalDate? = null,
    /** Ready's line: how many tasks wait on someone, said only when above 0. */
    val waiting: Int = 0,
    /** The board's note, where the state names a query too. */
    val note: String = "",
) {
    /** The place's icon key (section 11.3). */
    val icon: String get() = kind.icon

    val title: String
        get() =
            when (kind) {
                EmptyKind.DO_TODAY, EmptyKind.DO_TODAY_UNDATED -> "Nothing due today"
                EmptyKind.CALENDAR_NOT_SYNCED -> "Calendar not synced today"
                EmptyKind.NO_CALENDAR_CHOSEN -> "No calendar chosen"
                EmptyKind.UPCOMING -> "Nothing coming up"
                EmptyKind.READY -> "All clear"
                EmptyKind.WAITING, EmptyKind.WAITING_NO_STATUS -> "Nothing waiting"
                EmptyKind.BOARD_CHECKLISTS_MATCH, EmptyKind.BOARD_NOTE_FILTER, EmptyKind.BOARD_FILTER ->
                    "No task matches “$name”"
                EmptyKind.BOARD_NOTE -> "No open tasks in $name"
                EmptyKind.BOARD_ONLY_CHECKLISTS -> "No dated tasks"
                EmptyKind.BOARD_NOTHING_OPEN -> "Nothing open"
                EmptyKind.BOARD_NO_TASKS -> "No tasks"
                EmptyKind.EPICS -> "No epics"
                EmptyKind.EPICS_ALL_CLOSED -> "Every epic is closed"
                EmptyKind.JOB_SEARCH -> "No applications"
                EmptyKind.CARDS -> "No cards"
                EmptyKind.CARDS_NONE_DUE -> "No cards are due"
                EmptyKind.CARDS_DONE -> "Done for now"
                EmptyKind.SEARCH -> "No results for “$name”"
                EmptyKind.FIRST_RUN -> "Choose a vault"
                EmptyKind.NO_NOTES -> "This vault has no notes yet"
                EmptyKind.NOT_SYNCED -> "Not synced yet"
                EmptyKind.INBOX_ZERO -> "Inbox zero"
                EmptyKind.NO_INBOX -> "No inbox yet"
                EmptyKind.NARROWED -> "Nothing in $name"
                EmptyKind.SETTINGS_SEARCH -> "No setting matches “$name”"
            }

    val line: String
        get() =
            when (kind) {
                EmptyKind.DO_TODAY -> "Next: $name ${spoken(day)}."
                EmptyKind.DO_TODAY_UNDATED -> "No open task has a date."
                EmptyKind.CALENDAR_NOT_SYNCED ->
                    "There is no week note for today in $name/. Daftar on the phone writes it when it syncs."
                EmptyKind.NO_CALENDAR_CHOSEN ->
                    "Choose the phone's calendars and Daftar writes $name for the other devices."
                EmptyKind.UPCOMING -> "No open task is due or scheduled in the next 7 days."
                EmptyKind.READY ->
                    buildString {
                        append("No task can be started today.")
                        if (waiting > 0) append(" $waiting ${if (waiting == 1) "waits" else "wait"} on someone.")
                        day?.let { append(" The next starts ${spoken(it)}.") }
                    }
                EmptyKind.WAITING ->
                    "Mark a task [$name], or add [waiting:: Name] to it, to keep track of what others owe you."
                EmptyKind.WAITING_NO_STATUS -> "Add [waiting:: Name] to a task to keep track of what others owe you."
                EmptyKind.BOARD_CHECKLISTS_MATCH ->
                    "Checklist items do: the boxes with no date in notes outside the task folders."
                EmptyKind.BOARD_NOTE_FILTER -> "In $note. Clear the filter, or look in all notes."
                EmptyKind.BOARD_FILTER -> "Clear the filter to see every task."
                EmptyKind.BOARD_NOTE -> "The board is showing this note only."
                EmptyKind.BOARD_ONLY_CHECKLISTS ->
                    "The boxes with no date in notes outside the task folders are checklists, and are not shown."
                EmptyKind.BOARD_NOTHING_OPEN -> "Every task is done or cancelled."
                EmptyKind.BOARD_NO_TASKS -> "A task is a line like - [ ] Call Sara 📅 2026-11-02 in any note."
                EmptyKind.EPICS ->
                    "An epic is a note whose front matter has type: epic; its tasks name it, " +
                        "sit under a heading that links to it, or are in it."
                EmptyKind.EPICS_ALL_CLOSED ->
                    "$count closed ${if (count == 1) "epic is" else "epics are"} folded in Closed."
                EmptyKind.JOB_SEARCH ->
                    "An application is a note with a job_stage property, such as job_stage: applied."
                EmptyKind.CARDS -> "A card is a heading in $name, and its section is the answer."
                EmptyKind.CARDS_NONE_DUE -> "The next is due ${spoken(day)}."
                EmptyKind.CARDS_DONE -> "$count cards reviewed. The next is due ${spoken(day)}."
                EmptyKind.SEARCH -> "No note says these words."
                EmptyKind.FIRST_RUN -> "A vault is a folder of Markdown notes, usually a Git repository."
                EmptyKind.NO_NOTES -> "$name holds no Markdown file."
                EmptyKind.NOT_SYNCED -> "Pull down to sync, or wait for the first sync to finish."
                EmptyKind.INBOX_ZERO -> "Everything you captured has found its note."
                EmptyKind.NO_INBOX -> "Capture writes to $name, and each item waits here until it moves."
                EmptyKind.NARROWED -> "The focus shows $name only."
                EmptyKind.SETTINGS_SEARCH -> "A key Daftar has no control for may still be set in .daftar.toml."
            }

    /** [day] as the app says a day: `tomorrow`, else `Fri 4 Dec`. */
    private fun spoken(day: LocalDate?): String =
        when {
            day == null -> ""
            today != null && day == today.plusDays(1) -> "tomorrow"
            else -> day.format(SHORT_DAY)
        }

    private companion object {
        val SHORT_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    }
}

/** Each state of section 11.2, by the place and the case. */
enum class EmptyKind(
    val icon: String,
) {
    DO_TODAY("today"),
    DO_TODAY_UNDATED("today"),
    CALENDAR_NOT_SYNCED("calendar"),
    NO_CALENDAR_CHOSEN("calendar"),
    UPCOMING("upcoming"),
    READY("ready"),
    WAITING("waiting"),
    WAITING_NO_STATUS("waiting"),
    BOARD_CHECKLISTS_MATCH("board"),
    BOARD_NOTE_FILTER("board"),
    BOARD_FILTER("board"),
    BOARD_NOTE("board"),
    BOARD_ONLY_CHECKLISTS("board"),
    BOARD_NOTHING_OPEN("board"),
    BOARD_NO_TASKS("board"),
    EPICS("epics"),
    EPICS_ALL_CLOSED("epics"),
    JOB_SEARCH("jobs"),
    CARDS("cards"),
    CARDS_NONE_DUE("cards"),
    CARDS_DONE("cards"),
    SEARCH("search"),
    FIRST_RUN("vault"),
    NO_NOTES("vault"),
    NOT_SYNCED("vault"),
    INBOX_ZERO("inbox"),
    NO_INBOX("inbox"),

    /** A list the focus leaves empty; the icon is the place's own, which [EmptyState] does not know, so the list's. */
    NARROWED("ready"),
    SETTINGS_SEARCH("search"),
}

/** The one thing an empty state offers to do (section 11.1's closed set, as far as the phone has them). */
sealed interface EmptyAction {
    data object Capture : EmptyAction

    data object NewTask : EmptyAction

    /** The New note sheet in [folder] ("" the root), named [name] and starting with [text]. */
    data class NewNote(
        val folder: String = "",
        val text: String = "",
        val name: String = "",
    ) : EmptyAction

    data object NewEpicNote : EmptyAction

    data object ShowUpcoming : EmptyAction

    data object ShowAllNotes : EmptyAction

    data object ShowChecklists : EmptyAction

    data object ShowClosed : EmptyAction

    data object ClearFilter : EmptyAction

    data object SyncNow : EmptyAction

    data object ChooseCalendars : EmptyAction

    data object OpenVault : EmptyAction

    data object AddVault : EmptyAction

    data object SearchByMeaning : EmptyAction

    data object OpenWeeklyReview : EmptyAction

    data object Close : EmptyAction

    data object ClearFocus : EmptyAction

    data object OpenDaftarToml : EmptyAction
}

/**
 * The empty state of each place, from the facts it needs. [writable] false
 * is a vault that cannot be written now (read-only, or a credential that
 * cannot push): an action that would write is left out, and the state shows
 * no button (section 11.2's rules).
 */
object EmptyStates {
    /** Today's Do today with nothing due: the next dated open task, [next] with its [day], or none. */
    fun doToday(
        next: String?,
        day: LocalDate?,
        today: LocalDate,
    ): EmptyState =
        if (next != null && day != null) {
            EmptyState(EmptyKind.DO_TODAY, EmptyAction.ShowUpcoming, name = next, day = day, today = today)
        } else {
            EmptyState(EmptyKind.DO_TODAY_UNDATED, EmptyAction.ShowUpcoming)
        }

    /**
     * Today's meetings: null when the week note of today is there, else the
     * state for [folder] (`Calendar`). On Android with no calendar chosen
     * ([phone]) it asks to choose one and names [weekNote], the path it
     * would write.
     */
    fun calendar(
        weekNoteThere: Boolean,
        folder: String,
        phone: Boolean = false,
        weekNote: String = "",
    ): EmptyState? =
        when {
            weekNoteThere -> null
            phone -> EmptyState(EmptyKind.NO_CALENDAR_CHOSEN, EmptyAction.ChooseCalendars, name = weekNote)
            else -> EmptyState(EmptyKind.CALENDAR_NOT_SYNCED, EmptyAction.SyncNow, name = folder)
        }

    fun upcoming(writable: Boolean = true): EmptyState =
        EmptyState(
            EmptyKind.UPCOMING,
            EmptyAction.NewTask.takeIf {
                writable
            },
        )

    /**
     * Ready with nothing ready: [waiting] tasks wait on someone, and [next]
     * is the earliest `🛫` or `⏳` after [today] among the open tasks not on
     * hold.
     */
    fun ready(
        waiting: Int,
        next: LocalDate?,
        today: LocalDate,
    ): EmptyState = EmptyState(EmptyKind.READY, EmptyAction.ShowUpcoming, waiting = waiting, day = next, today = today)

    /** Waiting with nothing waiting; [onHold] is the vault's first `ON_HOLD` symbol, null with none. */
    fun waiting(
        onHold: Char?,
        writable: Boolean = true,
    ): EmptyState =
        if (onHold != null) {
            EmptyState(EmptyKind.WAITING, EmptyAction.NewTask.takeIf { writable }, name = onHold.toString())
        } else {
            EmptyState(EmptyKind.WAITING_NO_STATUS, EmptyAction.NewTask.takeIf { writable })
        }

    /**
     * The board with nothing to show (the Mac's `BoardView.emptyMessage`):
     * [query] as typed, [note] the one note chosen, [checklistsHidden] when
     * hidden checklists would match, [anyTask] and [anyOpen] the vault's.
     */
    fun board(
        query: String = "",
        note: String? = null,
        checklistsHidden: Boolean = false,
        anyTask: Boolean = true,
        anyOpen: Boolean = true,
        writable: Boolean = true,
    ): EmptyState {
        val q = query.trim()
        return when {
            q.isNotEmpty() && note == null && checklistsHidden ->
                EmptyState(EmptyKind.BOARD_CHECKLISTS_MATCH, EmptyAction.ShowChecklists, name = q)
            q.isNotEmpty() && note != null ->
                EmptyState(EmptyKind.BOARD_NOTE_FILTER, EmptyAction.ShowAllNotes, name = q, note = note)
            q.isNotEmpty() -> EmptyState(EmptyKind.BOARD_FILTER, EmptyAction.ClearFilter, name = q)
            note != null -> EmptyState(EmptyKind.BOARD_NOTE, EmptyAction.ShowAllNotes, name = note)
            checklistsHidden -> EmptyState(EmptyKind.BOARD_ONLY_CHECKLISTS, EmptyAction.ShowChecklists)
            anyTask && !anyOpen -> EmptyState(EmptyKind.BOARD_NOTHING_OPEN, EmptyAction.NewTask.takeIf { writable })
            else -> EmptyState(EmptyKind.BOARD_NO_TASKS, EmptyAction.NewTask.takeIf { writable })
        }
    }

    /** The Epics board: no epic note, or every epic [closed] and folded. */
    fun epics(
        closed: Int = 0,
        writable: Boolean = true,
    ): EmptyState =
        if (closed > 0) {
            EmptyState(EmptyKind.EPICS_ALL_CLOSED, EmptyAction.ShowClosed, count = closed)
        } else {
            EmptyState(EmptyKind.EPICS, EmptyAction.NewEpicNote.takeIf { writable })
        }

    /** The text a New Epic Note starts with: its type and the first of the vault's [epicStatuses]. */
    fun epicNoteText(epicStatuses: List<String>): String =
        "---\ntype: epic\nstatus: ${epicStatuses.firstOrNull().orEmpty()}\n---\n"

    /** Job Search with no application; its New Note starts as one applied [today]. */
    fun jobSearch(
        today: LocalDate,
        folder: String = "",
        writable: Boolean = true,
    ): EmptyState =
        EmptyState(
            EmptyKind.JOB_SEARCH,
            EmptyAction.NewNote(folder, "---\njob_stage: applied\njob_applied: $today\n---\n").takeIf { writable },
        )

    /**
     * Review Cards: no card in [deck], none due before [next], or a session
     * of [reviewed] cards just ended. [hasWeeklyReview] is whether the app
     * has the weekly review page to offer.
     */
    fun cards(
        deck: String,
        total: Int,
        next: LocalDate?,
        today: LocalDate,
        reviewed: Int? = null,
        hasWeeklyReview: Boolean = false,
    ): EmptyState {
        val review = EmptyAction.OpenWeeklyReview.takeIf { hasWeeklyReview }
        return when {
            reviewed != null ->
                EmptyState(
                    EmptyKind.CARDS_DONE,
                    EmptyAction.Close,
                    count = reviewed,
                    day = next,
                    today = today,
                )
            total == 0 -> EmptyState(EmptyKind.CARDS, review, name = deck)
            else -> EmptyState(EmptyKind.CARDS_NONE_DUE, review, day = next, today = today)
        }
    }

    /** A search for [query] that found nothing: by meaning where it is on, else a new note of that name. */
    fun search(
        query: String,
        meaning: Boolean,
        writable: Boolean = true,
    ): EmptyState {
        val q = query.trim()
        val action =
            when {
                meaning -> EmptyAction.SearchByMeaning
                writable -> EmptyAction.NewNote(name = q)
                else -> null
            }
        return EmptyState(EmptyKind.SEARCH, action, name = q)
    }

    /** No vault yet: the desktop opens one, the phone adds one. */
    fun firstRun(phone: Boolean): EmptyState =
        EmptyState(EmptyKind.FIRST_RUN, if (phone) EmptyAction.AddVault else EmptyAction.OpenVault)

    /** A vault, named [folder], whose index has no note. */
    fun noNotes(
        folder: String,
        writable: Boolean = true,
    ): EmptyState = EmptyState(EmptyKind.NO_NOTES, EmptyAction.NewNote().takeIf { writable }, name = folder)

    /**
     * The Inbox page with nothing in it (section 11.2): no item in the
     * inbox note, or no inbox note at all, which Capture writes to at
     * [path]. A vault that cannot be written offers no Capture.
     */
    fun inbox(
        exists: Boolean,
        path: String,
        writable: Boolean = true,
    ): EmptyState {
        val capture = EmptyAction.Capture.takeIf { writable }
        return if (exists) {
            EmptyState(
                EmptyKind.INBOX_ZERO,
                capture,
            )
        } else {
            EmptyState(EmptyKind.NO_INBOX, capture, name = path)
        }
    }

    /**
     * A list the focus on [area] leaves empty (section 6.4): `Nothing in
     * <area>`, with Clear Focus. Null when the list would be empty without
     * the focus too ([unfocusedEmpty]), which then says its own state.
     */
    fun narrowed(
        area: String,
        unfocusedEmpty: Boolean,
    ): EmptyState? = if (unfocusedEmpty) null else EmptyState(EmptyKind.NARROWED, EmptyAction.ClearFocus, name = area)

    /** The settings' search for [query] that found no row, with Open .daftar.toml. */
    fun settingsSearch(query: String): EmptyState =
        EmptyState(EmptyKind.SETTINGS_SEARCH, EmptyAction.OpenDaftarToml, name = query.trim())

    /** Android's Notes before the first sync has finished; the pull is the action. */
    fun notSynced(): EmptyState = EmptyState(EmptyKind.NOT_SYNCED)
}
