package me.parham1995.notes.obsidian

import me.parham1995.notes.markdown.AreaMap
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.markdown.TaskTime
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.markdown.WorkTask
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * An event of the phone's calendars as the blocks see it. [calendar] is the
 * calendar's name, as a week note gives it; [start] and [end] are epoch
 * millis.
 */
data class BlockEvent(
    val id: Long = 0,
    val calendar: String,
    val start: Long,
    val end: Long,
    val title: String,
    val description: String,
    /** Its availability is busy. */
    val busy: Boolean = true,
    /** Its visibility is private. */
    val private: Boolean = true,
)

/**
 * The phone's calendars, as far as the blocks reach into them. The phone's
 * calendar provider in the app; a list in the tests.
 */
interface BlockStore {
    /** The names of the calendars this phone has and may write. */
    fun writable(): Set<String>

    /**
     * The events of the writable calendars that start from [from] on, and
     * before [until] when it is given (epoch millis), whose description has
     * a `daftar-block:` line. One without it may be among them; it is left
     * alone.
     */
    fun blocks(
        from: Long,
        until: Long?,
    ): List<BlockEvent>

    /** Makes [event] in its calendar: busy, private, no reminder, no attendees. */
    fun insert(event: BlockEvent)

    /** Gives the event [event]'s `id` [event]'s times and title. */
    fun update(event: BlockEvent)

    fun delete(id: Long)
}

/** What one pass did, for the journal. */
data class BlockChanges(
    val made: Int = 0,
    val changed: Int = 0,
    val deleted: Int = 0,
) {
    val any: Boolean get() = made + changed + deleted > 0
}

/**
 * Time blocked in the calendars (`day-planning.md` in daftar-linux's
 * `docs/specs/`, section 4): a busy event in an area's `block_calendar` for
 * each open task of that area that has a time, today to seven days on, kept
 * in step with the tasks. An event is a block by the `daftar-block: <key>`
 * line its description ends with, and the phone never touches another.
 */
object CalendarBlocks {
    const val BLOCK = "calendar.block"
    const val TITLE = "calendar.block_title"
    const val DEFAULT_TITLE = "Busy"

    /** How a block's description names its task. */
    const val MARK = "daftar-block:"

    /** How many days after today are blocked. */
    const val DAYS = 7L

    private const val KEY_HEX = 16

    /**
     * The key of [task] (section 4.2): its `🆔` when it has one, else the
     * first 16 hex digits of the SHA-256 of `<note path>\n<text without the
     * time>`, so a change of its time keeps its key.
     */
    fun key(task: WorkTask): String {
        task.id?.takeIf { it.isNotBlank() }?.let { return it }
        val text = TaskTime.parse(task.text)?.text ?: task.text.trim()
        val digest = MessageDigest.getInstance("SHA-256").digest("${task.path}\n$text".toByteArray())
        return digest.joinToString("") { "%02x".format(Locale.ROOT, it) }.take(KEY_HEX)
    }

    /** A block's description: its last line names the task. */
    fun description(key: String): String = "$MARK $key"

    /** The key the `daftar-block:` line of [description] names, or null when it has none. */
    fun keyOf(description: String?): String? =
        description
            ?.lines()
            ?.map { it.trim() }
            ?.lastOrNull { it.startsWith(MARK) }
            ?.removePrefix(MARK)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    /** Whether an event with [description] is a block, which the week notes leave out (section 4.4). */
    fun isBlock(description: String?): Boolean = keyOf(description) != null

    /** A block's title: `calendar.block_title` when it is one line that says something, else `Busy`. */
    fun title(said: String?): String =
        said?.trim()?.takeIf { it.isNotEmpty() && it.none(Char::isISOControl) } ?: DEFAULT_TITLE

