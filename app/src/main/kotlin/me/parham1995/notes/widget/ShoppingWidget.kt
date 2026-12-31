package me.parham1995.notes.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import me.parham1995.notes.R
import me.parham1995.notes.data.LifeRepository
import me.parham1995.notes.data.Shopping
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WriteResult
import me.parham1995.notes.feature.shopping.row
import me.parham1995.notes.markdown.ParsedTask
import java.time.LocalDate
import kotlin.math.abs

/**
 * The shopping list on the home screen (`shopping-list.md` in daftar-linux's
 * `docs/specs/`, section 3): what is to buy, each row ticked with a tap
 * anywhere on it, and a `+` that opens the sheet a shared list is looked
 * over in.
 *
 * What was bought today stays where it is, struck through, until the day
 * ends, and a tap takes the tick back: a widget has no snackbar for an Undo.
 * That is read from the note's own ✅, so nothing is kept beside it.
 */
class ShoppingAppWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) = provideShopping(context.widgetEntryPoint())
}

/** Draws the shopping list of [entry], apart from the widget so that a test can run it in a session of Glance's. */
internal suspend fun GlanceAppWidget.provideShopping(entry: WidgetEntryPoint) {
    val colors = entry.widgetColors()
    val models = entry.shoppingModels()
    val first = models.firstOr(ShoppingModel(today = LocalDate.now()))
    provideContent {
        GlanceTheme(entry.liveColors(colors)) { ShoppingContent(models.live(first)) }
    }
}

/** The provider the manifest names; see [TasksWidget] for why it keeps this name. */
class ShoppingWidget : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ShoppingAppWidget()
}

/** What the shopping widget draws, of the vault being read, again whenever its list or the day change. */
private fun WidgetEntryPoint.shoppingModels(): Flow<ShoppingModel> =
    combine(
        lifeRepository().shopping(vaultRepository().activeVaultId),
        vaultWriteRepository().writable,
        LifeRepository.days(),
    ) { list, writable, today -> ShoppingModel(list, today, list != null && list.vaultId in writable) }

/** Everything the shopping widget draws from. */
internal data class ShoppingModel(
    /** Null for a vault whose settings name no shopping note. */
    val list: Shopping? = null,
    val today: LocalDate,
    val writable: Boolean = false,
) {
    /** What is to buy and what was bought today, in the note's order under its headings. */
    val groups: List<Pair<String, List<Item>>>
        get() {
            val toBuy = list?.toBuy.orEmpty().map { Item(it, bought = false) }
            return (
                toBuy +
                    list
                        ?.bought
                        .orEmpty()
                        .filter { it.isOf(today) }
                        .map { Item(it, bought = true) }
            ).sortedBy { it.task.line }
                .groupBy { it.task.section }
                .toList()
        }

    data class Item(
        val task: ParsedTask,
        val bought: Boolean,
    )
}

private fun ParsedTask.isOf(today: LocalDate) = done == today.toString()

/** One line of the widget's list. */
private sealed interface Line {
    data class Heading(
        val text: String,
    ) : Line

    data class Entry(
        val item: ShoppingModel.Item,
    ) : Line

    data class More(
        val count: Int,
    ) : Line
}

/** The lines of [groups]: the first [MOST_ITEMS] items, and how many more there are. */
private fun lines(groups: List<Pair<String, List<ShoppingModel.Item>>>): List<Line> {
    val lines = mutableListOf<Line>()
    var room = MOST_ITEMS
    groups.forEach { (section, items) ->
        if (room == 0) return@forEach
        if (groups.size > 1 && section.isNotBlank()) lines += Line.Heading(section)
        items.take(room).forEach { lines += Line.Entry(it) }
        room -= minOf(room, items.size)
    }
    val more = groups.sumOf { it.second.size } - MOST_ITEMS
    if (more > 0) lines += Line.More(more)
    return lines
}

@Composable
internal fun ShoppingContent(model: ShoppingModel) {
    val context = LocalContext.current
    val toBuy =
        model.list
            ?.toBuy
            .orEmpty()
            .size
    val page = WidgetIntents.openShopping(context)
    WidgetSurface {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Headline(
                directed(
                    when {
                        model.list == null -> context.getString(R.string.shopping_none)
                        toBuy == 0 -> context.getString(R.string.shopping_empty)
                        else -> context.resources.getQuantityString(R.plurals.shopping_to_buy, toBuy, toBuy)
                    },
                ),
                GlanceModifier.defaultWeight().opens(page),
            )
            if (model.writable) {
                Box(
                    modifier =
                        GlanceModifier
                            .size(TARGET_DP.dp)
                            .clickable(actionStartActivity(WidgetIntents.addToBuy(context)))
                            .semantics { contentDescription = context.getString(R.string.shopping_add) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = context.getString(R.string.widget_capture_glyph),
                        style = TextStyle(color = GlanceTheme.colors.onBackground, fontSize = ADD_SP.sp),
                    )
                }
            }
        }
        val lines = lines(model.groups)
        if (lines.isEmpty()) {
            // The rest of the card opens the page, which says how to name a list or what was bought before.
            Box(GlanceModifier.fillMaxSize().opens(page)) {}
        } else {
            LazyColumn(GlanceModifier.fillMaxSize()) { items(lines) { ShoppingLine(it, model) } }
        }
    }
}

