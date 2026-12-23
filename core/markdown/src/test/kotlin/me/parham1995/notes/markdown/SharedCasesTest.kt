package me.parham1995.notes.markdown

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * The cases every app runs, `docs/specs/cases/` in daftar-linux: a line in,
 * the result out. The format is in the README there. The files here are a
 * copy, taken by `just cases`.
 */
class SharedCasesTest {
    @Test
    fun `every shared case holds`() {
        val files = files(COPY)
        assertWithMessage("cases in $COPY").that(files).isNotEmpty()
        val names = mutableSetOf<String>()
        val failed =
            files.flatMap { file ->
                runCatching { failures(file.readText(), names) }
                    .getOrElse { listOf(it.message ?: "$it") }
                    .map { "${file.name}: $it" }
            }
        assertWithMessage("${failed.size} of ${names.size} cases failed\n${failed.joinToString("\n")}")
            .that(failed)
            .isEmpty()
    }

    @Test
    fun `a file or a case the runner cannot read fails`() {
        fun case(
            version: Int,
            kind: String,
            more: String = "",
        ): List<String> {
            val expect = """{"amount":1,"unit":"day","when_done":false}"""
            val case = """{"name":"a","spec":"","rule":"every day","expect":$expect$more}"""
            return failures("""{"version":$version,"kind":"$kind","about":"","cases":[$case]}""", mutableSetOf())
        }
        assertThat(case(1, "repeat-rule")).isEmpty()
        assertThat(runCatching { case(2, "repeat-rule") }.isFailure).isTrue()
        assertThat(case(1, "repeat-rules").single()).contains("does not know the kind")
        assertThat(case(1, "repeat-rule", ""","zone":"UTC"""").single()).contains("does not know zone")
    }

    @Test
    fun `the copy is the specs`() {
        val named = System.getenv("SPEC_CASES")?.takeIf { it.isNotBlank() }?.let(::File)
        val sources = listOfNotNull(File(ROOT, "../daftar-linux/docs/specs/cases").takeIf { it.isDirectory }, named)
        assumeTrue("no sibling daftar-linux checkout and no SPEC_CASES", sources.isNotEmpty())
        val copy = files(COPY)
        sources.forEach { spec ->
            assertWithMessage("the files of $spec: run just cases")
                .that(copy.map { it.name })
                .isEqualTo(files(spec).map { it.name })
            copy.forEach { file ->
                assertWithMessage("${file.name} is the one of $spec: run just cases")
                    .that(file.readBytes().contentEquals(File(spec, file.name).readBytes()))
                    .isTrue()
            }
        }
    }

    /** What is wrong with the cases of [text]; each case's name goes in [names]. */
    private fun failures(
        text: String,
        names: MutableSet<String>,
    ): List<String> {
        val file = Parts(Json.parseToJsonElement(text) as JsonObject)
        val version = (file["version"] as? JsonPrimitive)?.intOrNull
        require(version == VERSION) { "this runner reads version $VERSION, not $version" }
        val kind = file.text("kind")
        file.text("about")
        val statuses = statuses(file["statuses"] as JsonArray?)
        val cases = file["cases"] as? JsonArray
        require(!cases.isNullOrEmpty()) { "the file has no cases" }
        file.finish()
        return cases.flatMap { case ->
            val parts = Parts(case as JsonObject)
            val name = parts.text("name")
            val twice = if (names.add(name)) null else "$name: two cases have this name"
            val wrong =
                runCatching {
                    parts.text("spec")
                    val expected = requireNotNull(parts["expect"]) { "expect is missing" }
                    val got = run(kind, parts, statuses)
                    parts.finish()
                    check(got == expected) { "\n  expected $expected\n  got      $got" }
                }.exceptionOrNull()?.let { "$name: ${it.message ?: it}" }
            listOfNotNull(twice, wrong)
        }
    }

    /** The result of a case of [kind]. */
    private fun run(
        kind: String,
        case: Parts,
        statuses: TaskStatuses,
    ): JsonElement =
        when (kind) {
            "task-read" -> read(case.text("line"))
            "task-tick" -> list(TaskLine.toggled(case.text("line"), case.text("today"), statuses))
            "task-status" ->
                list(
                    TaskLine.withStatus(
                        case.text("line"),
                        case.text("status").single(),
                        case.text("today"),
                        statuses,
                        case.optional("reason"),
                        case.optional("waiting"),
                    ),
                )
            "task-postpone" -> JsonPrimitive(postponed(case.text("line"), case.text("by"), case.day("today")))
            "repeat-rule" -> rule(case.text("rule"))
            "repeat-days" -> days(case)
            else -> error("this runner does not know the kind $kind")
        }

    /** The task on [line] as the index reads it: a part it lacks is left out. */
    private fun read(line: String): JsonElement {
        // Read alone the indentation is a code block's, as `TaskLine.indexedText` has it.
        val note = MarkdownParser.parseNote(line.trimStart())
        val task = TaskExtractor.extract(note).singleOrNull() ?: return JsonNull
        // The index keeps no created day; the note's own item has it.
        val created =
            (note.blocks.first() as MdBlock.ListBlock)
                .items
                .first()
                .taskMeta
                .firstOrNull { it.emoji == "➕" }
        return buildJsonObject {
            put("status", JsonPrimitive(task.status.toString()))
            put("text", JsonPrimitive(task.text))
            mapOf(
                "created" to created?.value,
                "start" to task.start,
                "scheduled" to task.scheduled,
                "due" to task.due,
                "done" to task.done,
                "cancelled" to task.cancelled,
                "priority" to task.priority,
                "recurring" to task.recurring,
                "id" to task.id,
                "reason" to task.reason,
                "waiting" to task.waiting,
                "epic" to task.epic,
            ).forEach { (key, value) -> value?.let { put(key, JsonPrimitive(it)) } }
            if (task.dependsOn.isNotEmpty()) put("depends_on", list(task.dependsOn))
        }
    }

    /** As the sheet does it: on from the day the task is filed under, to the day picked there. */
    private fun postponed(
        line: String,
        by: String,
        today: LocalDate,
    ): String? {
        val amount = requireNotNull(AMOUNTS[by]) { "by is no amount" }
        val task = TaskExtractor.extract(MarkdownParser.parseNote(line.trimStart())).single()
        val filed = task.actionableOn?.let(LocalDate::parse) ?: return null
        return TaskLine.reschedule(line, amount.from(filed, today).toString())?.line
    }

    private fun rule(rule: String): JsonElement {
        val read = TaskRecurrence.parse(rule) ?: return JsonNull
        return buildJsonObject {
            put("amount", JsonPrimitive(read.amount))
            put("unit", JsonPrimitive(read.unit.name.lowercase()))
            put("when_done", JsonPrimitive(read.whenDone))
        }
    }

    private fun days(case: Parts): JsonElement {
        val rule = requireNotNull(TaskRecurrence.parse(case.text("rule"))) { "the rule is refused" }
        var from = case.day("from")
        var today = case.day("today")
        val days =
            List((case["expect"] as? JsonArray)?.size ?: 1) {
                val next = TaskRecurrence.next(if (rule.whenDone) today else from, rule, today) ?: return JsonNull
                from = next
                today = next
                next.toString()
            }
        return list(days)
    }

    /** The vault's own statuses of a file, after the four every vault has. */
    private fun statuses(written: JsonArray?): TaskStatuses {
        val custom =
            written.orEmpty().map {
                val status = Parts(it as JsonObject)
                TaskStatus(
                    status.text("symbol").single(),
                    status.text("name"),
                    status.text("next").single(),
                    requireNotNull(StatusType.parse(status.text("type"))) { "a status of the file is not read" },
                ).also { status.finish() }
            }
        return TaskStatuses.of(emptyList(), custom)
    }

    private fun list(lines: List<String>?): JsonElement = lines?.let { JsonArray(it.map(::JsonPrimitive)) } ?: JsonNull

    /** The files of [folder] a runner reads, by name. */
    private fun files(folder: File): List<File> =
        folder
            .listFiles { file -> file.extension == "json" }
            .orEmpty()
            .sortedBy { it.name }

    /** The parts of a case, each read by name, so a part no runner knows fails rather than being passed over. */
    private class Parts(
        private val written: JsonObject,
    ) {
        private val known = mutableSetOf<String>()

        operator fun get(key: String): JsonElement? {
            known += key
            return written[key]
        }

        fun optional(key: String): String? =
            this[key]?.let {
                require(it is JsonPrimitive && it.isString) { "$key is a string" }
                it.content
            }

        fun text(key: String): String = requireNotNull(optional(key)) { "$key is missing" }

        fun day(key: String): LocalDate = LocalDate.parse(text(key))

        fun finish() {
            val unknown = written.keys - known
            require(unknown.isEmpty()) { "this runner does not know ${unknown.joinToString()}" }
        }
    }

    private companion object {
        /** The version of the format this runner reads. */
        const val VERSION = 1

        val AMOUNTS =
            mapOf(
                "day" to Postpone.DAY,
                "2days" to Postpone.TWO_DAYS,
                "3days" to Postpone.THREE_DAYS,
                "week" to Postpone.WEEK,
                "2weeks" to Postpone.TWO_WEEKS,
                "month" to Postpone.MONTH,
            )

        /** The repository's root: Gradle runs a module's tests in the module's folder. */
        val ROOT = File("../..")
        val COPY = File(ROOT, "core/markdown/src/test/resources/cases")
    }
}
