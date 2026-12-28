package me.parham1995.notes.obsidian

import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.AreaColor
import me.parham1995.notes.markdown.AreaMap
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.MarkdownParser
import me.parham1995.notes.markdown.TaskExtractor
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.markdown.TodayLayout
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.markdown.WorkTask
import org.junit.Test
import java.time.LocalDate

/**
 * Areas, the focus and the drawer's places (`redesign.md` in daftar-linux's
 * `docs/specs/`, section 17.1 and tests 9, 12 and 21), by the spec's names.
 * `doctor`'s parts are `daftar-cli`'s and are not on the phone.
 */
class AreasTest {
    /** The vault's areas of section 2.4. */
    private val vault =
        """
        [areas.hatchup]
        name = "HatchUp"
        tasks = ["Tasks/HatchUp.md"]
        folders = ["Companies/Hatchup"]
        order = 1

        [areas.avee]
        name = "Avee Health"
        tasks = ["Tasks/Avee Health.md"]
        folders = ["Companies/Avee Health"]
        order = 2

        [areas.baly]
        name = "Baly"
        tasks = ["Tasks/Baly.md"]
        folders = ["Companies/Baly"]
        order = 3

        [areas.rahacloud]
        name = "RahaCloud"
        tasks = ["Tasks/RahaCloud.md"]
        folders = ["Companies/Raha Cloud"]
        order = 4

        [areas.bitbarg]
        name = "Bitbarg"
        tasks = ["Tasks/Bitbarg.md"]
        folders = ["Companies/Bitbarg"]
        order = 5

        [areas.snapp]
        name = "Snapp"
        tasks = ["Tasks/Snapp!.md"]
        folders = ["Companies/Snapp"]
        order = 6

        [areas.jobs]
        name = "Job search"
        tasks = ["Tasks/Interviews.md"]
        jobs = true
        icon = "briefcase"
        color = "green"
        order = 7

        [areas.personal]
        name = "Personal"
        tasks = ["Tasks/Personal.md", "Tasks/Loans.md", "Tasks/Shopping.md"]
        icon = "house"
        color = "pink"
        order = 8
        """.trimIndent()

    private val areas = AreaConfig.read(vault)

    private fun map(applications: List<String> = emptyList()) = AreaMap(areas, applications)

    @Test
    fun areasAreReadFromTheSettings() {
        val read =
            AreaConfig.read(
                """
                [areas.hatchup]
                name = "HatchUp"
                tasks = ["Tasks/HatchUp.md"]
                folders = ["/Companies/Hatchup/"]
                color = "teal"
                order = 2

                [areas.jobs]
                jobs = true
                order = 1
                """.trimIndent(),
            )
        assertThat(read.map { it.id }).containsExactly("jobs", "hatchup").inOrder()
        assertThat(read[1].folders).containsExactly("Companies/Hatchup")
        assertThat(read[1].color).isEqualTo(AreaColor.GREY)
        assertThat(read[0].name).isEqualTo("jobs")
        assertThat(
            AreaConfig.read(
                """
                [areas."Avee Health"]
                tasks = ["Tasks/Avee Health.md"]

                [areas.empty]
                name = "Empty"

                [areas.root]
                folders = [""]
                """.trimIndent(),
            ),
        ).isEmpty()
        assertThat(AreaConfig.read("")).isEmpty()
        assertThat(AreaConfig.read(null)).isEmpty()
        // An area whose note does not exist yet is an area like the others.
        val nope = AreaConfig.read("[areas.bitbarg]\ntasks = [\"Tasks/Nope.md\"]\n")
        assertThat(nope.map { it.id }).containsExactly("bitbarg")
        // Areas are shared: a platform's table of them is ignored.
        assertThat(AreaConfig.read("[macos.areas.x]\ntasks = [\"Tasks/X.md\"]\n")).isEmpty()
        assertThat(AreaConfig.read("[android.areas.x]\ntasks = [\"Tasks/X.md\"]\n")).isEmpty()
        // An order out of range is 0, and the vault's areas come in theirs.
        assertThat(AreaConfig.read("[areas.a]\njobs = true\norder = 5000\n").single().order).isEqualTo(0)
        assertThat(areas.map { it.id })
            .containsExactly("hatchup", "avee", "baly", "rahacloud", "bitbarg", "snapp", "jobs", "personal")
            .inOrder()
        // The allow-list lets the tables through without refusing them.
        assertThat(SettingsFromVault.resolved(vault).refused).isEmpty()
    }

