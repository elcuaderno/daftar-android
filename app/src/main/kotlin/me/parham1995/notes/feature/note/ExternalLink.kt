package me.parham1995.notes.feature.note

import android.content.Intent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.core.net.toUri
import me.parham1995.notes.R
import me.parham1995.notes.data.ignoringFailure

/**
 * A tapped link that leaves the vault, from a note or a bookmark.
 *
 * The words of a link are its author's, and in a shared vault that is someone
 * else: `[Meeting notes](someapp://action)` could run any app's handler on one
 * tap. The addresses a note is expected to hold open at once, and only in an
 * app that says it takes links from the web. Any other is shown whole first
 * ([LeaveDialog]); a person who then says yes has answered for it, so an app
 * that never declared itself `BROWSABLE` opens too.
 */
internal object ExternalLink {
    private val KNOWN = setOf("http", "https", "mailto", "tel", "geo", "obsidian", "daftar")

    /** Whether [url] opens on the tap; a protocol-relative `//host` has no scheme and is the web's. */
    fun opensAtOnce(url: String): Boolean = url.startsWith("//") || url.substringBefore(':').lowercase() in KNOWN

    fun intent(url: String): Intent =
        Intent(Intent.ACTION_VIEW, url.toUri()).apply {
            if (opensAtOnce(url)) addCategory(Intent.CATEGORY_BROWSABLE)
        }
}

/** Opens a link out of the vault as [ExternalLink] says, with the question it may need. */
@Composable
internal fun rememberLinkOpener(): (String) -> Unit {
    val context = LocalContext.current
    var leaving by rememberSaveable { mutableStateOf<String?>(null) }
    leaving?.let { url ->
        LeaveDialog(
            url = url,
            onOpen = {
                leaving = null
                ignoringFailure { context.startActivity(ExternalLink.intent(url)) }
            },
            onDismiss = { leaving = null },
        )
    }
    return remember(context) {
        { url ->
            if (ExternalLink.opensAtOnce(url)) {
                ignoringFailure { context.startActivity(ExternalLink.intent(url)) }
            } else {
                leaving = url
            }
        }
    }
}

/** Asks before [url] is handed to another app, and shows where it really goes. */
@Composable
internal fun LeaveDialog(
    url: String,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.link_other_app_title)) },
        // An address is left to right in any language.
        text = {
            SelectionContainer {
                Text(
                    url,
                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                )
            }
        },
        confirmButton = { TextButton(onClick = onOpen) { Text(stringResource(R.string.action_open_externally)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
