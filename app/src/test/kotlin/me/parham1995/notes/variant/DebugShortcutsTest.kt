package me.parham1995.notes.variant

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

/**
 * The debug build's copy of `res/xml/shortcuts.xml`. A shortcut's intent names
 * its package outright, and resources get no `${applicationId}`, so the debug
 * build (`me.parham1995.notes.debug`) carries its own copy; with the main one,
 * a shortcut of the debug app would open the release app. The copy differs
 * only in that package, so a shortcut added to one and not the other fails here.
 */
class DebugShortcutsTest {
    @Test
    fun `the debug copy is the main file with the debug package`() {
        val main = File("src/main/res/xml/shortcuts.xml").readText()
        val debug = File("src/debug/res/xml/shortcuts.xml").readText()
        val release = """android:targetPackage="me.parham1995.notes""""

        assertThat(main).contains(release)
        assertThat(debug).isEqualTo(main.replace(release, """android:targetPackage="me.parham1995.notes.debug""""))
    }
}
