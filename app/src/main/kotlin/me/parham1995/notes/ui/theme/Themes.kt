package me.parham1995.notes.ui.theme

import androidx.compose.material3.ColorScheme
import me.parham1995.notes.data.DarkPalette
import me.parham1995.notes.data.LightPalette
import me.parham1995.notes.obsidian.PaletteTable

/**
 * A theme of `palettes.json` in all its parts: Material's roles, and the
 * accents, the markdown's and the code's colours that go with them.
 */
internal class ThemeColors(
    theme: PaletteTable.Theme,
    dark: Boolean,
) {
    val scheme: ColorScheme = theme.scheme(dark)
    val accents: AccentColors = (if (dark) NazAccents else DaylightAccents).map(theme::of)
    val markup: MarkupColors = (if (dark) NazMarkup else DaylightMarkup).map(theme::of)
    val code: CodeColors = (if (dark) NazCode else DaylightCode).map(theme::of)
}

private val darkThemes: Map<String, ThemeColors> by lazy {
    PaletteTable.bundled.dark.mapValues { ThemeColors(it.value, dark = true) }
}
private val lightThemes: Map<String, ThemeColors> by lazy {
    PaletteTable.bundled.light.mapValues { ThemeColors(it.value, dark = false) }
}

internal val DarkPalette.scheme: ColorScheme
    get() =
        when (this) {
            DarkPalette.NAZ -> NazScheme
            DarkPalette.SOFT -> NazSoftScheme
            else -> darkThemes.getValue(key).scheme
        }

internal val LightPalette.scheme: ColorScheme
    get() = if (this == LightPalette.DAYLIGHT) DaylightScheme else lightThemes.getValue(key).scheme

/**
 * The theme this scheme is of, or null for naz, naz soft, Daylight and the
 * wallpaper's colours. Known by the surface and its text, not by the
 * background: a widget lets the wallpaper through that, and Carbón's and
 * Nítido noche's are both black.
 */
internal val ColorScheme.themeColors: ThemeColors?
    get() =
        (darkThemes.values + lightThemes.values).firstOrNull {
            it.scheme.surface == surface &&
                it.scheme.onSurface == onSurface
        }

/**
 * The scheme of a code block's panel, which is dark on paper too: the page's
 * own when it is dark, Nítido noche on Nítido, whose contrast it keeps, and
 * naz on the others.
 */
internal val ColorScheme.codePanel: ColorScheme
    get() {
        val theme = themeColors
        return when {
            background == SoftBlack -> NazSoftScheme
            theme == null -> NazScheme
            darkThemes.values.any { it === theme } -> theme.scheme
            theme === lightThemes[LightPalette.NITIDO.key] -> DarkPalette.NITIDO_NOCHE.scheme
            else -> NazScheme
        }
    }
