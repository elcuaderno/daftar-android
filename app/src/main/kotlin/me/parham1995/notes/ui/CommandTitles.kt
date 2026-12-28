package me.parham1995.notes.ui

import androidx.annotation.StringRes
import me.parham1995.notes.R

/**
 * The title of each command the phone has, by its id in the command table
 * (`commands.json`, `redesign.md` in daftar-linux's `docs/specs/`, section
 * 8.4): a string resource `command_<id>` in sentence case, which
 * `CommandTitlesTest` holds to the table's title, ignoring case. A menu or a
 * button that names a command takes its words from here.
 */
object CommandTitles {
    val all: Map<String, Int> =
        mapOf(
            "go.back" to R.string.command_go_back,
            "go.inbox" to R.string.command_go_inbox,
            "go.today" to R.string.command_go_today,
            "go.upcoming" to R.string.command_go_upcoming,
            "go.tasks" to R.string.command_go_tasks,
            "go.ready" to R.string.command_go_ready,
            "go.waiting" to R.string.command_go_waiting,
            "go.board" to R.string.command_go_board,
            "go.epics" to R.string.command_go_epics,
            "go.focus" to R.string.command_go_focus,
            "go.clear-focus" to R.string.command_go_clear_focus,
            "go.home" to R.string.command_go_home,
            "go.periodic-note" to R.string.command_go_periodic_note,
            "go.notes" to R.string.command_go_notes,
            "go.calendar" to R.string.command_go_calendar,
            "go.job-search" to R.string.command_go_job_search,
            "go.trackers" to R.string.command_go_trackers,
            "go.dates-ahead" to R.string.command_go_dates_ahead,
            "go.shopping-list" to R.string.command_go_shopping_list,
            "file.new-note" to R.string.command_file_new_note,
            "file.new-task" to R.string.command_file_new_task,
            "file.new-folder" to R.string.command_file_new_folder,
            "file.capture" to R.string.command_file_capture,
            "file.plan-day" to R.string.command_file_plan_day,
            "file.review-late" to R.string.command_file_review_late,
            "file.open-vault" to R.string.command_file_open_vault,
            "file.forget-vault" to R.string.command_file_forget_vault,
            "file.sync" to R.string.command_file_sync,
            "file.pull" to R.string.command_file_pull,
            "note.edit" to R.string.command_note_edit,
            "note.bookmark" to R.string.command_note_bookmark,
            "note.rename" to R.string.command_note_rename,
            "note.move" to R.string.command_note_move,
            "note.trash" to R.string.command_note_trash,
            "note.history" to R.string.command_note_history,
            "note.graph" to R.string.command_note_graph,
            "note.copy-link" to R.string.command_note_copy_link,
            "note.export-pdf" to R.string.command_note_export_pdf,
            "note.share" to R.string.command_note_share,
            "note.add-task" to R.string.command_note_add_task,
            "note.properties" to R.string.command_note_properties,
            "note.places" to R.string.command_note_places,
            "note.outline" to R.string.command_note_outline,
            "note.links" to R.string.command_note_links,
            "note.pin" to R.string.command_note_pin,
            "note.widget" to R.string.command_note_widget,
            "edit.find" to R.string.command_edit_find,
            "edit.search-vault" to R.string.command_edit_search_vault,
            "edit.read-aloud" to R.string.command_edit_read_aloud,
            "format.bold" to R.string.command_format_bold,
            "format.italic" to R.string.command_format_italic,
            "format.highlight" to R.string.command_format_highlight,
            "format.strikethrough" to R.string.command_format_strikethrough,
            "format.code" to R.string.command_format_code,
            "format.link" to R.string.command_format_link,
            "format.toggle-task" to R.string.command_format_toggle_task,
            "structure.rename-heading" to R.string.command_structure_rename_heading,
            "structure.section-up" to R.string.command_structure_section_up,
            "structure.section-down" to R.string.command_structure_section_down,
            "structure.sort-headings" to R.string.command_structure_sort_headings,
            "structure.sort-tasks" to R.string.command_structure_sort_tasks,
            "view.hidden-files" to R.string.command_view_hidden_files,
            "app.settings" to R.string.command_app_settings,
            "app.about" to R.string.command_app_about,
            "help.github" to R.string.command_help_github,
        )

    /** The title of the command with [id]; the table has it, or this is a programming error. */
    @StringRes
    fun of(id: String): Int = checkNotNull(all[id]) { "no command $id on Android" }
}
