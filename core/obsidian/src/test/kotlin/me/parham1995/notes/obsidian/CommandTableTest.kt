package me.parham1995.notes.obsidian

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * The command table (`redesign.md` in daftar-linux's `docs/specs/`, section
 * 17.6, tests 26 to 31), read from the app's own copy. Test 32 is the app's:
 * every command the phone has carries a string resource of its title.
 */
class CommandTableTest {
    private val table = CommandTable.bundled

    @Test
    fun theTableIsWellFormed() {
        val id = Regex("^[a-z]+\\.[a-z0-9-]+$")
        table.commands.forEach { command ->
            assertThat(command.id).matches(id.pattern)
            assertThat(command.id.substringBefore('.')).isEqualTo(command.group.lowercase())
            assertThat(table.groups).contains(command.group)
            command.android?.forEach { assertThat(table.androidPlaces).contains(it) }
            command.later.forEach { platform ->
                val field =
                    when (platform) {
                        "mac" -> command.mac
                        "linux" -> command.linux
                        else -> command.android
                    }
                assertThat(field).isNotNull()
            }
            if (command.group != "Format") {
                assertThat(VERBS).contains(command.title.substringBefore(' ').removeSuffix("…"))
            }
        }
        assertThat(table.commands.map { it.id }).containsNoDuplicates()
        assertThat(table.commands.map { it.title }).containsNoDuplicates()
    }

    @Test
    fun noTwoCommandsShareAKeyOnAPlatform() {
        val mac = owners { it.mac.orEmpty().map(::macCombo) }
        val linux = owners { it.linux.orEmpty().map(::linuxCombo) }
        mac.forEach { (combo, ids) -> assertWithMessage("$combo is ${ids.joinToString(" and ")}").that(ids).hasSize(1) }
        linux.forEach { (combo, ids) ->
            assertWithMessage("$combo is ${ids.joinToString(" and ")}").that(ids).hasSize(1)
        }
        assertThat(mac).hasSize(MAC_KEYS)
        assertThat(linux).hasSize(LINUX_KEYS)
    }

    @Test
    fun noCommandTakesAReservedKey() {
        assertThat(clashes(table)).isEmpty()
        listOf("<Ctrl><Alt>t", "<Ctrl><Alt>Left", "<Ctrl><Alt>Right", "<Ctrl><Alt>Up", "<Ctrl><Alt>Down")
            .forEach { key ->
                assertThat(owners { it.linux.orEmpty().map(::linuxCombo) }).doesNotContainKey(linuxCombo(key))
            }
        val withL =
            table.copy(
                reserved = table.reserved + ("mac" to table.reserved["mac"].orEmpty() + ReservedKey("⌘L", "test")),
            )
        assertThat(clashes(withL)).containsExactly("go.periodic-note")
    }

    @Test
    fun everyKeyIsWrittenAsItsMenuWritesIt() {
        // The phone has no key parser of its own; what it can check is the
        // order the menus write modifiers in, which is what makes two
        // spellings of one combo impossible.
        table.commands.flatMap { it.mac.orEmpty() }.forEach { key ->
            val mods = key.takeWhile { it in MAC_ORDER }
            assertThat(mods.toList()).isInOrder(compareBy<Char> { MAC_ORDER.indexOf(it) })
            assertThat(mods.toSet()).hasSize(mods.length)
            assertThat(key.length).isGreaterThan(mods.length)
        }
        table.commands.flatMap { it.linux.orEmpty() }.forEach { key ->
            Regex("<([A-Za-z]+)>").findAll(key).forEach { assertThat(LINUX_MODS).containsKey(it.groupValues[1]) }
        }
    }

    @Test
    fun theCopyIsTheSpecs() {
        val copy = File(ROOT, "core/obsidian/src/main/resources/commands.json")
        val sources =
            listOfNotNull(
                File(ROOT, "../daftar-linux/docs/specs/commands.json").takeIf { it.isFile },
                System.getenv("COMMANDS_JSON")?.takeIf { it.isNotBlank() }?.let(::File),
            )
        assumeTrue("no sibling daftar-linux checkout and no COMMANDS_JSON", sources.isNotEmpty())
        sources.forEach { spec ->
            assertWithMessage(
                "${copy.path} is ${spec.path}",
            ).that(copy.readBytes().contentEquals(spec.readBytes())).isTrue()
        }
    }

