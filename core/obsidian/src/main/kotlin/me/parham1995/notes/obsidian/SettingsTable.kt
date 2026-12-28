package me.parham1995.notes.obsidian

import me.parham1995.notes.markdown.SearchText

/** The two groups of the settings (`redesign.md` in daftar-linux's `docs/specs/`, section 14.1), in their order. */
enum class SettingsGroup(
    val title: String,
) {
    APP("App"),
    VAULT("This Vault"),
}

/** The settings' pages, in their order: the App group's, then This Vault's. */
enum class SettingsPage(
    val group: SettingsGroup,
    val title: String,
) {
    GENERAL(SettingsGroup.APP, "General"),
    APPEARANCE(SettingsGroup.APP, "Appearance"),
    READING(SettingsGroup.APP, "Reading"),
    EDITOR(SettingsGroup.APP, "Editor"),
    NOTIFICATIONS(SettingsGroup.APP, "Notifications"),
    CAPTURE(SettingsGroup.APP, "Capture"),
    PRIVACY(SettingsGroup.APP, "Privacy"),
    VAULTS(SettingsGroup.VAULT, "Vaults"),
    SYNC(SettingsGroup.VAULT, "Sync"),
    TASKS(SettingsGroup.VAULT, "Tasks"),
    CALENDAR(SettingsGroup.VAULT, "Calendar"),
    FILES(SettingsGroup.VAULT, "Files"),
    HOME(SettingsGroup.VAULT, "Home"),
    CONCEPTS(SettingsGroup.VAULT, "Concepts"),
}

/**
 * One row of the settings table: its place ([page], [section]), the key it
 * is kept under, its [title] and the [aliases] search also matches.
 * [listed] is a key the phone has no control for: the row shows the value
 * as the file writes it, with Open .daftar.toml. [deviceOnly] is a setting
 * that never goes to the vault (`vault-config.md` §2's never rows, and the
 * device's own: the vaults, `vault_settings`, `okf.actor`).
 */
data class SettingRow(
    val page: SettingsPage,
    val section: String,
    val key: String,
    val title: String,
    val aliases: List<String> = emptyList(),
    val listed: Boolean = false,
    val deviceOnly: Boolean = false,
) {
    val group: SettingsGroup get() = page.group

    /** Where search says the row is: `Sync › Sync`. */
    val place: String get() = "${page.title} › $section"
}

/** Where a setting's value comes from, as the row's supporting text says it (section 14.3). */
enum class SettingMark(
    val words: String?,
) {
    FROM_VAULT("From the vault"),
    KEPT_ON_DEVICE("Kept on this device"),
    DEVICE_ONLY("This device only"),
    NONE(null),
}

/**
 * The phone's settings as one table (section 14.1): the window, the search
 * and the tests read it, and a control is placed by its row. Keys of the
 * phone's own settings are the `[android]` table's (`android.<key>`); a row
 * with no key in the vault is named by what it is (`android.privacy.lock`)
 * and is [SettingRow.deviceOnly].
 */