    @Test
    fun aNoteBelongsToItsTaskFileThenItsFolder() {
        val map = map()
        assertThat(map.areaOf("Tasks/HatchUp.md")?.id).isEqualTo("hatchup")
        assertThat(map.areaOf("Companies/Hatchup/Bayat Staff Panel.md")?.id).isEqualTo("hatchup")
        assertThat(map.areaOf("tasks/snapp!.md")?.id).isEqualTo("snapp")
        assertThat(map.areaOf("Companies/HatchupX/a.md")).isNull()
        assertThat(map.areaOf("Tasks/Teaching.md")).isNull()
        assertThat(map.areaOf("Tasks/Elaheh Interviews.md")).isNull()
        assertThat(map.areaOf("Tasks/Loans.md")?.id).isEqualTo("personal")
        // A file that is no note takes the folder step only.
        assertThat(map.areaOf("Companies/Hatchup/logo.svg")?.id).isEqualTo("hatchup")
    }

    @Test
    fun theJobSearchTakesApplicationsAndTheirFolders() {
        val map =
            map(listOf("Companies/Langfuse/Langfuse.md", "Companies/Acme.md", "Companies/Snapp/Snapp.md"))
        assertThat(map.areaOf("Companies/Langfuse/Langfuse.md")?.id).isEqualTo("jobs")
        assertThat(map.areaOf("Companies/Langfuse/Interview Preparation.md")?.id).isEqualTo("jobs")
        assertThat(map.areaOf("Companies/Acme.md")?.id).isEqualTo("jobs")
        assertThat(map.areaOf("Companies/Other.md")).isNull()
        assertThat(map.areaOf("Companies/Snapp/Snapp.md")?.id).isEqualTo("snapp")
    }

    @Test
    fun theMostSpecificFolderWins() {
        val two =
            AreaConfig.read(
                "[areas.a]\nfolders = [\"Companies\"]\norder = 1\n[areas.b]\nfolders = [\"Companies/Snapp\"]\norder = 2\n",
            )
        assertThat(AreaMap(two).areaOf("Companies/Snapp/x.md")?.id).isEqualTo("b")
        assertThat(AreaMap(two).areaOf("Companies/Baly/x.md")?.id).isEqualTo("a")
        val withTasks =
            AreaConfig.read(
                "[areas.a]\nfolders = [\"Companies\"]\ntasks = [\"Companies/Snapp/Tasks.md\"]\norder = 1\n" +
                    "[areas.b]\nfolders = [\"Companies/Snapp\"]\norder = 2\n",
            )
        assertThat(AreaMap(withTasks).areaOf("Companies/Snapp/Tasks.md")?.id).isEqualTo("a")
        val both =
            AreaConfig.read(
                "[areas.x]\ntasks = [\"Tasks/X.md\"]\norder = 2\n[areas.y]\ntasks = [\"Tasks/X.md\"]\norder = 1\n",
            )
        assertThat(AreaMap(both).areaOf("Tasks/X.md")?.id).isEqualTo("y")
    }

    private fun items(vararg notes: Pair<String, String>): WorkItems =
        WorkItems(
            notes.flatMap { (path, text) ->
                TaskExtractor.extract(MarkdownParser.parseNote(text)).map { WorkTask.of(path, it) }
            },
            emptyList(),
            TaskStatuses.DEFAULT,
        )

    @Test
    fun aTaskIsInItsNotesArea() {
        val items = items("Tasks/HatchUp.md" to "- [ ] T [epic:: [[Personal Epic]]]")
        val map = map()
        assertThat(map.areaOf(items.tasks.single().path)?.id).isEqualTo("hatchup")
        val personal = AreaConfig.read("[areas.personal]\nfolders = [\"Personal\"]\n")
        assertThat(AreaMap(personal).areaOf("Personal/Personal Epic.md")?.id).isEqualTo("personal")
    }

    @Test
    fun theFocusNarrowsTasks() {
        val items =
            items(
                "Tasks/HatchUp.md" to "- [ ] h",
                "Tasks/Personal.md" to "- [ ] p\n- [ ] q [waiting:: Sara]",
                "Tasks/Teaching.md" to "- [ ] t",
            )
        val map = map()
        val today = LocalDate.of(2026, 12, 1)

        fun ready(focus: Focus?) =
            items
                .ready(
                    today,
                ).flatMap { it.tasks }
                .filter { map.shows(focus, items.tasks[it].path) }
                .map { items.tasks[it].text }

        fun waiting(focus: Focus?) =
            items
                .waiting()
                .flatMap { it.tasks }
                .filter {
                    map.shows(
                        focus,
                        items.tasks[it].path,
                    )
                }.map { items.tasks[it].text }
        assertThat(ready(Focus.On("hatchup"))).containsExactly("h")
        assertThat(ready(Focus.NoArea)).containsExactly("t")
        assertThat(ready(null)).containsExactly("h", "p", "q", "t")
        assertThat(waiting(Focus.On("personal"))).containsExactly("q")
        assertThat(waiting(Focus.On("hatchup"))).isEmpty()
    }

