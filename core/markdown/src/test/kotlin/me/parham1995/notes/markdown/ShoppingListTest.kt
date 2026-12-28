package me.parham1995.notes.markdown

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

/** The tests every app must have of `shopping-list.md` in daftar-linux's `docs/specs/`, by name. */
class ShoppingListTest {
    private val today = "2026-12-27"
    private val note =
        "## Food\n\n- [ ] Bread ➕ 2026-12-20\n- [x] Milk ✅ 2026-12-01\n- [x] milk ✅ 2026-12-10\n" +
            "- [x] Rice ✅ 2026-12-12\n\n## House\n\n- [ ] Lamp\n"

    @Test
    fun whatIsToBuy() {
        assertThat(ShoppingList.toBuy(note).map { it.section to it.text })
            .containsExactly("Food" to "Bread", "House" to "Lamp")
            .inOrder()
    }

    @Test
    fun boughtBefore() {
        assertThat(ShoppingList.boughtBefore(note)).containsExactly("milk", "Rice").inOrder()
        assertThat(ShoppingList.boughtBefore("$note- [ ] Milk\n")).containsExactly("Rice")
    }

    /** `tasks.default_scheduled` has no way in: the edit writes the created day and nothing else. */
    @Test
    fun anItemHasNoDay() {
        assertThat(VaultEdits.addToBuy("Eggs", today, "Shopping.md")(note))
            .isEqualTo(note.replace("2026-12-12\n", "2026-12-12\n- [ ] Eggs ➕ 2026-12-27\n"))
    }

    @Test
    fun anItemIsAddedOnce() {
        assertThat(VaultEdits.addToBuy(" bread ", today, "Shopping.md")(note)).isNull()
        assertThat(ShoppingList.has(note, " bread ")).isTrue()
        assertThat(VaultEdits.addToBuy("كره", today, "Shopping.md")("- [ ] کره\n")).isNull()
        assertThat(ShoppingList.has(note, "Eggs")).isFalse()
    }

    @Test
    fun aNewNote() {
        assertThat(VaultEdits.addToBuy("Eggs", today, "Shopping.md")(null)).isEqualTo("- [ ] Eggs ➕ 2026-12-27\n")
        assertThat(
            VaultEdits.addToBuy("Eggs", today, "Shopping.md")("# Shop\n"),
        ).isEqualTo("# Shop\n\n- [ ] Eggs ➕ 2026-12-27\n")
    }

    @Test
    fun whatIsWrittenUnderTheLastItemStaysUnderIt() {
        assertThat(ShoppingList.added("- [ ] Bread\n    the dark one\n", "Eggs", today, "Shopping.md"))
            .isEqualTo("- [ ] Bread\n    the dark one\n- [ ] Eggs ➕ 2026-12-27\n")
        assertThat(ShoppingList.added("- [ ] Bread\r\n\r\nEnd\r\n", "Eggs", today, "Shopping.md"))
            .isEqualTo("- [ ] Bread\r\n- [ ] Eggs ➕ 2026-12-27\r\n\r\nEnd\r\n")
        assertThat(ShoppingList.added("- [ ] Bread", "Eggs", today, "Shopping.md"))
            .isEqualTo("- [ ] Bread\n- [ ] Eggs ➕ 2026-12-27\n")
    }

    @Test
    fun anItemKeepsItsLines() {
        val two = "## A\n\n- [ ] Bread\n    - brown\n\n## A\n\n- [ ] Lamp\n"
        assertThat(ShoppingList.added(two, "Eggs", today, "Shopping.md"))
            .isEqualTo(two.replace("- brown\n", "- brown\n- [ ] Eggs ➕ 2026-12-27\n"))
        val coded = "- [ ] Bread\n\n    ```text\nx\n    ```\n"
        assertThat(ShoppingList.added(coded, "Eggs", today, "Shopping.md"))
            .isEqualTo("$coded- [ ] Eggs ➕ 2026-12-27\n")
    }

    @Test
    fun anOpenCodeBlockIsRefused() {
        val refused =
            assertThrows(OpenCodeBlock::class.java) {
                VaultEdits.addToBuy("Eggs", today, "Tasks/Shopping.md")("```text\nx\n")
            }
        assertThat(refused).hasMessageThat().isEqualTo("A code block in Tasks/Shopping.md is not closed")
    }
}