object SettingsTable {
    val ROWS: List<SettingRow> =
        listOf(
            // App › General
            SettingRow(
                SettingsPage.GENERAL,
                "Window",
                "android.appearance.start_screen",
                "Open on",
                listOf("start screen", "launch"),
            ),
            SettingRow(
                SettingsPage.GENERAL,
                "Tiles",
                "android.tiles",
                "Quick Settings tiles",
                listOf("tile", "shortcut"),
                deviceOnly = true,
            ),
            SettingRow(
                SettingsPage.GENERAL,
                "About and storage",
                "android.about.crash",
                "Last crash",
                listOf("crash", "error"),
                deviceOnly = true,
            ),
            SettingRow(
                SettingsPage.GENERAL,
                "About and storage",
                "android.about.journal",
                "Journal",
                listOf("log", "history"),
                deviceOnly = true,
            ),
            SettingRow(
                SettingsPage.GENERAL,
                "About and storage",
                "android.about.build",
                "About Daftar",
                listOf("version", "build", "licence"),
                deviceOnly = true,
            ),
            // App › Appearance
            SettingRow(
                SettingsPage.APPEARANCE,
                "Theme",
                "appearance.theme",
                "Theme",
                listOf("dark mode", "light", "colour"),
            ),
            SettingRow(
                SettingsPage.APPEARANCE,
                "Theme",
                "appearance.dark_palette",
                "Dark palette",
                listOf("naz", "soft", "Carbón", "carbon", "Nítido noche", "nitido", "contrast", "OLED"),
            ),
            SettingRow(
                SettingsPage.APPEARANCE,
                "Theme",
                "appearance.light_palette",
                "Light palette",
                listOf("Daylight", "Albero", "Nítido", "nitido", "contrast", "sepia"),
            ),
            SettingRow(
                SettingsPage.APPEARANCE,
                "Theme",
                "android.appearance.dynamic_color",
                "Colours from the wallpaper",
                listOf("material you", "dynamic colour", "dynamic color"),
            ),
            SettingRow(
                SettingsPage.APPEARANCE,
                "Text",
                "android.appearance.text_scale",
                "Text size",
                listOf("font size", "zoom"),
            ),
            SettingRow(
                SettingsPage.APPEARANCE,
                "Text",
                "android.appearance.line_spacing",
                "Line spacing",
                listOf("leading", "line height"),
            ),
            SettingRow(
                SettingsPage.APPEARANCE,
                "Text",
                "android.appearance.line_width",
                "Line width",
                listOf("text width", "column"),
            ),
            SettingRow(
                SettingsPage.APPEARANCE,
                "Text",
                "android.appearance.persian_font",
                "Persian font",
                listOf("vazirmatn", "farsi"),
            ),
            SettingRow(
                SettingsPage.APPEARANCE,
                "Widgets",
                "android.appearance.widget_opacity",
                "Widget background",
                listOf("transparency", "opacity"),
            ),
            // App › Reading
            SettingRow(
                SettingsPage.READING,
                "Notes",
                "appearance.fold_sections",
                "Fold sections",
                listOf("folded", "collapse"),
            ),
            SettingRow(
                SettingsPage.READING,
                "Notes",
                "appearance.remote_images",
                "Pictures from the web",
                listOf("images", "remote"),
            ),
            SettingRow(
                SettingsPage.READING,
                "Notes",
                "android.appearance.hide_completed_tasks",
                "Hide done tasks",
                listOf("completed", "ticked"),
            ),
            SettingRow(
                SettingsPage.READING,
                "Notes",
                "android.appearance.hold_to_define",
                "Hold to define",
                listOf("dictionary", "wordnet"),
            ),
            SettingRow(
                SettingsPage.READING,
                "Notes",
                "android.appearance.stylus_spotlight",
                "Stylus spotlight",
                listOf("pen", "s pen"),
            ),
            SettingRow(
                SettingsPage.READING,
                "Notes",
                "android.appearance.keep_screen_on",
                "Keep the screen on",
                listOf("wake", "sleep"),
            ),
            SettingRow(
                SettingsPage.READING,
                "Notes",
                "android.appearance.tap_full_screen",
                "Tap for full screen",
                listOf("immersive"),
            ),
            SettingRow(
                SettingsPage.READING,
                "Home picture",
                "home.image",
                "Home picture",
                listOf("wallpaper", "background"),
            ),
            // App › Editor
            SettingRow(
                SettingsPage.EDITOR,
                "Writing",
                "editor.live_preview",
                "Live preview",
                listOf("markdown", "styling"),
            ),
            SettingRow(
                SettingsPage.EDITOR,
                "Writing",
                "editor.format_bar",
                "Format bar",
                listOf("toolbar", "keyboard"),
            ),
            // App › Notifications
            SettingRow(
                SettingsPage.NOTIFICATIONS,
                "Tasks",
                "notifications.digest",
                "Morning digest",
                listOf("morning", "summary"),
            ),
            SettingRow(
                SettingsPage.NOTIFICATIONS,
                "Tasks",
                "notifications.digest_time",
                "Digest time",
                listOf("morning", "hour"),
            ),
            SettingRow(
                SettingsPage.NOTIFICATIONS,
                "Reminders",
                "android.reminders",
                "Task reminders",
                listOf("alarm", "remind"),
                deviceOnly = true,
            ),
            SettingRow(
                SettingsPage.NOTIFICATIONS,
                "Rules",
                "notifications.rules",
                "Notification rules",
                listOf("heading", "daily check"),
                listed = true,
            ),
            // App › Capture
            SettingRow(SettingsPage.CAPTURE, "Capture", "capture.target", "Capture to", listOf("quick capture", "jot")),
            SettingRow(SettingsPage.CAPTURE, "Capture", "scratchpad.note", "Scratchpad", listOf("inbox")),
            // App › Privacy
            SettingRow(
                SettingsPage.PRIVACY,
                "Lock",
                "android.privacy.lock",
                "App lock",
                listOf("fingerprint", "biometric", "pin"),
                deviceOnly = true,
            ),
            SettingRow(
                SettingsPage.PRIVACY,
                "Lock",
                "android.privacy.recents",
                "Hide in recent apps",
                listOf("recents", "screenshot"),
                deviceOnly = true,
            ),
            // This Vault › Vaults
            SettingRow(
                SettingsPage.VAULTS,
                "Vaults",
                "android.vaults",
                "Repositories",
                listOf("vault", "github", "repository"),
                deviceOnly = true,
            ),
            SettingRow(
                SettingsPage.VAULTS,
                "Vaults",
                "android.transport",
                "Transport",
                listOf("ssh", "rest", "token", "key"),
                deviceOnly = true,
            ),
            SettingRow(
                SettingsPage.VAULTS,
                "Vaults",
                "android.git.ssh_port_443",
                "Connect over port 443",
                listOf("ssh", "firewall", "443"),
            ),
            SettingRow(
                SettingsPage.VAULTS,
                "This clone",
                "android.clone",
                "Read-only and address",
                listOf("read only", "remote", "url"),
                deviceOnly = true,
            ),
            SettingRow(
                SettingsPage.VAULTS,
                "Settings from the vault",
                "vault_settings",
                "Follow the vault's settings",
                listOf("daftar.toml", "decline"),
                deviceOnly = true,
            ),
            // This Vault › Sync
            SettingRow(
                SettingsPage.SYNC,
                "Sync",
                "android.git.sync_interval",
                "Background sync",
                listOf("commit", "push", "pull", "automatic"),
            ),
            SettingRow(SettingsPage.SYNC, "Sync", "android.git.wifi_only", "Only on Wi-Fi", listOf("metered", "data")),
            SettingRow(
                SettingsPage.SYNC,
                "Sync",
                "android.git.image_policy",
                "Pictures",
                listOf("images", "download", "storage"),
            ),
            SettingRow(
                SettingsPage.SYNC,
                "Sync",
                "android.sync.status",
                "Sync status",
                listOf("last sync", "queue"),
                deviceOnly = true,
            ),
            SettingRow(SettingsPage.SYNC, "Author", "git.name", "Author's name", listOf("name", "commit")),
            SettingRow(SettingsPage.SYNC, "Author", "git.email", "Author's email", listOf("email", "commit")),
            // This Vault › Tasks
            SettingRow(
                SettingsPage.TASKS,
                "Tasks",
                "tasks.default_scheduled",
                "Days to a new task's ⏳",
                listOf("scheduled"),
                listed = true,
            ),
            SettingRow(
                SettingsPage.TASKS,
                "Tasks",
                "tasks.statuses",
                "Statuses",
                listOf("status", "symbol"),
                listed = true,
            ),
            SettingRow(
                SettingsPage.TASKS,
                "Tasks",
                "shopping",
                "Shopping list",
                listOf("groceries", "to buy", "shop"),
                listed = true,
            ),
            SettingRow(
                SettingsPage.TASKS,
                "Today",
                TodayConfig.LAYOUT,
                "Today: Show every section",
                listOf("full today", "sections"),
            ),
            SettingRow(
                SettingsPage.TASKS,
                "Areas",
                AreaConfig.SECTION,
                "Areas",
                listOf("client", "focus"),
                listed = true,
            ),
            SettingRow(SettingsPage.TASKS, "Work", "work", "Work items", listOf("epic", "archive"), listed = true),
            SettingRow(
                SettingsPage.TASKS,
                "Digest",
                "notifications.digest_filter",
                "Digest filter",
                listOf("query"),
                listed = true,
            ),
            SettingRow(
                SettingsPage.TASKS,
                "Job search",
                "jobs",
                "Job search stages",
                listOf("applied", "closed"),
                listed = true,
            ),
            SettingRow(
                SettingsPage.TASKS,
                "Plan",
                "plan",
                "Plan Day",
                listOf("length", "buffer", "step", "schedule", "time block"),
                listed = true,
            ),
            // This Vault › Calendar
            SettingRow(
                SettingsPage.CALENDAR,
                "Days",
                "calendar.working_day",
                "Working day",
                listOf("hours", "work time"),
                listed = true,
            ),
            SettingRow(
                SettingsPage.CALENDAR,
                "Phone calendars",
                "android.calendar",
                "Phone calendars",
                listOf("week notes", "events", "meetings"),
                deviceOnly = true,
            ),
            SettingRow(
                SettingsPage.CALENDAR,
                "Phone calendars",
                "android.calendar.work_start",
                "Working hours",
                listOf("hours", "work time", "start", "end"),
            ),
            SettingRow(
                SettingsPage.CALENDAR,
                "Phone calendars",
                "android.calendar.work_end",
                "End of the working day",
                listOf("hours", "work time"),
            ),
            SettingRow(
                SettingsPage.CALENDAR,
                "Blocks",
                CalendarBlocks.BLOCK,
                "Block planned tasks in calendars",
                listOf("busy", "time block", "plan"),
            ),
            SettingRow(
                SettingsPage.CALENDAR,
                "Blocks",
                CalendarBlocks.TITLE,
                "Title of a block",
                listOf("busy"),
                listed = true,
            ),
            // This Vault › Files
            SettingRow(
                SettingsPage.FILES,
                "Files",
                "android.files.hidden",
                "Hide files for AI agents",
                listOf("ignore", "exclude", "claude"),
            ),
            SettingRow(
                SettingsPage.FILES,
                "Files",
                "files.show_hidden",
                "Show hidden files",
                listOf("dotfiles", "ignore", "exclude"),
            ),
            SettingRow(SettingsPage.FILES, "Files", "android.files.sort", "Folder order", listOf("sort", "order")),
            SettingRow(
                SettingsPage.FILES,
                "Notes",
                "folders",
                "Folder rules",
                listOf("template", "direction"),
                listed = true,
            ),
            SettingRow(
                SettingsPage.FILES,
                "Notes",
                "daily",
                "Daily notes",
                listOf("periodic", "journal"),
                listed = true,
            ),
            // This Vault › Home
            SettingRow(
                SettingsPage.HOME,
                "Sidebar",
                SidebarConfig.HIDDEN,
                "Hidden places",
                listOf("hide", "places", "drawer"),
                listed = true,
            ),
            SettingRow(
                SettingsPage.HOME,
                "Home page",
                "tonight",
                "Tonight's read",
                listOf("reading", "habit", "article", "random"),
                listed = true,
            ),
            SettingRow(
                SettingsPage.HOME,
                "Home page",
                Tracker.SECTION,
                "Trackers",
                listOf("habits", "weight", "exercise", "log"),
                listed = true,
            ),
            SettingRow(
                SettingsPage.HOME,
                "Home page",
                "ahead",
                "Dates ahead",
                listOf("expires", "renewals", "birthdays", "documents"),
                listed = true,
            ),
            // This Vault › Concepts
            SettingRow(
                SettingsPage.CONCEPTS,
                "Concepts",
                "okf.actor",
                "Verifier",
                listOf("verified", "okf"),
                deviceOnly = true,
            ),
        )