@Composable
private fun ShoppingLine(
    line: Line,
    model: ShoppingModel,
) {
    val context = LocalContext.current
    when (line) {
        is Line.Heading ->
            DirectedLine(
                directed(line.text),
                GlanceModifier.fillMaxWidth().padding(top = HEADLINE_GAP_DP.dp),
                TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = ROW_SP.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        is Line.Entry -> ShoppingRow(line.item, model)
        is Line.More ->
            Box(
                GlanceModifier.fillMaxWidth().height(TARGET_DP.dp).opens(WidgetIntents.openShopping(context)),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = context.resources.getQuantityString(R.plurals.widget_shopping_more, line.count, line.count),
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = ITEM_SP.sp),
                )
            }
    }
}

@Composable
private fun ShoppingRow(
    item: ShoppingModel.Item,
    model: ShoppingModel,
) {
    val context = LocalContext.current
    val list = model.list ?: return
    val text = item.task.text
    val color = if (item.bought) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onBackground
    val box = if (item.bought) R.string.widget_tracker_done_glyph else R.string.widget_task_box_glyph
    val said = if (item.bought) R.string.widget_shopping_untick else R.string.widget_shopping_tick
    MarkedRow(
        marker = if (model.writable) context.getString(box) else DUE_MARKER,
        markerColor = color,
        line = directed(text),
        modifier =
            if (model.writable) {
                GlanceModifier
                    .clickable(actionRunCallback<ToggleBought>(ToggleBought.parametersOf(list, item)))
                    .semantics { contentDescription = context.getString(said, text) }
            } else {
                // No box to say it with, and a screen reader says no strike-through.
                GlanceModifier.opens(WidgetIntents.openShopping(context)).then(
                    if (item.bought) {
                        GlanceModifier.semantics {
                            contentDescription = context.getString(R.string.widget_shopping_bought, text)
                        }
                    } else {
                        GlanceModifier
                    },
                )
            },
        textColor = color,
        size = ITEM_SP,
        maxLines = ITEM_MAX_LINES,
        leastHeight = TARGET_DP.dp,
        struck = item.bought,
    )
}

/**
 * A tap on a row: bought, or back on the list. It carries its vault, so one
 * drawn before the vault was changed still writes where it was drawn from.
 */
class ToggleBought : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val entry = context.widgetEntryPoint()
        if (!toggle(parameters, entry.lifeRepository(), entry.vaultWriteRepository(), LocalDate.now())) {
            context.sayFailed(R.string.widget_shopping_failed)
        }
        Widgets.refreshAll(context)
    }

    internal companion object {
        private val VAULT = ActionParameters.Key<Long>("shopping_vault")
        private val PATH = ActionParameters.Key<String>("shopping_path")
        private val LINE = ActionParameters.Key<Int>("shopping_line")
        private val TEXT = ActionParameters.Key<String>("shopping_text")
        private val BOUGHT = ActionParameters.Key<Boolean>("shopping_bought")

        fun parametersOf(
            list: Shopping,
            item: ShoppingModel.Item,
        ): ActionParameters =
            actionParametersOf(
                VAULT to list.vaultId,
                PATH to list.path,
                LINE to item.task.line,
                TEXT to item.task.text,
                BOUGHT to item.bought,
            )

        /** Writes what [parameters] ask for; false when the item is not there any more or the write is refused. */
        suspend fun toggle(
            parameters: ActionParameters,
            life: LifeRepository,
            writes: VaultWriteRepository,
            today: LocalDate,
        ): Boolean {
            val list = parameters[VAULT]?.let { life.shopping(it) } ?: return false
            val line = parameters[LINE] ?: return false
            if (list.path != parameters[PATH]) return false

            // Of the day alone, as drawn: the same thing was bought on other days too.
            val boughtToday = list.bought.filter { it.isOf(today) }
            val bought = parameters[BOUGHT] == true
            val (from, to) = if (bought) boughtToday to list.toBuy else list.toBuy to boughtToday
            // The item where it was drawn, else the nearest that reads the same: the note may have grown above it.
            val item = from.filter { it.text == parameters[TEXT] }.minByOrNull { abs(it.line - line) }
            // A second tap before the widget was drawn again has nothing left to do.
            if (item == null) return to.any { it.line == line && it.text == parameters[TEXT] }
            val row = item.row(list)
            val result = if (bought) writes.setTaskStatus(row, TO_DO, closed = item.done) else writes.completeTask(row)
            return result !is WriteResult.Refused
        }

        private const val TO_DO = ' '
    }
}

/** The most items the widget carries: each is a view and an intent of one update. */
internal const val MOST_ITEMS = 50

/** The least a finger is given, a row and the `+` alike. */
private const val TARGET_DP = 48
private const val ITEM_SP = 16
private const val ITEM_MAX_LINES = 2
private const val ADD_SP = 22
