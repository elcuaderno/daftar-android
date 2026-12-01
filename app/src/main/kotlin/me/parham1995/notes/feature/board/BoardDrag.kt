package me.parham1995.notes.feature.board

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import me.parham1995.notes.data.database.QueryTaskRow
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.markdown.TaskBoard
import me.parham1995.notes.markdown.TaskStatuses

/**
 * What a card moved to another column asks before it is written, the same
 * whether it was dropped there or chosen from its menu: a cancel asks for
 * the reason, an on-hold status for whom it waits for, anything else moves.
 */
internal sealed interface DropAsk {
    data object Move : DropAsk

    data class Reason(
        val status: Char,
    ) : DropAsk

    data class Waiting(
        val status: Char,
    ) : DropAsk
}

/** [DropAsk] for [drop], where the board can ask for a reason ([reasons]) and for whom a task waits ([waiting]). */
internal fun askBeforeDrop(
    drop: TaskBoard.Drop,
    statuses: TaskStatuses,
    reasons: Boolean,
    waiting: Boolean,
): DropAsk {
    val status = (drop as? TaskBoard.Drop.Status)?.status ?: return DropAsk.Move
    return when (statuses.of(status).type) {
        StatusType.CANCELLED if reasons -> DropAsk.Reason(status)
        StatusType.ON_HOLD if waiting -> DropAsk.Waiting(status)
        else -> DropAsk.Move
    }
}

/**
 * A card being dragged across the board (the redesign's wave 2 board
 * gestures on the phone): which card, the column it left, where the finger
 * is in the window, and the column under it that takes the drop.
 *
 * A card is dragged by its grip, so a hold still opens its menu as it always
 * has and a swipe on the card still scrolls the board. The columns report
 * where they are drawn ([columns]), and [hovered] is the one under the
 * finger that is not the card's own and takes a drop ([accepts]).
 */
@Stable
internal class BoardDrag {
    var row by mutableStateOf<QueryTaskRow?>(null)
        private set
    var from by mutableStateOf<String?>(null)
        private set
    var at by mutableStateOf(Offset.Zero)
        private set
    var hovered by mutableStateOf<String?>(null)
        private set

    /** Each column's bounds in the window, by its id; written as they are laid out. */
    val columns = mutableMapOf<String, Rect>()

    var accepts: (String) -> Boolean = { true }

    fun start(
        card: QueryTaskRow,
        column: String,
        finger: Offset,
    ) {
        row = card
        from = column
        at = finger
        hovered = null
    }

    fun move(by: Offset) {
        if (row == null) return
        at += by
        settle()
    }

    /** Asks again which column is under the finger: the board scrolled under it. */
    fun settle() {
        hovered = columns.entries.firstOrNull { (id, bounds) -> id != from && accepts(id) && bounds.contains(at) }?.key
    }

    /** The card and the column it was dropped on, or null when it was dropped where nothing takes it. */
    fun end(): Pair<QueryTaskRow, String>? {
        val dropped = row?.let { card -> hovered?.let { card to it } }
        cancel()
        return dropped
    }

    fun cancel() {
        row = null
        from = null
        hovered = null
    }
}
