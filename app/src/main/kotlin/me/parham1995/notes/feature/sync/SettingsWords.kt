package me.parham1995.notes.feature.sync

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.parham1995.notes.R
import me.parham1995.notes.obsidian.SettingRow

/**
 * The settings table's words in the phone's language. `SettingsTable` (core)
 * holds them in English, as the spec writes them, for the tests and for
 * search; a Persian phone showed a page titled in Persian and every row and
 * section under it in English. Each row is found by its key and each section
 * by its English title, and `SettingsWordsTest` holds every one of them to the
 * table, so a new row cannot arrive without its words.
 */
internal object SettingsWords {
    val SECTIONS: Map<String, Int> =
        mapOf(
            "Window" to R.string.settings_section_window,
            "Tiles" to R.string.settings_section_tiles,
            "About and storage" to R.string.settings_section_about_storage,
            "Theme" to R.string.settings_section_theme,
            "Text" to R.string.settings_section_text,
            "Widgets" to R.string.settings_section_widgets,
            "Notes" to R.string.settings_section_notes,
            "Home picture" to R.string.settings_section_home_picture,
            "Writing" to R.string.settings_section_writing,
            "Tasks" to R.string.settings_section_tasks,
            "Reminders" to R.string.settings_section_reminders,
            "Rules" to R.string.settings_section_rules,
            "Capture" to R.string.settings_section_capture,
            "Lock" to R.string.settings_section_lock,
            "Vaults" to R.string.settings_section_vaults,
            "This clone" to R.string.settings_section_this_clone,
            "Settings from the vault" to R.string.settings_section_from_vault,
            "Sync" to R.string.settings_section_sync,
            "Author" to R.string.settings_section_author,
            "Today" to R.string.settings_section_today,
            "Areas" to R.string.settings_section_areas,
            "Work" to R.string.settings_section_work,
            "Digest" to R.string.settings_section_digest,
            "Job search" to R.string.settings_section_job_search,
            "Days" to R.string.settings_section_days,
            "Phone calendars" to R.string.settings_section_phone_calendars,
            "Plan" to R.string.settings_section_plan,
            "Blocks" to R.string.settings_section_blocks,
            "Files" to R.string.settings_section_files,
            "Sidebar" to R.string.settings_section_sidebar,
            "Home page" to R.string.settings_section_home_page,
            "Concepts" to R.string.settings_section_concepts,
        )

