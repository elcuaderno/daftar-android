package me.parham1995.notes.data.calendar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext
import me.parham1995.notes.data.CalendarSettings
import me.parham1995.notes.data.SettingsStore
import me.parham1995.notes.data.VaultFileStore
import me.parham1995.notes.data.database.SyncStateDao
import me.parham1995.notes.obsidian.CalendarWeeks
import me.parham1995.notes.obsidian.WeekDay
import me.parham1995.notes.obsidian.WeekMeeting
import me.parham1995.notes.obsidian.WeekNotes
import me.parham1995.notes.obsidian.WorkingHours
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Today's meetings and free time, and how tomorrow starts. */
data class TodayCalendar(
    /** Null when there is no week note for today and no calendar to read. */
    val today: WeekDay? = null,
    /** Tomorrow's first meeting with a time. */
    val tomorrowStarts: WeekMeeting? = null,
    /** Read from the phone's calendars rather than from a week note. */
    val live: Boolean = false,
    /** Yesterday, for a meeting that runs past midnight into today on the timeline. */
    val yesterday: WeekDay? = null,
    /** The working day, `calendar.hours`, which the timeline counts free time in. */
    val hours: WorkingHours = WorkingHours(),
)

/** The meetings of the week ahead: how many, and how long they are together. */
data class WeekMeetings(
    val count: Int,
    val minutes: Int,
) {
    companion object {
        /** Those of [meetings] with a time, from [today] through the seven days after it. */
        fun of(
            meetings: List<WeekMeeting>,
            today: LocalDate,
        ): WeekMeetings {
            val timed = meetings.filter { !it.allDay && it.date in today..today.plusDays(DAYS) }
            val millis = timed.sumOf { ((it.end ?: 0) - (it.start ?: 0)).coerceAtLeast(0) }
            return WeekMeetings(timed.size, (millis / MINUTE).toInt())
        }

        private const val DAYS = 7L
        private const val MINUTE = 60_000L
    }
}

/**
 * Where today's meetings come from: the week notes in `Calendar/`, which this
 * app writes from the phone's calendars and the Mac reads.
 *
 * When calendars are chosen and readable here, the note is rendered from them
 * there and then rather than read from disk -- the same text the next export
 * will write, so a meeting added a minute ago is in it before any sync. When
 * they are not -- no permission, nothing chosen -- the note the vault holds is
 * read, so the day is still there.
 */
@Singleton
class TodayCalendarSource
    @Inject
    constructor(
        private val settings: SettingsStore,
        private val calendars: PhoneCalendars,
        private val files: VaultFileStore,
        private val syncState: SyncStateDao,
    ) {
        /** Today in [activeVault], again whenever a calendar, a setting or a sync changes it. */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun observe(activeVault: Flow<Long>): Flow<TodayCalendar> =
            combine(
                settings.settings.map { it.calendar }.distinctUntilChanged(),
                activeVault,
                calendars.changes(),
                syncState.observe().map { it?.lastSyncAt }.distinctUntilChanged(),
            ) { calendar, vault, _, _ -> calendar to vault }
                .mapLatest { (calendar, vault) -> load(calendar, vault) }
                .flowOn(Dispatchers.IO)

        suspend fun load(
            calendar: CalendarSettings,
            activeVault: Long,
            today: LocalDate = LocalDate.now(),
            zone: ZoneId = ZoneId.systemDefault(),
        ): TodayCalendar {
            val tomorrow = today.plusDays(1)
            val yesterday = today.minusDays(1)
            val mondays = listOf(yesterday, today, tomorrow).map(CalendarWeeks::mondayOf).distinct()
            val live = isLive(calendar)
            val days = days(calendar, activeVault, mondays, live, zone)
            return TodayCalendar(
                today = days.firstOrNull { it.date == today },
                tomorrowStarts = days.firstOrNull { it.date == tomorrow }?.meetings?.firstOrNull { !it.allDay },
                live = live,
                yesterday = days.firstOrNull { it.date == yesterday },
                hours = calendar.hours,
            )
        }

        /** The meetings of [today] and the seven days after it; null when no calendar and no week note says any day. */
        suspend fun week(
            activeVault: Long,
            today: LocalDate = LocalDate.now(),
            zone: ZoneId = ZoneId.systemDefault(),
        ): WeekMeetings? =
            withContext(Dispatchers.IO) {
                val calendar = settings.current().calendar
                val mondays = listOf(today, today.plusWeeks(1)).map(CalendarWeeks::mondayOf)
                days(calendar, activeVault, mondays, isLive(calendar), zone)
                    .takeIf { it.isNotEmpty() }
                    ?.let { days -> WeekMeetings.of(days.flatMap { it.meetings }, today) }
            }

        private fun isLive(calendar: CalendarSettings) = calendar.calendars.isNotEmpty() && calendars.permitted()

        /** The days of the weeks of [mondays]: from the phone's calendars when [live], else from the week notes. */
        private suspend fun days(
            calendar: CalendarSettings,
            activeVault: Long,
            mondays: List<LocalDate>,
            live: Boolean,
            zone: ZoneId,
        ): List<WeekDay> {
            if (live) {
                val events =
                    calendars
                        .events(calendar.calendars, calendar.busyOnly, CalendarWeeks.span(mondays, zone))
                        .map { it.occurrence }
                return mondays.flatMap { monday ->
                    val path = CalendarWeeks.pathFor(CalendarWeeks.DEFAULT_FOLDER, monday)
                    WeekNotes.parse(CalendarWeeks.render(monday, events, zone, calendar.hours), path, zone)
                }
            }
            // The vault the notes are written to, else the one being read.
            val vault = calendar.exportVaultId.takeIf { it != 0L } ?: activeVault
            return mondays.flatMap { monday ->
                val path = CalendarWeeks.pathFor(CalendarWeeks.DEFAULT_FOLDER, monday)
                files.readText(vault, path)?.let { WeekNotes.parse(it, path, zone) }.orEmpty()
            }
        }
    }
