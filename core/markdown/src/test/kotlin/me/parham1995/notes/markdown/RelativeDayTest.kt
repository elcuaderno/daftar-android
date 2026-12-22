package me.parham1995.notes.markdown

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

/** What a list says of a task's day: every case that matters is a boundary. */
class RelativeDayTest {
    private val today = LocalDate.of(2026, 12, 1)

    private fun at(
        days: Long,
        due: Boolean = true,
    ) = RelativeDay.of(today.plusDays(days), today, due)

    @Test
    fun `a day near today is said in words`() {
        assertThat(at(0)).isEqualTo(RelativeDay.Today)
        assertThat(at(1)).isEqualTo(RelativeDay.Tomorrow)
        assertThat(at(2)).isEqualTo(RelativeDay.InDays(2))
        assertThat(at(7)).isEqualTo(RelativeDay.InDays(7))
        assertThat(at(-1)).isEqualTo(RelativeDay.Late(1))
        assertThat(at(-30)).isEqualTo(RelativeDay.Late(30))
    }

    @Test
    fun `a far day is a date, with its year when that is another`() {
        assertThat(at(8)).isEqualTo(RelativeDay.On(LocalDate.of(2026, 12, 9), late = false, withYear = false))
        assertThat(at(40)).isEqualTo(RelativeDay.On(LocalDate.of(2027, 1, 10), late = false, withYear = true))
        assertThat(at(-31)).isEqualTo(RelativeDay.On(LocalDate.of(2026, 10, 31), late = true, withYear = false))
    }

    @Test
    fun `only a due day that passed is late`() {
        assertThat(at(-3).isLate).isTrue()
        assertThat(at(-31).isLate).isTrue()
        assertThat(at(-3, due = false)).isEqualTo(RelativeDay.Ago(3))
        assertThat(at(-3, due = false).isLate).isFalse()
        assertThat(at(-31, due = false).isLate).isFalse()
        listOf(0L, 1L, 5L, 90L).forEach { assertThat(at(it).isLate).isFalse() }
    }

    @Test
    fun `a Persian task says its day in Persian`() {
        assertThat(at(-3).inPersian(today)).isEqualTo("۳ روز تأخیر")
        assertThat(at(-4, due = false).inPersian(today)).isEqualTo("۴ روز پیش")
        assertThat(at(0).inPersian(today)).isEqualTo("امروز")
        assertThat(at(1).inPersian(today)).isEqualTo("فردا")
        assertThat(at(2).inPersian(today)).isEqualTo("۲ روز دیگر")
        assertThat(at(24).inPersian(today)).isEqualTo("۴ دی")
    }
}
