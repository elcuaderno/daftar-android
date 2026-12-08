package me.parham1995.notes.obsidian

import me.parham1995.notes.markdown.WorkSettings

/**
 * The `[work]` table of the resolved settings as [WorkSettings]
 * (`work-items.md` in daftar-linux's `docs/specs/`, section 1). The allow-list
 * has let through only values that fit; the rest is the default.
 */
object WorkConfig {
    fun of(settings: ResolvedSettings): WorkSettings =
        WorkSettings.of(
            archiveFolder = settings.text("work.archive_folder"),
            archiveAfterDays = settings.whole("work.archive_after_days"),
            tasksFolder = settings.text("work.tasks_folder"),
            epicStatuses = settings.texts("work.epic_statuses"),
            epicClosed = settings.texts("work.epic_closed"),
            reasonMax = settings.whole("work.reason_max"),
        )
}
