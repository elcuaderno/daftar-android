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

    @Test
    fun onlyTheBracketsDiffer() {
        val soap = "- [ ] Soap (jabón)\n"
        listOf("soap", "Soap (hand)", "SOAP  (jabón)").forEach {
            assertThat(ShoppingList.find(soap, it)?.text).isEqualTo("Soap (jabón)")
        }
        listOf("Soap dish", "(jabón)").forEach { assertThat(ShoppingList.has(soap, it)).isFalse() }
        assertThat(ShoppingList.has("- [ ] نیم کره\n", "نیم‌کره")).isTrue()
        // As the note reads them: emphasis is not part of the text.
        assertThat(ShoppingList.has("- [ ] **Soap**\n", "soap")).isTrue()
        assertThat(ShoppingList.has(soap, "**Soap**")).isTrue()
        assertThat(
            ShoppingList.boughtBefore(
                "- [x] Soap (hand) ✅ 2026-12-01\n- [x] Tea ✅ 2026-12-05\n- [x] soap ✅ 2026-12-02\n",
            ),
        ).containsExactly("soap", "Tea")
            .inOrder()
    }

    private fun added(
        text: String,
        items: List<String>,
        section: String? = null,
        move: Boolean = false,
    ) = VaultEdits.addToBuy(items, today, "Shopping.md", section, move)(text)

    @Test
    fun anItemGoesInItsSection() {
        assertThat(added(note, listOf("Eggs"), "House")).isEqualTo("$note- [ ] Eggs ➕ 2026-12-27\n")
        assertThat(added(note, listOf("Eggs"), "Food"))
            .isEqualTo(note.replace("2026-12-12\n", "2026-12-12\n- [ ] Eggs ➕ 2026-12-27\n"))
    }

    @Test
    fun anEmptySectionGetsABlankLine() {
        val filled = "## Food\n\n- [ ] Eggs ➕ 2026-12-27\n\n## House\n\n- [ ] Lamp\n"
        assertThat(added("## Food\n\n## House\n\n- [ ] Lamp\n", listOf("Eggs"), "Food")).isEqualTo(filled)
        assertThat(added("## Food\n## House\n\n- [ ] Lamp\n", listOf("Eggs"), "Food")).isEqualTo(filled)
        assertThat(added("## Food\nBy Friday.", listOf("Eggs"), "Food"))
            .isEqualTo("## Food\nBy Friday.\n\n- [ ] Eggs ➕ 2026-12-27\n")
    }

    @Test
    fun aSectionThatIsNotThereIsMade() {
        val made = "$note\n## Corner shop\n\n- [ ] Soap ➕ 2026-12-27\n"
        assertThat(added(note, listOf("Soap"), "Corner shop")).isEqualTo(made)
        assertThat(added(note, listOf("Soap"), " ## Corner\n  shop ")).isEqualTo(made)
        assertThat(added("", listOf("Soap"), "Corner shop"))
            .isEqualTo("## Corner shop\n\n- [ ] Soap ➕ 2026-12-27\n")
        // Nothing but marks is no section.
        assertThat(added(note, listOf("Eggs"), " # ")).isEqualTo(added(note, listOf("Eggs")))
    }

    /** What the note offers and what a person typed name one heading, whatever is in it. */
    @Test
    fun aSectionIsFoundAgain() {
        val headings = "# Shop\n\n## [[Places/Corner|Corner]] *shop*\n\n## #1 Market\n\n## Two  words\n"
        assertThat(ShoppingList.sections(headings)).containsExactly("Corner shop", "#1 Market", "Two words").inOrder()
        ShoppingList.sections(headings).forEach { section ->
            assertThat(added(headings, listOf("Soap"), section)!!.lines().filter { it.startsWith("#") })
                .isEqualTo(headings.lines().filter { it.startsWith("#") })
        }
        listOf("*Big* shop", "Shop C#", "a_b").forEach { section ->
            val once = added("", listOf("Soap"), section)!!
            assertThat(added(once, listOf("Eggs"), section)).isEqualTo("$once- [ ] Eggs ➕ 2026-12-27\n")
        }
    }

    @Test
    fun twoSectionsOfOneName() {
        val two = "## A\n\n- [ ] Rice\n\n## A\n\n- [x] Lamp ✅ 2026-12-01\n"
        assertThat(added(two, listOf("Eggs"), "A")).isEqualTo(two.replace("Rice\n", "Rice\n- [ ] Eggs ➕ 2026-12-27\n"))
        val done = two.replace("[ ] Rice", "[x] Rice")
        assertThat(added(done, listOf("Eggs"), "A")).isEqualTo("$done- [ ] Eggs ➕ 2026-12-27\n")
    }

    @Test
    fun theSectionsOffered() {
        assertThat(ShoppingList.sections("# Shop\n\n## A\n\n## B\n\n## A\n")).containsExactly("A", "B").inOrder()
        assertThat(ShoppingList.sections("# Shop\n\n- [x] Tea\n\n## A\n")).containsExactly("Shop", "A").inOrder()
    }

    @Test
    fun theSectionOfferedIsTheLastAddedTo() {
        assertThat(ShoppingList.offered(note)).isEqualTo("Food")
        assertThat(ShoppingList.offered(note.replace("Lamp", "Lamp ➕ 2026-12-20"))).isEqualTo("House")
        assertThat(ShoppingList.offered(note.replace("[ ]", "[x]"))).isNull()
        assertThat(ShoppingList.offered("- [ ] Tea ➕ 2026-12-21\n\n$note")).isNull()
    }

    @Test
    fun severalAreOneWrite() {
        assertThat(added(note, listOf("Eggs", "bread", "eggs (large)", "Soap"), "House"))
            .isEqualTo("$note- [ ] Eggs ➕ 2026-12-27\n- [ ] Soap ➕ 2026-12-27\n")
        assertThat(added(note, listOf("Bread"), "House")).isNull()
        assertThat(added(note, listOf(" ", ""), "Corner shop")).isNull()
    }

    private fun moved(
        text: String,
        item: String,
        section: String,
        line: Int = text.lines().indexOfFirst { item in it },
    ) = VaultEdits.moveToBuy(line, item, section, "Shopping.md")(text)

    @Test
    fun anItemMovesWithItsLines() {
        val bread = "- [ ] Bread ➕ 2026-12-20 ⏳ 2026-12-30\n    - brown\n"
        val before = "## A\n\n$bread- [ ] Eggs\n\n## B\n\n- [ ] Lamp\n"
        val after = "## A\n\n- [ ] Eggs\n\n## B\n\n- [ ] Lamp\n$bread"
        assertThat(moved(before, "Bread", "B")).isEqualTo(after)
        assertThat(moved(before, "Bread", "A")).isNull()
        // The same move again, its line still the one it had.
        assertThat(moved(after, "Bread", "B", line = 2)).isNull()
        // Two that read the same: the one on the line is the one that goes.
        val two = "## A\n\n- [ ] Eggs\n- [ ] Eggs ➕ 2026-12-20\n\n## B\n"
        assertThat(
            moved(two, "Eggs", "B", line = 3),
        ).isEqualTo("## A\n\n- [ ] Eggs\n\n## B\n\n- [ ] Eggs ➕ 2026-12-20\n")
    }

    @Test
    fun anItemUnderAnotherLosesItsIndentation() {
        val nested = "## A\n\n- [ ] Cake\n    - [ ] Eggs\n        - large\n    - [ ] Milk\n\n## B\n\n- [ ] Lamp\n"
        assertThat(moved(nested, "Eggs", "B"))
            .isEqualTo("## A\n\n- [ ] Cake\n    - [ ] Milk\n\n## B\n\n- [ ] Lamp\n- [ ] Eggs\n    - large\n")
    }

    @Test
    fun theHeadingItLeavesStays() {
        val two = "## A\n\n- [ ] Eggs\n\n## B\n\n- [ ] Lamp\n"
        assertThat(moved(two, "Eggs", "B")).isEqualTo("## A\n\n## B\n\n- [ ] Lamp\n- [ ] Eggs\n")
        assertThat(moved(two, "Lamp", "A")).isEqualTo("## A\n\n- [ ] Eggs\n- [ ] Lamp\n\n## B\n")
        assertThat(moved(two, "Lamp", "C")).isEqualTo("## A\n\n- [ ] Eggs\n\n## B\n\n## C\n\n- [ ] Lamp\n")
    }

    @Test
    fun anItemThatIsGoneIsNotMoved() {
        listOf("Tea", "Rice").forEach { item ->
            assertThrows(TaskNotFound::class.java) { moved(note, item, "House") }
        }
        assertThrows(TaskNotFound::class.java) { VaultEdits.moveToBuy(0, "Tea", "House", "Shopping.md")(null) }
        // A line of a quote cannot be taken out of it.
        assertThrows(TaskNotFound::class.java) { moved("> - [ ] Tea\n\n$note", "Tea", "House") }
    }

    @Test
    fun anItemUnderAnotherHeadingIsMovedByAdd() {
        val left = note.replace("- [ ] Bread ➕ 2026-12-20\n", "")
        assertThat(added(note, listOf("Bread", "Eggs"), "House", move = true))
            .isEqualTo("$left- [ ] Bread ➕ 2026-12-20\n- [ ] Eggs ➕ 2026-12-27\n")
        assertThat(added(note, listOf("Eggs", "Bread"), "House", move = true))
            .isEqualTo("$left- [ ] Eggs ➕ 2026-12-27\n- [ ] Bread ➕ 2026-12-20\n")
        assertThat(added(note, listOf("Bread", "Eggs"), "House")).isEqualTo("$note- [ ] Eggs ➕ 2026-12-27\n")
        // One that is to buy in the section too is there already.
        assertThat(added("$note- [ ] bread\n", listOf("Bread"), "House", move = true)).isNull()
    }

    @Test
    fun whatAnAddFindsIsSaid() {
        val items = listOf("Eggs", "bread", "Lamp", "eggs (large)", " ")
        assertThat(ShoppingList.look(note, items, "House"))
            .isEqualTo(ShoppingList.Look(listOf("Eggs"), listOf("Lamp" to "House"), listOf("bread" to "Food")))
        assertThat(ShoppingList.look(note, items, null))
            .isEqualTo(ShoppingList.Look(listOf("Eggs"), listOf("bread" to "Food", "Lamp" to "House")))
        assertThat(ShoppingList.look(note, listOf("Lamp"), "Corner shop").elsewhere)
            .containsExactly("Lamp" to "House")
    }

    @Test
    fun theLineEndingsAreKept() {
        val windows = note.replace("\n", "\r\n")
        assertThat(added(windows, listOf("Eggs"), "House")).isEqualTo("$windows- [ ] Eggs ➕ 2026-12-27\r\n")
        assertThat(added(windows, listOf("Soap"), "Corner shop"))
            .isEqualTo("$windows\r\n## Corner shop\r\n\r\n- [ ] Soap ➕ 2026-12-27\r\n")
        assertThat(moved(windows, "Bread", "House"))
            .isEqualTo(windows.replace("- [ ] Bread ➕ 2026-12-20\r\n", "") + "- [ ] Bread ➕ 2026-12-20\r\n")
    }

    @Test
    fun aSectionInAnOpenCodeBlockIsRefused() {
        val open = "$note\n```text\nx\n"
        assertThrows(OpenCodeBlock::class.java) { added(open, listOf("Eggs"), "Corner shop") }
        assertThrows(OpenCodeBlock::class.java) { moved(open, "Bread", "Corner shop") }
        // A section above it is none of its business.
        assertThat(
            added(open, listOf("Eggs"), "House"),
        ).isEqualTo(open.replace("Lamp\n", "Lamp\n- [ ] Eggs ➕ 2026-12-27\n"))
    }

    @Test
    fun theUndoSaysWhatWasAdded() {
        fun said(what: EditUndo.What) = EditUndo.label(what, emptyList(), emptyList())
        assertThat(said(EditUndo.What.ToBuy("Shopping", 1, "Eggs", "Corner shop")))
            .isEqualTo("Added Eggs to Corner shop." to "Add Items")
        assertThat(said(EditUndo.What.ToBuy("Shopping", 7, "Eggs", null)))
            .isEqualTo("Added 7 items to Shopping." to "Add Items")
        assertThat(said(EditUndo.What.MovedToBuy("Eggs", "Corner shop")))
            .isEqualTo("Moved Eggs to Corner shop." to "Move Item")
    }

    @Test
    fun anUndoPutsAMovedItemBack() {
        val after = moved(note, "Bread", "House")!!
        val undo = EditUndo.receipt("Shopping.md", note, after, EditUndo.What.MovedToBuy("Bread", "House"))!!
        assertThat(EditUndo.reverted(after, undo)).isEqualTo(note)
    }
}
