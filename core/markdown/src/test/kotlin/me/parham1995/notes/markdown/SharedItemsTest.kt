package me.parham1995.notes.markdown

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/** The tests of `shopping-list.md` §2.1 in daftar-linux's `docs/specs/`, by name: a shared text as items to buy. */
class SharedItemsTest {
    private val chat =
        "[11:58, 30/12/2026] Sara Example: Eggs\nSoap (jabón)\n[11:59, 30/12/2026] Sara Example: Milk: 2 bottles"

    /** One message of one item, as the chats write them. */
    private val messages =
        listOf(
            "[30/12/2026, 11:58:03] Sara: Eggs",
            "30/12/2026, 11:58 - Sara: Eggs",
            "12/30/26, 11:58\u202FPM - Sara: Eggs",
            "[۱۱:۵۸، ۱۴۰۵/۱۰/۰۹] سارا: Eggs",
            "[30/12, 11:58] Sara: Eggs",
            "[12/30, 11:58 AM] Sara: Eggs",
            "[۱۱:۵۸، ۱۰/۰۹] سارا: Eggs",
            "Sara, [30/12/2026 11:58]\nEggs",
        )

    private val marked =
        "- Eggs\n* Milk\n• Rice\n1. Bread\n2) Soap\n- [ ] Lamp ➕ 2026-12-20 ⏳ 2026-12-30\n" +
            "- [x] Tea ✅ 2026-12-01\n☐ Rope\n☑ Paint\n## Food\n---\n> Tape"

    private val asTheyAre =
        listOf(
            "[big] onions: 2",
            "[2 kg] rice",
            "Milk: 2 bottles",
            "11:58 train ticket",
            "30/12 party cups",
            "12:30 - 2 lemons",
            "1.5 L juice",
            "2 kg rice",
            "7up",
            "3 eggs",
            "-5 bags",
            "salt, pepper",
            "half-fat milk",
            "Soap (jabón)",
        )

    @Test
    fun aChatIsItsItems() {
        assertThat(SharedItems.of(chat)).containsExactly("Eggs", "Soap (jabón)", "Milk: 2 bottles").inOrder()
        messages.forEach { assertWithMessage(it).that(SharedItems.of(it)).containsExactly("Eggs") }
    }

    @Test
    fun theOtherShapesOfAStamp() {
        listOf(
            "[2026-12-30, 9:05 a.m.] Sara: Eggs",
            "30.12.26 9:05 p. m. – Sara: Eggs",
            "[۱۴۰۵/۱۰/۰۹، ۱۱:۵۸ ق.ظ] سارا: Eggs",
            "\u200E[30/12/2026, 11:58] ~\u00A0Sara:\u200E Eggs <This message was edited>",
            "> [30/12/2026, 11:58] Sara: - [ ] Eggs",
            "[30/12/2026, 11:58] Eggs",
        ).forEach { assertWithMessage(it).that(SharedItems.of(it)).containsExactly("Eggs") }
        // The name ends at a colon with a space after it, and is no longer than a name.
        assertThat(SharedItems.of("[30/12/2026, 11:58] ratio 1:2 glue")).containsExactly("ratio 1:2 glue")
        val long = "a".repeat(61) + ": b"
        assertThat(SharedItems.of("[30/12/2026, 11:58] $long")).containsExactly(long)
        assertThat(SharedItems.of("[30/12/2026, 11:58] Sara:\nEggs")).containsExactly("Eggs")
    }

    @Test
    fun listMarksAreTakenOff() {
        assertThat(SharedItems.of(marked))
            .containsExactly("Eggs", "Milk", "Rice", "Bread", "Soap", "Lamp", "Rope", "Tape")
            .inOrder()
        assertThat(SharedItems.of("☑\uFE0F Tea\n✅ Rice\n✔ Milk\n[X] Lamp\n- [ ]\n-")).isEmpty()
    }

    @Test
    fun whatOnlyLooksLikeAPrefixStays() {
        assertThat(SharedItems.of(asTheyAre.joinToString("\n"))).isEqualTo(asTheyAre)
        // A date with no year is a stamp only in square brackets and with a time.
        val short = listOf("30/12, 11:58 - Sara: Eggs", "[30/12] party cups", "[1/2] lemon", "[11:58] train ticket")
        assertThat(SharedItems.of(short.joinToString("\n"))).isEqualTo(short)
        // A task's mark that is all the line says is what it says.
        assertThat(SharedItems.of("🔁 batteries")).containsExactly("🔁 batteries")
    }

    @Test
    fun sharedItemsAreReadOnce() {
        val twice = "Eggs ⏳ 2026-12-30 ⏳ 2026-12-31 <This message was edited>"
        (messages + asTheyAre + listOf(chat, marked, twice)).forEach { text ->
            val items = SharedItems.of(text)
            assertWithMessage(text).that(SharedItems.of(items.joinToString("\n"))).isEqualTo(items)
        }
        assertThat(SharedItems.of(twice)).containsExactly("Eggs")
    }

    @Test
    fun aLineEndsAtAnyBreak() {
        listOf("\n", "\r\n", "\r", "\u2028", "\u2029", "\n\n").forEach { end ->
            assertThat(
                SharedItems.of("Eggs${end}half\u00A0fat milk$end"),
            ).containsExactly("Eggs", "half fat milk").inOrder()
        }
        assertThat(SharedItems.of("نیم\u200Cکره")).containsExactly("نیم\u200Cکره")
    }

    @Test
    fun whatAChatOrAMailAddsIsLeftOut() {
        val text =
            "[30/12/2026, 11:58] Sara: <Media omitted>\n" +
                "On Wed, 30 Dec 2026 at 11:58, Sara Example wrote:\n> Eggs\n<Media omitted> <This message was edited>\n🛒"
        assertThat(SharedItems.of(text)).containsExactly("Eggs")
    }
}