    val TITLES: Map<String, Int> =
        mapOf(
            "android.appearance.start_screen" to R.string.setting_android_appearance_start_screen,
            "android.tiles" to R.string.setting_android_tiles,
            "android.about.crash" to R.string.setting_android_about_crash,
            "android.about.journal" to R.string.setting_android_about_journal,
            "android.about.build" to R.string.setting_android_about_build,
            "appearance.theme" to R.string.setting_appearance_theme,
            "appearance.dark_palette" to R.string.setting_appearance_dark_palette,
            "appearance.light_palette" to R.string.setting_appearance_light_palette,
            "android.appearance.text_scale" to R.string.setting_android_appearance_text_scale,
            "android.appearance.line_spacing" to R.string.setting_android_appearance_line_spacing,
            "android.appearance.line_width" to R.string.setting_android_appearance_line_width,
            "android.appearance.persian_font" to R.string.setting_android_appearance_persian_font,
            "android.appearance.widget_opacity" to R.string.setting_android_appearance_widget_opacity,
            "android.appearance.dynamic_color" to R.string.setting_android_appearance_dynamic_color,
            "appearance.fold_sections" to R.string.setting_appearance_fold_sections,
            "appearance.remote_images" to R.string.setting_appearance_remote_images,
            "android.appearance.hide_completed_tasks" to R.string.setting_android_appearance_hide_completed_tasks,
            "android.appearance.hold_to_define" to R.string.setting_android_appearance_hold_to_define,
            "android.appearance.stylus_spotlight" to R.string.setting_android_appearance_stylus_spotlight,
            "android.appearance.keep_screen_on" to R.string.setting_android_appearance_keep_screen_on,
            "android.appearance.tap_full_screen" to R.string.setting_android_appearance_tap_full_screen,
            "home.image" to R.string.setting_home_image,
            "editor.live_preview" to R.string.setting_editor_live_preview,
            "editor.format_bar" to R.string.setting_editor_format_bar,
            "notifications.digest" to R.string.setting_notifications_digest,
            "notifications.digest_time" to R.string.setting_notifications_digest_time,
            "android.reminders" to R.string.setting_android_reminders,
            "notifications.rules" to R.string.setting_notifications_rules,
            "capture.target" to R.string.setting_capture_target,
            "scratchpad.note" to R.string.setting_scratchpad_note,
            "android.privacy.lock" to R.string.setting_android_privacy_lock,
            "android.privacy.recents" to R.string.setting_android_privacy_recents,
            "android.vaults" to R.string.setting_android_vaults,
            "android.transport" to R.string.setting_android_transport,
            "android.git.ssh_port_443" to R.string.setting_android_git_ssh_port_443,
            "android.clone" to R.string.setting_android_clone,
            "vault_settings" to R.string.setting_vault_settings,
            "android.git.sync_interval" to R.string.setting_android_git_sync_interval,
            "android.git.wifi_only" to R.string.setting_android_git_wifi_only,
            "android.git.image_policy" to R.string.setting_android_git_image_policy,
            "android.sync.status" to R.string.setting_android_sync_status,
            "git.name" to R.string.setting_git_name,
            "git.email" to R.string.setting_git_email,
            "tasks.default_scheduled" to R.string.setting_tasks_default_scheduled,
            "tasks.statuses" to R.string.setting_tasks_statuses,
            "today.layout" to R.string.setting_today_layout,
            "areas" to R.string.setting_areas,
            "work" to R.string.setting_work,
            "notifications.digest_filter" to R.string.setting_notifications_digest_filter,
            "jobs" to R.string.setting_jobs,
            "calendar.working_day" to R.string.setting_calendar_working_day,
            "android.calendar" to R.string.setting_android_calendar,
            "android.calendar.work_start" to R.string.setting_android_calendar_work_start,
            "android.calendar.work_end" to R.string.setting_android_calendar_work_end,
            "plan" to R.string.setting_plan,
            "tonight" to R.string.tonight_title,
            "trackers" to R.string.place_trackers,
            "ahead" to R.string.setting_ahead,
            "shopping" to R.string.setting_shopping,
            "calendar.block" to R.string.setting_calendar_block,
            "calendar.block_title" to R.string.setting_calendar_block_title,
            "android.files.hidden" to R.string.setting_android_files_hidden,
            "files.show_hidden" to R.string.setting_files_show_hidden,
            "android.files.sort" to R.string.setting_android_files_sort,
            "folders" to R.string.setting_folders,
            "daily" to R.string.setting_daily,
            "sidebar.hidden" to R.string.setting_sidebar_hidden,
            "okf.actor" to R.string.setting_okf_actor,
        )
}

/** This row's title in the phone's language; the table's English for a row with no words of its own. */
@Composable
internal fun SettingRow.shownTitle(): String = SettingsWords.TITLES[key]?.let { stringResource(it) } ?: title

/** [section] (a title of the table's) in the phone's language. */
@Composable
internal fun shownSection(section: String): String =
    SettingsWords.SECTIONS[section]?.let { stringResource(it) } ?: section

/** The This Vault header (`SettingsTable.vaultHeader`) in the phone's language. */
@Composable
internal fun vaultHeader(
    name: String,
    readOnly: Boolean,
    hasFile: Boolean,
): String =
    when {
        readOnly -> stringResource(R.string.settings_vault_header_read_only, name)
        !hasFile -> stringResource(R.string.settings_vault_header_no_file, name)
        else -> stringResource(R.string.settings_vault_header_kept, name)
    }
