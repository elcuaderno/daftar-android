package me.parham1995.notes.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import me.parham1995.notes.data.DarkPalette
import me.parham1995.notes.data.LightPalette
import me.parham1995.notes.obsidian.PaletteTable
import org.junit.Test

/** The themes of `palettes.json` in the app's schemes. */
class ThemesTest {
    private val table = PaletteTable.bundled

    @Test
    fun `every theme is a choice`() {
        assertThat(
            DarkPalette.entries.map { it.key } - setOf("naz", "naz-soft"),
        ).containsExactlyElementsIn(table.dark.keys)
        assertThat(LightPalette.entries.map { it.key } - "daylight").containsExactlyElementsIn(table.light.keys)
    }

    /** A colour the table does not name would stay naz's in every theme. */
    @Test
    fun `the table names every colour of the two palettes`() {
        mapOf(Naz to table.dark, Daylight to table.light).forEach { (palette, themes) ->
            val colours = palette.javaClass.declaredFields.filter { it.type == Long::class.javaPrimitiveType }
            assertThat(colours.size).isAtLeast(MANY)
            colours.forEach { field ->
                field.isAccessible = true
                val rgb = Color(field.getLong(palette).toULong()).toArgb() and RGB
                themes.forEach { (id, theme) ->
                    assertWithMessage("$id, ${field.name}").that(theme.color(rgb)).isNotNull()
                }
            }
        }
    }

    @Test
    fun `a scheme knows its theme, and the base ones have none`() {
        listOf(NazScheme, NazSoftScheme, DaylightScheme).forEach { assertThat(it.themeColors).isNull() }
        val dark = listOf(DarkPalette.CARBON, DarkPalette.NITIDO_NOCHE).map { it.scheme }
        val light = listOf(LightPalette.ALBERO, LightPalette.NITIDO).map { it.scheme }
        (dark + light).forEach { scheme ->
            assertThat(scheme.themeColors?.scheme).isSameInstanceAs(scheme)
            // A widget lets the wallpaper through the background.
            assertThat(scheme.copy(background = Color.Transparent).themeColors?.scheme).isSameInstanceAs(scheme)
        }
        assertThat((dark + light).map { it.themeColors }.distinct()).hasSize(dark.size + light.size)
        assertThat(DarkPalette.CARBON.scheme.background).isEqualTo(Color.Black)
        assertThat(LightPalette.ALBERO.scheme.background).isEqualTo(Color(0xFFF7EEDC))
    }

    @Test
    fun `a code block's panel is dark on every page`() {
        assertThat(DaylightScheme.codePanel).isSameInstanceAs(NazScheme)
        assertThat(LightPalette.ALBERO.scheme.codePanel).isSameInstanceAs(NazScheme)
        assertThat(LightPalette.NITIDO.scheme.codePanel).isSameInstanceAs(DarkPalette.NITIDO_NOCHE.scheme)
        assertThat(NazSoftScheme.codePanel).isSameInstanceAs(NazSoftScheme)
        assertThat(DarkPalette.CARBON.scheme.codePanel).isSameInstanceAs(DarkPalette.CARBON.scheme)
    }

    @Test
    fun `the high contrast themes have seven to one`() {
        listOf(DarkPalette.NITIDO_NOCHE.scheme, LightPalette.NITIDO.scheme).forEach { scheme ->
            val inks =
                with(scheme.markup) { listOf(Heading1, Strong, Italic, Raw, Link, Quote) } +
                    listOf(scheme.onBackground, scheme.onSurfaceVariant, scheme.primary, scheme.error)
            inks.forEach { assertThat(Contrast.ratio(it, scheme.background)).isAtLeast(HIGH) }
        }
    }

    private companion object {
        const val RGB = 0xFFFFFF
        const val HIGH = 7f
        const val MANY = 12
    }
}
