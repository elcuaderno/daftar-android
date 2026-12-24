package me.parham1995.notes.obsidian

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class PaletteTableTest {
    @Test
    fun theCopyIsTheSpecs() {
        val root =
            generateSequence(
                File("").absoluteFile,
            ) { it.parentFile }.first { File(it, "settings.gradle.kts").isFile }
        val copy = File(root, "core/obsidian/src/main/resources/palettes.json")
        val sources =
            listOfNotNull(
                File(root, "../daftar-linux/docs/specs/palettes.json").takeIf { it.isFile },
                System.getenv("PALETTES_JSON")?.takeIf { it.isNotBlank() }?.let(::File),
            )
        assumeTrue("no sibling daftar-linux checkout and no PALETTES_JSON", sources.isNotEmpty())
        sources.forEach { spec ->
            assertWithMessage("${copy.path} is ${spec.path}: run just palettes")
                .that(copy.readBytes().contentEquals(spec.readBytes()))
                .isTrue()
        }
    }

    @Test
    fun aThemeSaysWhatAColourBecomes() {
        val carbon = PaletteTable.bundled.dark.getValue("carbon")
        assertThat(carbon.name).isEqualTo("Carbón")
        assertThat(carbon.color(0x323232)).isEqualTo(0)
        assertThat(carbon.color(0x123456)).isNull()
    }
}