    /** The pages, in the table's order. */
    val PAGES: List<SettingsPage> = SettingsPage.entries

    /** The rows of [page], in the table's order. */
    fun rows(page: SettingsPage): List<SettingRow> = ROWS.filter { it.page == page }

    /** The sections of [page], in the order their first rows come. */
    fun sections(page: SettingsPage): List<String> = rows(page).map { it.section }.distinct()

    /**
     * The rows [query] finds (section 14.4): every word of it, folded as
     * the vault search folds text, must be in the row's title, its
     * section's, its page's, its key (with `.` and `_` read as spaces) or
     * its aliases, or in [also]'s words for it (the row's title, section and
     * page in the phone's language). In the table's order; none for a blank
     * query.
     */
    fun find(
        query: String,
        also: (SettingRow) -> List<String> = { emptyList() },
    ): List<SettingRow> {
        val words = SearchText.foldName(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return ROWS.filter { row ->
            val said =
                SearchText.foldName(
                    (
                        listOf(
                            row.title,
                            row.section,
                            row.page.title,
                            row.key,
                            row.key.replace('.', ' ').replace('_', ' '),
                        ) +
                            row.aliases +
                            also(row)
                    ).joinToString(" "),
                )
            words.all { it in said }
        }
    }

    /**
     * Where [row]'s value comes from (section 14.3): [SettingMark.DEVICE_ONLY]
     * for a row that never goes to the vault, [SettingMark.KEPT_ON_DEVICE]
     * when the device declines the key, [SettingMark.FROM_VAULT] when the
     * vault's file sets it, else none.
     */
    fun mark(
        row: SettingRow,
        settings: ResolvedSettings,
        decline: VaultSettingsDecline = VaultSettingsDecline.None,
    ): SettingMark {
        if (row.deviceOnly) return SettingMark.DEVICE_ONLY
        val shared = row.key.removePrefix("${SettingsFromVault.ANDROID}.")
        if (decline.declines(row.key) || decline.declines(shared)) return SettingMark.KEPT_ON_DEVICE
        val set = settings.vaultSets
        return if (row.key in set || shared in set || set.any { it.startsWith(row.key + ".") }) {
            SettingMark.FROM_VAULT
        } else {
            SettingMark.NONE
        }
    }

    /**
     * The This Vault header (section 14.2), for the vault named [name]:
     * where its settings are kept and whether this phone writes them.
     */
    fun vaultHeader(
        name: String,
        readOnly: Boolean,
        hasFile: Boolean,
    ): String =
        when {
            readOnly -> "Read from $name/.daftar.toml; this clone does not write it."
            !hasFile -> "$name has no .daftar.toml yet; the first change makes it."
            else -> "Kept in $name/.daftar.toml and shared with your other devices at the next sync."
        }

    /**
     * The keys of the allow-list that have no row and no reason
     * (section 14.1, the Mac's `SettingsPanes.missing`): a row names a key
     * whole, or a table whose keys are all listed under it.
     */
    fun missing(keys: Collection<String>): List<String> =
        keys.filter { key ->
            key !in FILE_ONLY &&
                ROWS.none { row -> row.key == key || key.startsWith(row.key + ".") }
        }

    /**
     * Keys a vault may set that the phone neither reads nor shows: the
     * desktops' own (fonts, the terminal, export, search by meaning, the
     * home page's parts the phone does not draw), each read only there.
     */
    val FILE_ONLY: Set<String> =
        setOf(
            "appearance.text_size",
            "appearance.font",
            "appearance.code_font",
            "appearance.text_width",
            "appearance.block_width",
            "appearance.reading_line",
            "appearance.persian_calendar",
            "calendar.place",
            "editor.format_on_save",
            "git.sync_interval",
            "git.pull_on_launch",
            "terminal.font_size",
            "export.logo",
            "export.footer",
            "export.contents",
            "export.landscape",
            "capture.heading",
            "capture.hotkey",
            "files.hidden",
            "files.attachments",
            "files.ignore",
            "templates.folder",
            "templates.date_format",
            "templates.time_format",
            "home.greeting",
            "home.clock",
            "home.show_time",
            "home.show_greeting",
            "home.show_search",
            "home.show_recent",
            "home.show_bookmarks",
            "home.show_quote",
            "notifications.meetings",
            "notifications.meeting_lead",
            SidebarConfig.TAGS_FOLDED,
        )
}
