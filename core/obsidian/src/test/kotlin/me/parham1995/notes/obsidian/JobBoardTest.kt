package me.parham1995.notes.obsidian

import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.JobApplication
import me.parham1995.notes.markdown.JobSearch
import me.parham1995.notes.markdown.PropertyFailure
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.random.Random

/**
 * The Job Search place (`job-board.md` in daftar-linux's `docs/specs/`,
 * section 7), by the spec's names where the phone has what they test.
 * `aTimeIsReadWithOrWithoutItsClock` is `RedesignWave2Test`'s.
 */
class JobBoardTest {
    /** `job_search.rs`'s fixture, as the index reads it: path, stage in lower case, next event, next step. */
    private val notes =
        mapOf(
            "Companies/Acme/Acme.md" to
                "---\njob_stage: interviewing\njob_applied: 2026-10-01\njob_next: 2026-11-10T15:30\njob_next_step: \"Second round\"\n---\n# Acme",
            "Companies/Globex/Globex.md" to "---\njob_stage: screening\njob_next: 2026-11-09T14:00\n---\n",
            "Companies/Initech/Initech.md" to "---\njob_stage: applied\n---\n",
            "Companies/Hooli/Hooli.md" to "---\njob_stage: Rejected\n---\n",
            "Companies/Umbrella/Umbrella.md" to "---\njob_stage: rejected\njob_next: 2026-11-01\n---\n",
            "Companies/Stark/Stark.md" to "---\naliases: [Stark Industries]\njob_stage: applied\n---\n",
            "Companies/Wayne/Wayne.md" to "---\nindustry: bats\n---\n",
        )

    private fun applications(): List<JobApplication> =
        notes.mapNotNull { (path, text) ->
            JobBoard.frontMatterValue(text, "job_stage")?.let { stage ->
                JobApplication(
                    path,
                    stage.lowercase(),
                    JobBoard.frontMatterValue(text, "job_next"),
                    JobBoard.frontMatterValue(text, "job_next_step"),
                )
            }
        }

    private fun cards(search: JobSearch): List<JobCard> =
        search.applications.map {
            JobCard(
                it,
                applied =
                    notes[it.path]?.let { text ->
                        JobBoard.frontMatterValue(text, "job_applied")
                    },
            )
        }

    @Test
    fun everyNoteWithAStageIsAnApplication() {
        val search = JobSearch(applications())
        assertThat(search.applications.map { it.company }.sorted())
            .containsExactly("Acme", "Globex", "Hooli", "Initech", "Stark", "Umbrella")
            .inOrder()
        val acme = cards(search).single { it.application.company == "Acme" }
        assertThat(acme.applied).isEqualTo("2026-10-01")
        assertThat(acme.application.nextStep).isEqualTo("Second round")
        assertThat(acme.event?.second).isTrue()
    }

    @Test
    fun stagesAreCountedInASearchsOrder() {
        val search = JobSearch(applications())
        val stages = JobBoard.stages(search, cards(search))
        val counted = (stages.going + stages.closed).filter { it.cards.isNotEmpty() }.map { it.stage to it.cards.size }
        assertThat(counted)
            .containsExactly("applied" to 2, "screening" to 1, "interviewing" to 1, "rejected" to 2)
            .inOrder()
    }

    @Test
    fun theBoardHasAColumnForEachGoingStageAndTheClosedAfter() {
        val search = JobSearch(applications() + JobApplication("Companies/Ghost/Ghost.md", "take-home"))
        val stages = JobBoard.stages(search, cards(search))
        assertThat(stages.going.map { it.stage })
            .containsExactly("applied", "screening", "interviewing", "offer", "accepted", "take-home")
            .inOrder()
        assertThat(
            stages.closed.map { it.stage },
        ).containsExactly("rejected", "withdrawn", "declined", "closed").inOrder()
        assertThat(
            stages.going
                .first()
                .cards
                .map { it.application.company },
        ).containsExactly("Initech", "Stark").inOrder()
        // Umbrella is booked, so it comes before Hooli.
        assertThat(
            stages.closed
                .first()
                .cards
                .map { it.application.company },
        ).containsExactly("Umbrella", "Hooli").inOrder()
        assertThat(stages.isEmpty).isFalse()
        assertThat(JobBoard.stages(JobSearch(emptyList()), emptyList()).isEmpty).isTrue()
    }