    /**
     * The blocks that should be (section 4.2): each open task of [items] with
     * a time, whose day is [today] to [DAYS] days on, whose area of [areas]
     * has a `block_calendar` among [writable] (by name, any case). Its times
     * are the task's wall-clock times on its day in [zone]. One per key.
     */
    fun wanted(
        items: WorkItems,
        areas: AreaMap,
        title: String,
        writable: Set<String>,
        today: LocalDate,
        zone: ZoneId,
    ): List<BlockEvent> {
        val last = today.plusDays(DAYS)
        val calendars = writable.associateBy { it.trim().lowercase(Locale.ROOT) }
        return items.tasks.indices
            .asSequence()
            .filter { items.isListed(it) && items.status(it).type != StatusType.NON_TASK }
            .mapNotNull { i ->
                val task = items.tasks[i]
                val time = TaskTime.parse(task.text) ?: return@mapNotNull null
                val day =
                    WorkItems.dayOf(task)?.takeIf { !it.isBefore(today) && !it.isAfter(last) } ?: return@mapNotNull null
                val calendar =
                    areas
                        .areaOf(task.path)
                        ?.blockCalendar
                        ?.let { calendars[it.trim().lowercase(Locale.ROOT)] } ?: return@mapNotNull null
                val key = key(task)
                BlockEvent(
                    calendar = calendar,
                    start = wallClock(day, time.start, zone),
                    end = wallClock(day, time.end, zone),
                    title = title,
                    description = description(key),
                )
            }.distinctBy { keyOf(it.description) }
            .toList()
    }

    /**
     * Brings [store] in step with [wanted] (section 4.3), from [from] on:
     * a block missing is made; one whose times or title differ is changed,
     * and one in another calendar is deleted and made again; one that no
     * task asks for, and a second of one key, is deleted. An event with no
     * `daftar-block:` line, and one that started before [from], are never
     * touched.
     */
    fun reconcile(
        store: BlockStore,
        wanted: List<BlockEvent>,
        from: Long,
        until: Long,
    ): BlockChanges {
        val found = store.blocks(from, until).filter { it.start >= from && keyOf(it.description) != null }
        val byKey = found.groupBy { keyOf(it.description) }
        var made = 0
        var changed = 0
        var deleted = 0
        val asked = HashSet<String>()
        wanted.forEach { want ->
            val key = keyOf(want.description) ?: return@forEach
            asked += key
            val there = byKey[key].orEmpty()
            val kept = there.firstOrNull { it.calendar.equals(want.calendar, ignoreCase = true) }
            when {
                kept == null -> {
                    store.insert(want)
                    made++
                }
                kept.start != want.start || kept.end != want.end || kept.title != want.title -> {
                    store.update(want.copy(id = kept.id))
                    changed++
                }
            }
            there.filter { it !== kept }.forEach {
                store.delete(it.id)
                deleted++
            }
        }
        found.filter { keyOf(it.description) !in asked }.forEach {
            store.delete(it.id)
            deleted++
        }
        return BlockChanges(made, changed, deleted)
    }

    /** Deletes every block from [from] on: the blocks were turned off. */
    fun clear(
        store: BlockStore,
        from: Long,
    ): BlockChanges {
        val found = store.blocks(from, null).filter { it.start >= from && keyOf(it.description) != null }
        found.forEach { store.delete(it.id) }
        return BlockChanges(deleted = found.size)
    }

    /** The first instant of [day] in [zone], in epoch millis. */
    fun dayStart(
        day: LocalDate,
        zone: ZoneId,
    ): Long = day.atStartOfDay(zone).toInstant().toEpochMilli()

    /** The epoch millis of [minute] past midnight on [day]'s wall clock in [zone]: 24:00 is the next midnight. */
    private fun wallClock(
        day: LocalDate,
        minute: Int,
        zone: ZoneId,
    ): Long =
        if (minute >= HOURS * MINUTES) {
            dayStart(day.plusDays(1), zone)
        } else {
            day
                .atTime(minute / MINUTES, minute % MINUTES)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        }

    private const val MINUTES = 60
    private const val HOURS = 24
}
