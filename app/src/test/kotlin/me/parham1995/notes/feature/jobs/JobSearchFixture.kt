package me.parham1995.notes.feature.jobs

import me.parham1995.notes.markdown.JobApplication
import me.parham1995.notes.markdown.JobSearch
import me.parham1995.notes.obsidian.JobBoard
import me.parham1995.notes.obsidian.JobCard
import me.parham1995.notes.obsidian.JobStages
import me.parham1995.notes.obsidian.QuietNote
import java.time.LocalDate
import java.time.ZonedDateTime

/** A made-up job search, seen on one fixed morning in Madrid. */
internal object JobSearchFixture {
    val now: ZonedDateTime = ZonedDateTime.of(2026, 11, 8, 9, 0, 0, 0, JobSearch.ZONE)

    private val search =
        JobSearch(
            listOf(
                JobApplication("Companies/Acme/Acme.md", "interviewing", "2026-11-10T15:30", "Second round"),
                JobApplication("Companies/Globex/Globex.md", "screening", "2026-11-08T14:00", "Recruiter call"),
                JobApplication("Companies/Initech/Initech.md", "applied"),
                JobApplication("Companies/Stark/Stark.md", "applied", "2026-11-05"),
                JobApplication("Companies/Hooli/Hooli.md", "rejected"),
            ),
        )

    val stages: JobStages =
        JobBoard.stages(
            search,
            search.applications.map { application ->
                JobCard(
                    application,
                    quiet =
                        if (application.company == "Initech") {
                            QuietNote(2, "job_stage: applied", LocalDate.of(2026, 9, 20), 49)
                        } else {
                            null
                        },
                )
            },
        )
}