    @Test
    fun aForgottenAreaClearsTheFocus() {
        assertThat(Focus.read("bayat", areas)).isNull()
        assertThat(Focus.read("hatchup", areas)).isEqualTo(Focus.On("hatchup"))
        assertThat(Focus.read("none", areas)).isEqualTo(Focus.NoArea)
        assertThat(Focus.read("hatchup", emptyList())).isNull()
        // With no area there is no Areas section in the drawer.
        assertThat(DrawerPlaces.groups(emptyList()).map { it.section }).doesNotContain(DrawerSection.AREAS)
        assertThat(Focus.said(Focus.NoArea)).isEqualTo("none")
    }

    /** Android's drawer: Now, Work (Tasks, Epics and Job Search; Review when built), the areas, then the notes' parts. */
    @Test
    fun thePlacesAreInTheirOrder() {
        val groups = DrawerPlaces.groups(areas.map { it.id })
        assertThat(groups.flatMap { it.rows })
            .containsExactly(
                "inbox",
                "today",
                "upcoming",
                "dates-ahead",
                "tasks",
                "epics",
                "job-search",
                "area:hatchup",
                "area:avee",
                "area:baly",
                "area:rahacloud",
                "area:bitbarg",
                "area:snapp",
                "area:jobs",
                "area:personal",
                "area:none",
                "bookmarks",
                "recent",
                "files",
            ).inOrder()
        val withEverything = Place.entries.toSet()
        assertThat(
            DrawerPlaces.groups(emptyList(), built = withEverything).first { it.section == DrawerSection.WORK }.rows,
        ).containsExactly("tasks", "epics", "job-search", "review")
            .inOrder()
    }

    @Test
    fun whatTheVaultOffersHasARow() {
        val offered = setOf("trackers", "shopping", DrawerPlaces.REVIEW_LATE)
        val groups = DrawerPlaces.groups(emptyList(), offered = offered)
        assertThat(groups.first { it.section == DrawerSection.NOW }.rows)
            .containsExactly("inbox", "today", "upcoming", "trackers", "dates-ahead", "shopping")
            .inOrder()
        assertThat(groups.first { it.section == DrawerSection.WORK }.rows)
            .containsExactly("tasks", "epics", "job-search", "review-late")
            .inOrder()
    }

    @Test
    fun aHiddenRowStaysHiddenAndAnEmptySectionGoes() {
        fun sidebar(text: String) = SidebarConfig.of(SettingsFromVault.resolved(text))

        val upcoming = sidebar("[sidebar]\nhidden = [\"upcoming\", \"nope\"]\n")
        assertThat(
            DrawerPlaces.groups(emptyList(), upcoming.hidden).first().rows,
        ).containsExactly("inbox", "today", "dates-ahead").inOrder()
        val notes = sidebar("[sidebar]\nhidden = [\"bookmarks\", \"recent\", \"files\"]\n")
        assertThat(
            DrawerPlaces.groups(emptyList(), notes.hidden).map { it.section },
        ).doesNotContain(DrawerSection.NOTES)
        val baly = sidebar("[sidebar]\nhidden = [\"area:baly\"]\n")
        assertThat(
            DrawerPlaces.groups(areas.map { it.id }, baly.hidden).flatMap { it.rows },
        ).doesNotContain("area:baly")
        // A hidden area keeps its focus: the chips and the switcher still offer it.
        assertThat(Focus.read("baly", areas)).isEqualTo(Focus.On("baly"))
        assertThat(sidebar("").tagsFolded).isTrue()
        // The platform's table wins when it has the key.
        assertThat(sidebar("[sidebar]\nhidden = [\"inbox\"]\n[android.sidebar]\nhidden = [\"today\"]\n").hidden)
            .containsExactly("today")
    }

    @Test
    fun theLayoutIsTheSetting() {
        fun layout(text: String) = TodayConfig.layout(SettingsFromVault.resolved(text))
        assertThat(layout("[today]\nlayout = \"full\"\n")).isEqualTo(TodayLayout.FULL)
        assertThat(layout("[today]\nlayout = \"Full\"\n")).isEqualTo(TodayLayout.SHORT)
        assertThat(layout("[today]\nlayout = \"compact\"\n")).isEqualTo(TodayLayout.SHORT)
        assertThat(layout("")).isEqualTo(TodayLayout.SHORT)
    }
}