    @Test
    fun thePlaceKeysAreTheirNumbers() {
        val places =
            listOf(
                "go.inbox",
                "go.today",
                "go.upcoming",
                "go.tasks",
                "go.job-search",
                "go.review",
                "go.waiting",
                "go.board",
                "go.epics",
            )
        places.forEachIndexed { i, id ->
            val command = checkNotNull(table.command(id))
            assertThat(command.mac).containsExactly("⌘${i + 1}")
            assertThat(command.linux).containsExactly("<Ctrl>${i + 1}")
        }
        val digit = Regex("^(⌘|<Ctrl>)[1-9]$")
        table.commands.filter { it.id !in places }.forEach { command ->
            (command.mac.orEmpty() + command.linux.orEmpty()).forEach { assertThat(it).doesNotMatch(digit.pattern) }
        }
    }

    @Test
    fun wave2RowsAreOnThePhone() {
        val ids = table.onAndroid.map { it.id }
        assertThat(ids).containsAtLeast("go.inbox", "go.focus", "go.clear-focus", "go.job-search")
        assertThat(ids).containsNoneOf("go.review", "go.weekly-review", "go.review-cards")
        assertThat(ids).containsAtLeast("go.upcoming", "go.today", "file.capture", "note.edit")
    }

    private fun owners(keys: (Command) -> List<String>): Map<String, List<String>> =
        table.commands
            .flatMap { command -> keys(command).map { it to command.id } }
            .groupBy({ it.first }, { it.second })

    private fun clashes(table: CommandTable): List<String> {
        val mac =
            table.reserved["mac"]
                .orEmpty()
                .map { macCombo(it.key) }
                .toSet()
        val linux =
            table.reserved["linux"]
                .orEmpty()
                .map { linuxCombo(it.key) }
                .toSet()
        return table.commands
            .filter { c ->
                c.mac.orEmpty().any { macCombo(it) in mac } ||
                    c.linux.orEmpty().any { linuxCombo(it) in linux }
            }.map { it.id }
    }

    private companion object {
        const val MAC_KEYS = 88
        const val LINUX_KEYS = 103
        const val MAC_ORDER = "⌃⌥⇧⌘"

        /** The tests run in the module's folder. */
        val ROOT = File("../..")

        val LINUX_MODS =
            mapOf(
                "Ctrl" to "ctrl",
                "Control" to "ctrl",
                "Primary" to "ctrl",
                "Alt" to "alt",
                "Shift" to "shift",
                "Super" to "super",
            )

        val VERBS =
            (
                "Go Clear Show Open New Capture Reopen Close Clip Save Forget Sync Pull Resolve Edit Bookmark Rename " +
                    "Move Extract Set Copy Export Share Mark Add Pin Find Search Replace Select Paste Format Fix " +
                    "Translate Read Ask Sort Split Focus Use Check Zoom Merge About Quit Plan Review"
            ).split(' ').toSet()

        /** A macOS key as a combo: its modifiers as a set, then the key. */
        fun macCombo(key: String): String {
            val mods = key.takeWhile { it in MAC_ORDER }
            return mods.toSortedSet().joinToString("") + "|" + key.drop(mods.length)
        }

        /** A GTK accelerator as a combo: its modifiers as a set, then the key, a letter in either case alike. */
        fun linuxCombo(key: String): String {
            val mods = Regex("<([A-Za-z]+)>").findAll(key).map { LINUX_MODS[it.groupValues[1]] ?: it.groupValues[1] }
            val rest = key.replace(Regex("<[A-Za-z]+>"), "")
            val name = if (rest.length == 1) rest.lowercase() else rest
            return mods.toSortedSet().joinToString("+") + "|" + name
        }
    }
}
