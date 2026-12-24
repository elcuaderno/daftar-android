package me.parham1995.notes.ui.render

import androidx.collection.LruCache
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import dev.snipme.highlights.Highlights
import dev.snipme.highlights.model.ColorHighlight
import dev.snipme.highlights.model.SyntaxLanguage
import dev.snipme.highlights.model.SyntaxTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.parham1995.notes.markdown.CodeGrammars
import me.parham1995.notes.markdown.CodeToken
import me.parham1995.notes.markdown.TokenKind
import me.parham1995.notes.ui.theme.CodeColors
import me.parham1995.notes.ui.theme.NazCode
import me.parham1995.notes.ui.theme.codePanel

/**
 * Colours code with the same palette the vault is written in.
 *
 * Nearly a third of this vault's lines sit inside code fences, so unhighlighted
 * code is most of what a reader looks at. The theme maps onto naz's own
 * highlight groups -- String is chartreuse, Keyword is aqua, Comment is grey --
 * so a snippet reads the same on the phone as in the editor.
 */
object CodeHighlighter {
    private val cache = LruCache<String, AnnotatedString>(CACHE_ENTRIES)

    /**
     * Fence labels to the tokeniser's languages. Anything unmapped still gets
     * strings, numbers and comments from the default grammar, which is worth
     * more than nothing for the yaml, sql and hcl this vault is full of.
     */
    private val languages =
        mapOf(
            "python" to "PYTHON",
            "py" to "PYTHON",
            "go" to "GO",
            "golang" to "GO",
            "c" to "C",
            "cpp" to "CPP",
            "c++" to "CPP",
            "csharp" to "CSHARP",
            "cs" to "CSHARP",
            "java" to "JAVA",
            "kotlin" to "KOTLIN",
            "kt" to "KOTLIN",
            "rust" to "RUST",
            "rs" to "RUST",
            "typescript" to "TYPESCRIPT",
            "ts" to "TYPESCRIPT",
            "javascript" to "JAVASCRIPT",
            "js" to "JAVASCRIPT",
            "ruby" to "RUBY",
            "rb" to "RUBY",
            "php" to "PHP",
            "swift" to "SWIFT",
            "dart" to "DART",
            "perl" to "PERL",
        )

    /** True when the fence has a grammar rather than falling back to defaults. */
    fun isKnown(language: String?): Boolean = language?.lowercase() in languages || CodeGrammars.handles(language)

    /**
     * What is coloured in [code], for the reader and for the editor alike.
     * Ours first where we have a grammar: the syntax library has none for
     * yaml, sql, hcl, json, powershell, zig or promql, which between them are
     * about a quarter of the code in this vault.
     */
    internal fun tokens(
        code: String,
        language: String?,
    ): List<CodeToken> =
        CodeGrammars.tokenize(code, language)
            ?: runCatching { LibraryGrammars.tokenize(code, languages[language?.lowercase()] ?: "DEFAULT") }
                .getOrDefault(emptyList())

    internal suspend fun highlight(
        code: String,
        language: String?,
        /** naz's groups, unless the block's panel is another dark theme's ([codePanel]). */
        colors: CodeColors = NazCode,
    ): AnnotatedString {
        val key = (language ?: "") + "|" + code.hashCode() + "|" + code.length + "|" + colors.hashCode()
        cache.get(key)?.let { return it }

        // Long fences are not rare in a technical vault, and tokenising one on
        // the frame that scrolls to it is visible.
        return withContext(Dispatchers.Default) {
            AnnotatedString
                .Builder(code)
                .apply {
                    tokens(code, language).forEach { token ->
                        addStyle(SpanStyle(color = colors.of(token.kind)), token.start, token.end)
                    }
                }.toAnnotatedString()
                .also { cache.put(key, it) }
        }
    }

    private const val CACHE_ENTRIES = 64
}

/**
 * The `highlights` library, and the only place that names it.
 *
 * It ships Java 21 bytecode: D8 takes it for the phone, but the JVM tests run
 * on 17 and cannot load a class from it. In an object of its own nothing of
 * it is loaded until a fence needs it, and [CodeHighlighter.tokens] takes the
 * failure as code with no colours. The grammars this app carries itself never
 * reach it and so draw anywhere.
 */
private object LibraryGrammars {
    /** What the library's theme calls each role, as a number of its own: it answers with the colour, not the role. */
    private val roles = TokenKind.entries

    fun tokenize(
        code: String,
        language: String,
    ): List<CodeToken> =
        Highlights
            .Builder()
            .code(code)
            .theme(theme())
            .language(SyntaxLanguage.valueOf(language))
            .build()
            .getHighlights()
            .filterIsInstance<ColorHighlight>()
            .mapNotNull { found ->
                val start = found.location.start.coerceIn(0, code.length)
                val end = found.location.end.coerceIn(start, code.length)
                roles.getOrNull(found.rgb)?.takeIf { start < end }?.let { CodeToken(start, end, it) }
            }

    private fun theme(): SyntaxTheme =
        SyntaxTheme(
            key = "roles",
            code = roles.size,
            keyword = TokenKind.KEYWORD.ordinal,
            string = TokenKind.STRING.ordinal,
            literal = TokenKind.NUMBER.ordinal,
            comment = TokenKind.COMMENT.ordinal,
            metadata = TokenKind.KEY.ordinal,
            multilineComment = TokenKind.COMMENT.ordinal,
            punctuation = TokenKind.PUNCTUATION.ordinal,
            mark = TokenKind.MARK.ordinal,
        )
}