    @Test
    fun aStageOrdersBookedThenNewestThenByName() {
        val search = JobSearch(emptyList())
        val stage =
            JobBoard
                .stages(
                    search,
                    listOf(
                        JobCard(JobApplication("B/b.md", "applied"), applied = "2026-09-01"),
                        JobCard(JobApplication("C/c.md", "applied"), applied = "2026-10-01"),
                        JobCard(JobApplication("A/a.md", "applied")),
                        JobCard(JobApplication("D/d.md", "applied", next = "2026-12-20")),
                        JobCard(JobApplication("E/e.md", "applied", next = "2026-12-14T09:00")),
                    ),
                ).going
                .first()
        assertThat(stage.cards.map { it.application.company }).containsExactly("e", "d", "c", "b", "a").inOrder()
    }

    @Test
    fun anEventIsSaidFromToday() {
        val now = ZonedDateTime.of(2026, 11, 8, 9, 0, 0, 0, JobSearch.ZONE)

        fun at(next: String) = JobBoard.whenOf(JobCard(JobApplication("A.md", "screening", next = next)), now)
        assertThat(at("2026-11-08T08:00")).isEqualTo(JobWhen.Passed)
        assertThat(at("2026-11-08")).isEqualTo(JobWhen.Today)
        assertThat(at("2026-11-08T15:00")).isEqualTo(JobWhen.Today)
        assertThat(at("2026-11-09T08:00")).isEqualTo(JobWhen.Tomorrow)
        assertThat(at("2026-11-11")).isEqualTo(JobWhen.InDays(3))
        assertThat(at("2026-11-07")).isEqualTo(JobWhen.Passed)
        assertThat(JobBoard.whenOf(JobCard(JobApplication("A.md", "applied")), now)).isNull()
        assertThat(at("soon")).isNull()
    }

    @Test
    fun anEventWithinDaysEndsAtTheMidnightAfter() {
        val now = ZonedDateTime.of(2026, 11, 8, 9, 0, 0, 0, JobSearch.ZONE)
        val card = JobCard(JobApplication("A.md", "screening", next = "2026-11-10T15:30"))
        assertThat(JobBoard.whenOf(card, now)).isEqualTo(JobWhen.InDays(2))
        assertThat(JobBoard.whenOf(card, now.plusDays(1))).isEqualTo(JobWhen.Tomorrow)
    }

    @Test
    fun aPropertysLineIsFoundInTheFrontMatter() {
        val text = "---\njob_stage: applied\njob_next: \"2026-11-10T15:30\"\n---\njob_next: no\n"
        assertThat(JobBoard.frontMatterValue(text, "job_next")).isEqualTo("2026-11-10T15:30")
        assertThat(JobBoard.frontMatterValue(text, "JOB_STAGE")).isEqualTo("applied")
        assertThat(JobBoard.frontMatterValue(text, "job_band")).isNull()
        assertThat(JobBoard.frontMatterValue("# No front matter\njob_next: x", "job_next")).isNull()
    }

    @Test
    fun aStageIsWrittenAsTheFormWritesAProperty() {
        val note =
            "---\naliases: [Acme Inc]\njob_stage: \"applied\"\njob_roles:\n  - Engineer\n---\n" +
                "# Acme\njob_stage: applied\n"
        val moved = JobBoard.moved(note, "applied", "screening")
        assertThat(moved).isEqualTo(note.replaceFirst("job_stage: \"applied\"", "job_stage: \"screening\""))
        assertThat(moved.lines().size).isEqualTo(note.lines().size)
        // Moved already: the stage is no longer the one the card showed.
        assertThrows(PropertyFailure::class.java) { JobBoard.moved(moved, "applied", "offer") }
        assertThrows(PropertyFailure::class.java) { JobBoard.moved("# Acme\n", "applied", "screening") }
        assertThat(JobBoard.moved("---\nJob_Stage: Applied\n---\n", "applied", "offer"))
            .isEqualTo("---\nJob_Stage: offer\n---\n")
        assertThrows(PropertyFailure::class.java) {
            JobBoard.moved("---\nbase: &b x\njob_stage: applied\n---\n", "applied", "offer")
        }
        // The anchor is the front matter the edit was read from.
        val (frontMatter, _) = JobBoard.stageEdit(note, "applied", "screening")
        assertThat(note).startsWith(frontMatter)
        assertThat(JobBoard.moved(note, "applied", "applied")).isEqualTo(note)
    }

