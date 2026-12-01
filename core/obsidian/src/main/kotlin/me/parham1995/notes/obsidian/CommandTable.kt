package me.parham1995.notes.obsidian

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The apps' one list of commands (`commands.json` beside `redesign.md` in
 * notes-linux's `docs/specs/`, section 8). This app keeps a byte-for-byte
 * copy in its resources, refreshed with `just commands`; the phone has no
 * keys, so what it reads is where each command is ([Command.android]) and
 * its title, which every `command_*` string resource repeats.
 */
@Serializable
data class CommandTable(
    val version: Int,
    val groups: List<String>,
    @SerialName("android_places") val androidPlaces: List<String>,
    val reserved: Map<String, List<ReservedKey>> = emptyMap(),
    val commands: List<Command>,
) {
    /** The command with [id], or null. */
    fun command(id: String): Command? = commands.firstOrNull { it.id == id }

    /**
     * The commands the phone has now: every row whose `android` field is not
     * null, less those it will have later and those the system gives. The
     * rows wave 2 builds ([WAVE_2]) are the phone's though the table still
     * says `later`: its next version takes that away (section 8.3).
     */
    val onAndroid: List<Command>
        get() =
            commands.filter {
                it.android != null && (ANDROID !in it.later || it.id in WAVE_2) && ANDROID !in it.builtin
            }

    companion object {
        const val ANDROID = "android"

        /** The rows the phone builds in the redesign's wave 2, whose `later` the table drops when wave 2 ships. */
        val WAVE_2 = setOf("go.inbox", "go.focus", "go.clear-focus")

        private val json = Json { ignoreUnknownKeys = true }

        /** The table [text] holds. */
        fun parse(text: String): CommandTable = json.decodeFromString(serializer(), text)

        /** The app's own copy, read through the class loader so the JVM tests read it too. */
        val bundled: CommandTable by lazy {
            val stream =
                checkNotNull(CommandTable::class.java.getResourceAsStream("/commands.json")) {
                    "commands.json is not in the resources"
                }
            parse(stream.use { it.readBytes().decodeToString() })
        }
    }
}

/** One row of the table. */
@Serializable
data class Command(
    val id: String,
    val title: String,
    val group: String,
    val titles: Map<String, String> = emptyMap(),
    @SerialName("titles_by_period") val titlesByPeriod: Map<String, String> = emptyMap(),
    val toggle: Boolean = false,
    val mac: List<String>? = null,
    val linux: List<String>? = null,
    val android: List<String>? = null,
    val later: List<String> = emptyList(),
    val builtin: List<String> = emptyList(),
    val aliases: List<String> = emptyList(),
)

/** A key no command may take on a platform, and why. */
@Serializable
data class ReservedKey(
    val key: String,
    val why: String,
)
