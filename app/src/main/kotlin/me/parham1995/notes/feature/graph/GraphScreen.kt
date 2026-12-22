package me.parham1995.notes.feature.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.parham1995.notes.R
import me.parham1995.notes.ui.ItemRow
import me.parham1995.notes.ui.Loading
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.theme.AccentColors
import me.parham1995.notes.ui.theme.Accents
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * What this note is connected to.
 *
 * One hop by default, drawn as a ring: it answers the question people usually
 * have, which is "what did I connect this to", and it is deterministic -- the
 * same note draws the same picture every time, so the shape becomes
 * recognisable. Direction is in the colour and in the line's arrowhead,
 * because in a vault where every link was typed by hand it is the interesting
 * part: something linking *to* this note is someone else's reference to it,
 * and a mutual link is one somebody meant twice.
 *
 * Two to four hops, or the whole vault, are a force layout instead
 * ([NetworkView]) -- asked for, not the default, because 2,407 notes and 9,593
 * links drawn at once look like the vault more than they answer anything
 * about it.
 *
 * Any of them can be read as a list instead, by a screen reader, a keyboard or
 * a person who wants the names ([GraphList]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GraphScreen(
    noteId: Long,
    onBack: () -> Unit,
    onOpenNote: (Long) -> Unit,
    viewModel: GraphViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(noteId) { viewModel.load(noteId) }
    var asList by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        state.centre.ifEmpty { stringResource(R.string.note_connections) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        LucideGlyph(
                            "arrow-left",
                            size = 22.dp,
                            contentDescription = stringResource(R.string.action_back),
                            autoMirror = true,
                        )
                    }
                },
                actions = {
                    if (state.network != null || state.nodes.isNotEmpty()) {
                        IconButton(onClick = { asList = !asList }) {
                            LucideGlyph(
                                if (asList) "waypoints" else "list",
                                size = 22.dp,
                                contentDescription =
                                    stringResource(
                                        if (asList) R.string.graph_show_picture else R.string.graph_show_list,
                                    ),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ReachChips(state.reach, viewModel::reach)
            Box(Modifier.fillMaxSize()) {
                Graph(state, asList, onOpenNote)
            }
        }
    }
}

/** One hop, two, three, four, or the whole vault. */
@Composable
private fun ReachChips(
    reach: GraphReach,
    onReach: (GraphReach) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GraphReach.CHOICES.forEach { choice ->
            FilterChip(
                selected = choice == reach,
                onClick = { onReach(choice) },
                label = {
                    Text(
                        when (choice) {
                            is GraphReach.Hops -> pluralStringResource(R.plurals.graph_hops, choice.depth, choice.depth)
                            GraphReach.Vault -> stringResource(R.string.graph_vault)
                        },
                    )
                },
            )
        }
    }
}

@Composable
internal fun BoxScope.Graph(
    state: GraphUiState,
    asList: Boolean,
    onOpenNote: (Long) -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val network = state.network
    when {
        state.loading -> Loading(Modifier.align(Alignment.Center))

        network != null && network.nodes.size > 1 ->
            if (asList) {
                GraphList(network.entries(), onOpenNote)
            } else {
                NetworkView(network, onOpenNote, Modifier.fillMaxSize())
            }

        state.nodes.isEmpty() ->
            Text(
                stringResource(R.string.graph_no_links),
                Modifier.align(Alignment.Center).padding(32.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
                textAlign = TextAlign.Center,
            )

        asList -> GraphList(state.nodes.entries(), onOpenNote, state.hidden)

        else -> {
            Ring(state.nodes, onOpenNote)
            if (state.hidden > 0) HiddenNotes(state.hidden, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** One note of a graph read as a list: its name, and what says how it is linked. */
private class GraphEntry(
    val id: Long,
    val label: String,
    val detail: String?,
    val description: String,
)

@Composable
private fun List<GraphNode>.entries(): List<GraphEntry> =
    map { GraphEntry(it.id, it.label, detail = null, description = it.spoken()) }

/** The best-linked notes first, as they are the biggest dots of the picture. */
@Composable
private fun Network.entries(): List<GraphEntry> {
    val resources = LocalResources.current
    return remember(this, resources) {
        nodes.sortedByDescending { it.degree }.map { node ->
            val links = resources.getQuantityString(R.plurals.graph_links, node.degree, node.degree)
            GraphEntry(node.id, node.label, links, "${node.label}, $links")
        }
    }
}

/** How many linked notes the ring has no room for. */
@Composable
private fun HiddenNotes(
    count: Int,
    modifier: Modifier = Modifier,
) {
    Text(
        pluralStringResource(R.plurals.graph_hidden, count, count),
        modifier.padding(16.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The graph's notes by name, each a row that opens it, and after them how many are [hidden]. */
@Composable
private fun GraphList(
    entries: List<GraphEntry>,
    onOpenNote: (Long) -> Unit,
    hidden: Int = 0,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(entries, key = { it.id }) { entry ->
            ItemRow(
                title = entry.label,
                icon = null,
                defaultIcon = "file-text",
                subtitle = entry.detail,
                onClick = { onOpenNote(entry.id) },
                modifier = Modifier.semantics { contentDescription = entry.description },
                spoken = true,
            )
        }
        if (hidden > 0) item { HiddenNotes(hidden) }
    }
}

/** A linked note and which way the link goes, in words. */
@Composable
private fun GraphNode.spoken(): String =
    stringResource(
        when (direction) {
            Edge.IN -> R.string.graph_link_in
            Edge.OUT -> R.string.graph_link_out
            Edge.MUTUAL -> R.string.graph_link_mutual
        },
        label,
    )

/** One hop: the note in the middle, what it links to and what links to it around it. */
@Composable
private fun Ring(
    ring: List<GraphNode>,
    onOpenNote: (Long) -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val accents = Accents
    Canvas(Modifier.fillMaxSize()) {
        val centre = Offset(size.width / 2f, size.height / 2f)
        val radius = ringRadius(size.width, size.height)

        ring.forEachIndexed { index, node ->
            val at = positionOf(index, ring.size, centre, radius)
            val colour = node.direction.colour(accents)

            drawLine(
                color = colour.copy(alpha = EDGE_ALPHA),
                start = centre,
                end = at,
                strokeWidth = if (node.direction == Edge.MUTUAL) MUTUAL_STROKE else EDGE_STROKE,
            )
            val outward = (at - centre) / radius
            if (node.direction != Edge.IN) arrowhead(at - outward * NODE_RADIUS, outward, colour)
            if (node.direction != Edge.OUT) arrowhead(centre + outward * CENTRE_RADIUS, -outward, colour)
            drawCircle(color = colour, radius = NODE_RADIUS, center = at)
            label(measurer, node.label, at, radius, onSurface)
        }

        // Drawn last so the edges run underneath it.
        drawCircle(color = accents.orange, radius = CENTRE_RADIUS, center = centre)
    }
    RingButtons(ring, onOpenNote)
}

/**
 * A button over each dot of the ring, placed by the same sum the picture is,
 * so a tap cannot land on a note the picture does not show -- and a screen
 * reader and a keyboard find what a finger does.
 */
@Composable
private fun RingButtons(
    ring: List<GraphNode>,
    onOpenNote: (Long) -> Unit,
) {
    Layout(
        content = {
            ring.forEach { node ->
                val spoken = node.spoken()
                Box(
                    Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { onOpenNote(node.id) }
                        .semantics { contentDescription = spoken },
                )
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { dots, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val radius = ringRadius(width.toFloat(), height.toFloat())
        // No wider than the room between two dots, so no button covers another.
        val room = if (dots.size > 1) 2 * radius * sin(TAU / 2 / dots.size) else Float.MAX_VALUE
        val side = min(TOUCH.toPx(), room).toInt()
        val placed = dots.map { it.measure(Constraints.fixed(side, side)) }
        layout(width, height) {
            placed.forEachIndexed { index, dot ->
                val at = positionOf(index, placed.size, Offset(width / 2f, height / 2f), radius)
                // Not `placeRelative`: the picture under it is the same in every direction.
                dot.place((at.x - side / 2f).roundToInt(), (at.y - side / 2f).roundToInt())
            }
        }
    }
}

private fun ringRadius(
    width: Float,
    height: Float,
): Float = (min(width, height) / 2f - EDGE_INSET).coerceAtLeast(1f)

/** Evenly around the circle, starting at the top. */
private fun positionOf(
    index: Int,
    count: Int,
    centre: Offset,
    radius: Float,
): Offset {
    val angle = (index.toFloat() / count) * TAU - QUARTER_TURN
    return Offset(centre.x + radius * cos(angle), centre.y + radius * sin(angle))
}

private fun DrawScope.label(
    measurer: TextMeasurer,
    text: String,
    at: Offset,
    radius: Float,
    colour: Color,
) {
    val measured =
        measurer.measure(
            text = text,
            style = TextStyle(fontSize = LABEL_SIZE, color = colour),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            constraints =
                Constraints(maxWidth = (radius * LABEL_WIDTH_FRACTION).toInt()),
        )
    // Pushed outward from the node so the label does not sit on the dot, and
    // clamped so a node near the edge keeps its text on screen.
    val x = (at.x - measured.size.width / 2f).coerceIn(0f, size.width - measured.size.width)
    val y = (at.y + NODE_RADIUS + LABEL_GAP).coerceAtMost(size.height - measured.size.height)
    drawText(measured, topLeft = Offset(x, y))
}

/** A filled head with its [tip] where the line meets a dot, pointing along [direction]. */
private fun DrawScope.arrowhead(
    tip: Offset,
    direction: Offset,
    colour: Color,
) {
    val base = tip - direction * ARROW_LENGTH
    val side = Offset(-direction.y, direction.x) * ARROW_HALF_WIDTH
    val head =
        Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(base.x + side.x, base.y + side.y)
            lineTo(base.x - side.x, base.y - side.y)
            close()
        }
    drawPath(head, colour)
}

private fun Edge.colour(accents: AccentColors): Color =
    when (this) {
        Edge.OUT -> accents.blue
        Edge.IN -> accents.springGreen
        Edge.MUTUAL -> accents.purple
    }

private const val TAU = 6.2831855f
private const val QUARTER_TURN = 1.5707964f
private const val EDGE_INSET = 110f
private const val NODE_RADIUS = 14f
private const val CENTRE_RADIUS = 22f
private const val ARROW_LENGTH = 20f
private const val ARROW_HALF_WIDTH = 9f
private const val EDGE_STROKE = 2f
private const val MUTUAL_STROKE = 4f
private const val EDGE_ALPHA = 0.5f
private const val LABEL_GAP = 8f
private const val LABEL_WIDTH_FRACTION = 0.9f
private val LABEL_SIZE = 11.sp
private val TOUCH = 48.dp
