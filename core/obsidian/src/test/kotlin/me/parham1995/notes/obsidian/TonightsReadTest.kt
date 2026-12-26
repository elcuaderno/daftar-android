package me.parham1995.notes.obsidian

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Tonight's read: `tonights-read.md` in daftar-linux's `docs/specs/`,
 * section 7, by the test names the spec gives. The hashes and the orders are
 * the spec's own, so an app that disagrees with another is seen here.
 */
class TonightsReadTest {
    private val night = LocalDate.of(2026, 12, 26)
    private val notes = ('A'..'H').map { "Learning/$it.md" }

    private fun said(toml: String) = TonightsRead.of(SettingsFromVault.resolved(toml))

    private fun letters(paths: List<String>) =
        paths.joinToString("") { it.removePrefix("Learning/").removeSuffix(".md") }

    @Test
    fun theNightTurnsOverAtFour() {
        assertThat(TonightsRead.night(LocalDateTime.of(2026, 12, 27, 0, 30))).isEqualTo(night)
        assertThat(TonightsRead.night(LocalDateTime.of(2026, 12, 27, 3, 59))).isEqualTo(night)
        assertThat(TonightsRead.night(LocalDateTime.of(2026, 12, 27, 4, 0))).isEqualTo(night.plusDays(1))
    }

    @Test
    fun theHashIsFnv() {
        assertThat(TonightsRead.place(2026, "Learning/A.md")).isEqualTo(0xf6966349f7793f6cuL)
        assertThat(TonightsRead.place(night)).isEqualTo(0x24334e11daa9f751uL)
    }

    @Test
    fun theOrderOfANight() {
        assertThat(letters(TonightsRead.order(notes, night))).isEqualTo("CFDEBHAG")
        assertThat(letters(TonightsRead.order(notes.reversed(), night.plusDays(1)))).isEqualTo("HAGCFDEB")
        assertThat(TonightsRead.order(emptyList(), night)).isEmpty()
    }

    @Test
    fun aNewNoteLeavesTheOrderOfTheOthers() {
        val more = TonightsRead.order(notes + "Learning/I.md", night)

        assertThat(more).hasSize(9)
        assertThat(more - "Learning/I.md").isEqualTo(TonightsRead.order(notes, night))
    }

    @Test
    fun theFoldersAreAPath() {
        val read =
            said(
                "[tonight]\nfolders = [\"/Learning/\", \" / \"]\nexclude = [\"Learning/References\", \"Learning/Fruits.md\"]\n",
            )

        assertThat(read.folders).containsExactly("Learning")
        assertThat(read.takes("Learning/Go/Maps.md")).isTrue()
        val others =
            listOf(
                "Learning/Go/Go.md",
                "Learning2/X.md",
                "Learning/References/X.md",
                "Learning/Fruits.md",
                "Tasks/X.md",
            )
        others.forEach {
            assertThat(read.takes(it)).isFalse()
        }
    }

    @Test
    fun theLengthIsTheSettings() {
        val plain = said("[tonight]\nfolders = [\"Learning\"]\n")
        assertThat(listOf(599, 600, 3000, 3001).map(plain::fits)).containsExactly(false, true, true, false).inOrder()

        val short = said("[tonight]\nfolders = [\"Learning\"]\nmin_words = 10\nmax_words = 20\n")
        assertThat(listOf(9, 10, 20, 21).map(short::fits)).containsExactly(false, true, true, false).inOrder()

        // A value that does not fit is as not there.
        assertThat(said("[tonight]\nmin_words = -1\nmax_words = 0\n")).isEqualTo(TonightsRead())
    }

    @Test
    fun theWordsAreOfTheProse() {
        val note = "---\ntags: a b c\n---\nDon't stop.\n\n```yaml\na: b\n```\n\nمی‌خواهم بروم\n"

        assertThat(TonightsRead.words(note)).isEqualTo(4)
        // A longer fence holds a shorter one, another sign does not close it, and one never closed runs to the end.
        assertThat(TonightsRead.words("one\n````\n```\ntwo\n```\n~~~~\n````\nthree")).isEqualTo(2)
        assertThat(TonightsRead.words("one\n~~~\ntwo\nthree")).isEqualTo(1)
        // A rule that nothing closes is no front matter.
        assertThat(TonightsRead.words("---\none two")).isEqualTo(2)
        assertThat(TonightsRead.words("")).isEqualTo(0)
        assertThat(TonightsRead.minutes(1_000)).isEqualTo(5)
        assertThat(TonightsRead.minutes(10)).isEqualTo(1)
    }

    @Test
    fun offWithNoFolders() {
        assertThat(said("").isOn).isFalse()
        assertThat(said("[tonight]\nfolders = []\n").isOn).isFalse()
        assertThat(said("[tonight]\nfolders = [\"/\"]\n").isOn).isFalse()
        assertThat(said("[tonight]\nfolders = [\"Learning\"]\n").isOn).isTrue()
    }

    @Test
    fun aTonightRule() {
        fun rules(keys: String) =
            NotificationRule.all(SettingsFromVault.resolved("[notifications.rules.read]\nat = \"22:30\"\n$keys\n"))

        val rule = rules("tonight = true").single()
        assertThat(rule.tonight).isTrue()
        assertThat(rule.alertTitle).isEqualTo("Tonight's read")
        assertThat(rule.tonightBody("Maps", 7)).isEqualTo("Maps · 7 min")

        assertThat(rules("tonight = true\nmessage = \"Read.\"").single().tonightBody("Maps", 7)).isEqualTo("Read.")
        assertThat(rules("tonight = false")).isEmpty()
        assertThat(rules("tonight = \"yes\"")).isEmpty()
        assertThat(rules("tonight = true\nnote = \"Log.md\"\nheading = \"YYYY\"")).isEmpty()
    }
}
