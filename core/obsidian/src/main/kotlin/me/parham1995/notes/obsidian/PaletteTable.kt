package me.parham1995.notes.obsidian

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The themes beside naz, naz soft and Daylight: what each makes of a colour of
 * naz or of Daylight (`palettes.json` beside `look.md` in daftar-linux's
 * `docs/specs/`, whose copy `just palettes` takes).
 */
@Serializable
data class PaletteTable(
    /** By the values of `appearance.dark_palette`. */
    val dark: Map<String, Theme>,
    /** By the values of `appearance.light_palette`. */
    val light: Map<String, Theme>,
) {
    /** [colors] is `#rrggbb` of the base palette to `#rrggbb` of the theme. */
    @Serializable
    data class Theme(
        val name: String,
        val colors: Map<String, String>,
    ) {
        private val values by lazy { colors.entries.associate { (from, to) -> from.rgb() to to.rgb() } }

        /** [rgb] (`0xRRGGBB`) as the theme has it, or null when it says nothing of it. */
        fun color(rgb: Int): Int? = values[rgb]
    }

    companion object {
        private const val HEX = 16

        private fun String.rgb(): Int = removePrefix("#").toInt(HEX)

        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): PaletteTable = json.decodeFromString(serializer(), text)

        /** The app's own copy, read through the class loader so the JVM tests read it too. */
        val bundled: PaletteTable by lazy {
            val stream =
                checkNotNull(PaletteTable::class.java.getResourceAsStream("/palettes.json")) {
                    "palettes.json is not in the resources"
                }
            parse(stream.use { it.readBytes().decodeToString() })
        }
    }
}
