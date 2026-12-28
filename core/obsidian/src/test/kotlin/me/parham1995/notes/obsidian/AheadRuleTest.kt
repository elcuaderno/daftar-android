package me.parham1995.notes.obsidian

import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.DateFields
import me.parham1995.notes.markdown.DatesAhead
import me.parham1995.notes.markdown.MarkedDay
import org.junit.Test
import java.time.LocalDate

/** The reminder of `dates-ahead.md` in daftar-linux's `docs/specs/`, section 4, by the name of its test. */
class AheadRuleTest {
    private fun rules(ahead: String) =
        NotificationRule.all(
            SettingsFromVault.resolved("[notifications.rules.documents]\nahead = $ahead\nat = \"10:00\"\n"),
        )

    @Test
    fun anAheadRuleRings() {
        val marked =
            DateFields.read("[expires:: 2027-01-10 Residence card]", "Papers").map { MarkedDay("Papers.md", it) }
        val rule = rules("[\"14\", \"1\"]").single()

        fun body(day: String) = rule.aheadBody(DatesAhead.next(marked, LocalDate.parse(day)))
        assertThat(rule.alertTitle).isEqualTo("Dates ahead")
        assertThat(body("2026-12-27")).isEqualTo("Residence card in 14 days")
        assertThat(body("2026-12-28")).isNull()
        assertThat(body("2027-01-09")).isEqualTo("Residence card tomorrow")
        listOf("[]", "[\"-1\"]", "[\"soon\"]", "[\"3651\"]", "[14]").forEach { assertThat(rules(it)).isEmpty() }
    }

    @Test
    fun theMonthsAreInTheirRange() {
        fun months(said: String) = SettingsFromVault.resolved("[ahead]\nmonths = $said\n").whole("ahead.months")
        assertThat(months("120")).isEqualTo(120)
        assertThat(months("0")).isNull()
        assertThat(months("121")).isNull()
    }
}
