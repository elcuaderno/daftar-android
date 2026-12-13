package me.parham1995.notes.data

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** The search bar's recent searches: newest first, once each, eight at most, per vault. */
class RecentSearchesTest {
    @Test
    fun `a search goes first and is kept once`() {
        val list = RecentSearches.add(listOf("garden", "Bread"), " bread ")
        assertThat(list).containsExactly("bread", "garden").inOrder()
    }

    @Test
    fun `a blank search is not kept, and the list stops at eight`() {
        assertThat(RecentSearches.add(listOf("a"), "  ")).containsExactly("a")
        val many = (1..10).fold(emptyList<String>()) { list, n -> RecentSearches.add(list, "q$n") }
        assertThat(many).hasSize(RecentSearches.KEPT)
        assertThat(many.first()).isEqualTo("q10")
    }

    @Test
    fun `each vault keeps its own list through the text it is stored as`() {
        val all = mapOf(1L to listOf("tasks", "path:Garden -red"), 2L to listOf("rent"))
        assertThat(RecentSearches.decode(RecentSearches.encode(all))).isEqualTo(all)
        assertThat(RecentSearches.decode("not a line\n3\t\n4\tok")).isEqualTo(mapOf(4L to listOf("ok")))
    }
}
