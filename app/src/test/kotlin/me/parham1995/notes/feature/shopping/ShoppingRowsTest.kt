package me.parham1995.notes.feature.shopping

import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.data.Shopping
import me.parham1995.notes.markdown.ShoppingList
import org.junit.Test

/** A ticked item stays where it was until the page is closed (`shopping-list.md`, section 2). */
class ShoppingRowsTest {
    private val opened = "2026-12-27"

    private fun list(text: String) =
        Shopping(1, "Shopping.md", ShoppingList.toBuy(text), ShoppingList.bought(text), ShoppingList.boughtBefore(text))

    private val note = "- [ ] Bread\n- [ ] Milk\n- [ ] Rice\n- [x] Milk ✅ 2026-12-01\n"

    @Test
    fun `a ticked item is struck where it stands`() {
        val milk = list(note).toBuy[1]
        val after = list(note.replaceFirst("- [ ] Milk", "- [x] Milk ✅ 2026-12-27"))
        assertThat(rows(after, listOf(milk), opened).map { it.task.text to it.bought })
            .containsExactly("Bread" to false, "Milk" to true, "Rice" to false)
            .inOrder()
        // The page opened again has no memory of it.
        assertThat(rows(after, emptyList(), opened).map { it.task.text }).containsExactly("Bread", "Rice")
    }

    @Test
    fun `an item taken back is one row, and the time it was bought before is none`() {
        val milk = list(note).toBuy[1]
        assertThat(rows(list(note), listOf(milk), opened).map { it.task.text to it.bought })
            .containsExactly("Bread" to false, "Milk" to false, "Rice" to false)
            .inOrder()
    }
}