    @Test
    fun aGoingNoteWithNothingNewIsQuiet() {
        val rules = QuietRules(listOf("job_stage" to "applied"), 30)
        val today = LocalDate.of(2026, 11, 6)
        val quiet = "---\njob_stage: applied\njob_applied: 2026-09-01\n---\n**2026-09-20:** No answer.\n"
        val found = rules.quiet(quiet, today)
        assertThat(found).isEqualTo(QuietNote(2, "job_stage: applied", LocalDate.of(2026, 9, 20), 47))
        assertThat(found?.message).isEqualTo(
            "job_stage: applied, and nothing in the note is dated after 2026-09-20 (47 days): record what happened, or close it",
        )
        assertThat(rules.quiet(quiet.replace("**2026-09-20:**", "**2026-10-20:**"), today)).isNull()
        assertThat(rules.quiet(quiet.replace("applied\n", "rejected\n"), today)).isNull()
        assertThat(rules.quiet("---\njob_stage: applied\n---\nText\n", today)).isNull()
        assertThat(rules.quiet("$quiet\n**Where it stands (2026-11-01):** Waiting.\n", today)).isNull()
        assertThat(rules.quiet("$quiet\n**2026-11-01x** not an entry\n", today)).isNotNull()
    }

    @Test
    fun theRulesComeFromTheVaultsAuditFile() {
        assertThat(QuietRules.read(null)).isEqualTo(QuietRules.STANDARD)
        assertThat(QuietRules.STANDARD.days).isEqualTo(30)
        assertThat(QuietRules.STANDARD.active.map { it.second }).containsExactly("applied", "screening", "interviewing")
        val audit =
            QuietRules.read(
                "[audit]\nactive = [\"job_stage=applied\", \"job_stage=screening\"]\nquiet_days = 21\n",
            )
        assertThat(audit).isEqualTo(QuietRules(listOf("job_stage" to "applied", "job_stage" to "screening"), 21))
        assertThat(QuietRules.read("[check]\nmemory = true\n")).isEqualTo(QuietRules.STANDARD)
        assertThat(QuietRules.read("[check]\nquiet_days = 14\n[audit]\nquiet_days = 10\n").days).isEqualTo(10)
        assertThat(QuietRules.pair("job_stage = screening")).isEqualTo("job_stage" to "screening")
        assertThat(QuietRules.pair("nothing")).isNull()
    }

    @Test
    fun onlyGoingApplicationsAreReadForQuiet() {
        val search = JobSearch(applications())
        val read = mutableListOf<String>()
        JobBoard.cards(search, QuietRules.STANDARD, LocalDate.of(2026, 11, 6)) { path ->
            read += path
            notes[path]
        }
        assertThat(read).containsNoneOf("Companies/Hooli/Hooli.md", "Companies/Umbrella/Umbrella.md")
        assertThat(read).contains("Companies/Initech/Initech.md")
    }

    @Test
    fun readingNeverFails() {
        val random = Random(SEED)
        val pieces =
            listOf(
                "---",
                "job_stage: applied",
                "Job_Stage: \"x\"",
                "job_next: ",
                "**2026-",
                "**Where it stands (",
                "\r",
                ":",
                "- a",
                "&a",
                "",
            )
        repeat(RUNS) {
            val note = List(random.nextInt(LINES)) { pieces.random(random) + pieces.random(random) }.joinToString("\n")
            QuietRules.STANDARD.quiet(note, LocalDate.of(2026, 11, 6))
            JobBoard.frontMatterValue(note, "job_stage")
            val moved = runCatching { JobBoard.moved(note, "applied", "screening") }.getOrNull()
            if (moved != null && moved != note) {
                assertThat(moved.lines().size).isEqualTo(note.lines().size)
                val changed = moved.lines().zip(note.lines()).filter { (a, b) -> a != b }
                assertThat(changed).hasSize(1)
                assertThat(changed.single().first.lowercase()).contains("job_stage")
            }
        }
    }

    private companion object {
        const val SEED = 7
        const val RUNS = 2_000
        const val LINES = 8
    }
}
