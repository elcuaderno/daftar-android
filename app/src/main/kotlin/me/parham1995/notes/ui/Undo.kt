package me.parham1995.notes.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WriteResult
import me.parham1995.notes.markdown.EditUndo
import me.parham1995.notes.markdown.NoticeTime

/**
 * What a screen's snackbar says after a write (`redesign.md` in daftar-linux's
 * `docs/specs/`, section 13.4): the words, whether it offers Undo, and
 * whether it says something was not done. [action] is another way on that it
 * offers in place of Undo.
 */
data class Said(
    val text: UiText,
    val undo: Boolean = false,
    val failure: Boolean = false,
    val action: UiText? = null,
)

/**
 * Runs [write] and gives back what to say of it: the receipt's words with
 * Undo when the write made a receipt ([EditUndo]), else [describe]'s. A
 * write that was queued keeps the queue's words, since they say why it has
 * not gone up, and still offers Undo.
 */
suspend fun VaultWriteRepository.undoable(
    describe: (WriteResult) -> UiText,
    write: suspend () -> WriteResult,
): Said {
    val before = undos.newest.value
    val result = write()
    val receipt =
        undos.newest.value
            ?.takeIf { it !== before }
            ?.receipt
    return when {
        receipt != null && result == WriteResult.Pushed -> Said(UiText.Raw(receipt.said), undo = true)
        receipt != null && result is WriteResult.Queued -> Said(describe(result), undo = true)
        else -> Said(describe(result), failure = result is WriteResult.Refused)
    }
}

/** Takes back the newest edit of [vaultId] and says what came of it; null when there was nothing to take back. */
suspend fun VaultWriteRepository.undoSaid(vaultId: Long): Said? =
    undo(vaultId)?.let { Said(UiText.Raw(it.said), failure = it.failed) }

/**
 * Shows [said] once in [snackbar], with Undo when it offers one, for as long
 * as its words take to read ([NoticeTime]), longer when TalkBack or Switch
 * Access asks for it; a new snackbar replaces the one shown. [onUndo] runs
 * when Undo is tapped and [onAction] when [Said.action] is, then [onShown]
 * when it goes.
 */
@Composable
fun SaidEffect(
    said: Said?,
    snackbar: SnackbarHostState,
    onUndo: () -> Unit,
    onShown: () -> Unit,
    onAction: () -> Unit = {},
) {
    val text = said?.text?.text()
    val undoLabel = stringResource(R.string.action_undo)
    val label = said?.action?.text() ?: undoLabel.takeIf { said?.undo == true }
    val accessibility = LocalAccessibilityManager.current
    val undo by rememberUpdatedState(onUndo)
    val shown by rememberUpdatedState(onShown)
    val act by rememberUpdatedState(onAction)
    LaunchedEffect(said) {
        if (said == null || text == null) return@LaunchedEffect
        snackbar.currentSnackbarData?.dismiss()
        val millis = (NoticeTime.seconds(text, failure = said.failure, undo = label != null) * MILLIS).toLong()
        val timeout =
            accessibility?.calculateRecommendedTimeoutMillis(
                millis,
                containsIcons = false,
                containsText = true,
                containsControls = label != null,
            ) ?: millis
        coroutineScope {
            val closing =
                launch {
                    delay(timeout)
                    snackbar.currentSnackbarData?.dismiss()
                }
            val answer =
                snackbar.showSnackbar(
                    message = text,
                    actionLabel = label,
                    duration = SnackbarDuration.Indefinite,
                )
            closing.cancel()
            // Before the dismissal: clearing the message recomposes, and that cancels this effect.
            if (answer == SnackbarResult.ActionPerformed) {
                if (said.action != null) {
                    act()
                } else {
                    undo()
                }
            }
            shown()
        }
    }
}

private const val MILLIS = 1000
