package me.parham1995.notes.data.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import me.parham1995.notes.obsidian.BlockEvent
import me.parham1995.notes.obsidian.BlockStore
import me.parham1995.notes.obsidian.CalendarBlocks
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The blocks of planned tasks in the phone's calendar provider
 * (`day-planning.md` §4), written as any calendar app writes an event, never
 * as a sync adapter: the account's own sync takes them to its server.
 *
 * Every call reads or writes the provider on the caller's thread; the
 * blocker calls them off the main one.
 */
@Singleton
class PhoneCalendarBlocks
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : BlockStore {
        private val resolver get() = context.contentResolver

        /** Whether the phone lets the app read and write its calendars. */
        fun permitted(): Boolean =
            listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR).all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }

        /** The calendars the app may add an event to, by the provider's ID, with the name a week note gives each. */
        private fun calendars(): Map<Long, String> {
            if (!permitted()) return emptyMap()
            val columns = arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME)
            val selection = "${Calendars.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR}"
            return resolver.query(Calendars.CONTENT_URI, columns, selection, null, null)?.use { c ->
                buildMap { while (c.moveToNext()) put(c.getLong(0), c.getString(1).orEmpty()) }
            } ?: emptyMap()
        }

        override fun writable(): Set<String> = calendars().values.filterTo(mutableSetOf()) { it.isNotBlank() }

        override fun blocks(
            from: Long,
            until: Long?,
        ): List<BlockEvent> {
            val calendars = calendars()
            if (calendars.isEmpty()) return emptyList()
            val columns =
                arrayOf(
                    Events._ID,
                    Events.CALENDAR_ID,
                    Events.DTSTART,
                    Events.DTEND,
                    Events.TITLE,
                    Events.DESCRIPTION,
                )
            // IDs are the provider's numbers, so they go into the selection as they are.
            val selection =
                buildString {
                    append("${Events.CALENDAR_ID} IN (${calendars.keys.joinToString()})")
                    append(" AND ${Events.DELETED} = 0")
                    append(" AND ${Events.DTSTART} >= ?")
                    if (until != null) append(" AND ${Events.DTSTART} < ?")
                    append(" AND ${Events.DESCRIPTION} LIKE ?")
                }
            val args = listOfNotNull(from.toString(), until?.toString(), "%${CalendarBlocks.MARK}%").toTypedArray()
            return resolver.query(Events.CONTENT_URI, columns, selection, args, null)?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            BlockEvent(
                                id = c.getLong(0),
                                calendar = calendars[c.getLong(1)].orEmpty(),
                                start = c.getLong(2),
                                end = if (c.isNull(3)) c.getLong(2) else c.getLong(3),
                                title = c.getString(4).orEmpty(),
                                description = c.getString(5).orEmpty(),
                            ),
                        )
                    }
                }
            } ?: emptyList()
        }

        override fun insert(event: BlockEvent) {
            val calendar =
                calendars().entries.firstOrNull { it.value.equals(event.calendar, ignoreCase = true) }?.key ?: return
            val values =
                times(event).apply {
                    put(Events.CALENDAR_ID, calendar)
                    put(Events.DESCRIPTION, event.description)
                    put(Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                    put(Events.AVAILABILITY, Events.AVAILABILITY_BUSY)
                    put(Events.ACCESS_LEVEL, Events.ACCESS_PRIVATE)
                    put(Events.HAS_ALARM, 0)
                    put(Events.HAS_ATTENDEE_DATA, 1)
                    put(Events.GUESTS_CAN_INVITE_OTHERS, 0)
                }
            resolver.insert(Events.CONTENT_URI, values)
        }

        override fun update(event: BlockEvent) {
            resolver.update(ContentUris.withAppendedId(Events.CONTENT_URI, event.id), times(event), null, null)
        }

        override fun delete(id: Long) {
            resolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, id), null, null)
        }

        private fun times(event: BlockEvent) =
            ContentValues().apply {
                put(Events.DTSTART, event.start)
                put(Events.DTEND, event.end)
                put(Events.TITLE, event.title)
            }
    }
