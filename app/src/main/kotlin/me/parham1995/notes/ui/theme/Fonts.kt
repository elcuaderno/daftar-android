package me.parham1995.notes.ui.theme

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import me.parham1995.notes.R
import me.parham1995.notes.markdown.TextDirection

/**
 * Vazirmatn, for the Persian in this vault.
 *
 * Android already renders Persian: Noto Naskh Arabic ships with the platform
 * and every glyph the vault uses is in it. This is not about coverage, it is
 * about how the script is drawn -- Naskh is a calligraphic face and Vazirmatn
 * is a contemporary one, and Persian prose set in it reads the way the person
 * who wrote it expects to see it.
 *
 * Applied to the runs of Arabic letters alone ([inVazirmatn]), never as a
 * block's font: it carries Latin glyphs and digits too, and those stay in the
 * face the text around them has, in a Persian paragraph as in an English one.
 *
 * Two static weights rather than the variable file: 240KB against 236KB, and a
 * static font has no API-level or Compose-version questions attached to it. A
 * request for semi-bold resolves to the nearer of the two.
 *
 * SIL Open Font License 1.1; the text is in `licenses/Vazirmatn-OFL.txt`.
 */
internal val Vazirmatn =
    FontFamily(
        Font(R.font.vazirmatn_regular, FontWeight.Normal),
        Font(R.font.vazirmatn_bold, FontWeight.Bold),
    )

/**
 * Literata, for a note's title and its headings; the body stays the phone's
 * own face. Two variable files, upright and italic, at the weights a heading asks for and at
 * the optical size its letters are drawn at: a large heading gets the finer
 * cut and a small one the sturdier.
 *
 * It has no Arabic letters, which [inVazirmatn] sets.
 *
 * SIL Open Font License 1.1; the text is in `licenses/Literata-OFL.txt`.
 */
@OptIn(ExperimentalTextApi::class)
private fun literata(opticalSize: Float) =
    FontFamily(
        // 600 for levels 5 and 6, 650 for the others, 700 for the nearest to anything bolder.
        listOf(600, 650, 700).flatMap { weight ->
            listOf(
                R.font.literata to FontStyle.Normal,
                R.font.literata_italic to FontStyle.Italic,
            ).map { (file, style) ->
                Font(
                    file,
                    FontWeight(weight),
                    style,
                    variationSettings =
                        FontVariation.Settings(
                            FontVariation.weight(weight),
                            FontVariation.Setting("opsz", opticalSize),
                        ),
                )
            }
        },
    )

/** The headings' faces by level, one for each optical size, so a pinch of the text size makes no new font. */
private val LiterataHeadings = ReaderType.HEADING_SIZES.distinct().associateWith { literata(it * BODY_SP) }

/** Literata as heading [level] (1 to 6) is set in it. */
internal fun literataHeading(level: Int): FontFamily =
    LiterataHeadings.getValue(
        ReaderType.HEADING_SIZES[(level - 1).coerceIn(0, ReaderType.HEADING_SIZES.lastIndex)],
    )

/** The body's size a heading's optical size is reckoned from: [NazTypography]'s `bodyLarge`. */
private const val BODY_SP = 15f

/** This text with its Arabic letters in Vazirmatn, and everything else in the font it is drawn with. */
internal fun AnnotatedString.inVazirmatn(): AnnotatedString {
    val runs = TextDirection.arabicRuns(text)
    if (runs.isEmpty()) return this
    return AnnotatedString.Builder(this).run {
        runs.forEach { addStyle(SpanStyle(fontFamily = Vazirmatn), it.first, it.last + 1) }
        toAnnotatedString()
    }
}
