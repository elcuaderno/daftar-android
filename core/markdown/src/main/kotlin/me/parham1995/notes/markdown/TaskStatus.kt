package me.parham1995.notes.markdown

import java.util.Locale

/**
 * What a status means to the Tasks plugin, whatever its character: `[r]` in
 * a vault that calls it "In Review" is under way exactly as `[/]` is.
 */
enum class StatusType {
    TODO,
    IN_PROGRESS,

    /** Open and waiting on someone else: not under way, and not to be started either. */
    ON_HOLD,
    DONE,
    CANCELLED,

    /** A list item drawn as a task that is not something to do. */
    NON_TASK,
    ;

    /** Done, cancelled, or not a thing to do at all; the rest is still open. */
    val isClosed: Boolean get() = this == DONE || this == CANCELLED || this == NON_TASK

    /**
     * The coarse state the reader and the index draw and count by. A non-task
     * is closed, so it counts as cancelled there -- it never sits in a list of
     * things to do.
     */
    val state: TaskState
        get() =
            when (this) {
                TODO -> TaskState.UNCHECKED
                IN_PROGRESS, ON_HOLD -> TaskState.IN_PROGRESS
                DONE -> TaskState.CHECKED
                CANCELLED, NON_TASK -> TaskState.CANCELLED
            }

    /** The category a status of this type has when it names none, or one that does not fit; null for a non-task. */
    val defaultCategory: TaskCategory?
        get() =
            when (this) {
                TODO -> TaskCategory.UNSTARTED
                IN_PROGRESS, ON_HOLD -> TaskCategory.STARTED
                DONE -> TaskCategory.COMPLETED
                CANCELLED -> TaskCategory.CANCELED
                NON_TASK -> null
            }

    /** [written] when it fits this type, else [defaultCategory]: an open type takes backlog, unstarted or started. */
    fun categoryFor(written: TaskCategory?): TaskCategory? =
        when {
            written == null -> defaultCategory
            this == DONE -> TaskCategory.COMPLETED
            this == CANCELLED -> TaskCategory.CANCELED
            this == NON_TASK -> null
            written in OPEN_CATEGORIES -> written
            else -> defaultCategory
        }

    companion object {
        private val OPEN_CATEGORIES = setOf(TaskCategory.BACKLOG, TaskCategory.UNSTARTED, TaskCategory.STARTED)

        /** `TODO`, `in_progress`, `in progress`; null for anything else. */
        fun parse(name: String): StatusType? {
            val wanted = name.trim().uppercase(Locale.ROOT).replace(' ', '_')
            return entries.firstOrNull { it.name == wanted }
        }
    }
}

/**
 * How far along a status is, whatever its type says of open and closed: the
 * five of Linear and Plane. Views and counts that need "how far along" read
 * this, never the symbol (`work-items.md` in daftar-linux's `docs/specs/`,
 * section 2.2).
 */
enum class TaskCategory {
    BACKLOG,
    UNSTARTED,
    STARTED,
    COMPLETED,
    CANCELED,
    ;

    /** As a query and the settings write it: `started`. */
    val id: String get() = name.lowercase(Locale.ROOT)

    companion object {
        /** `backlog`, `Started`; null for anything else. */
        fun parse(name: String): TaskCategory? = entries.firstOrNull { it.id == name.trim().lowercase(Locale.ROOT) }
    }
}

/**
 * The character the app writes for a state when it has no other to go on:
 * a row built from a state alone, as the older callers make them.
 */
val TaskState.symbol: Char
    get() =
        when (this) {
            TaskState.CHECKED -> 'x'
            TaskState.CANCELLED -> '-'
            TaskState.IN_PROGRESS -> '/'
            TaskState.UNCHECKED, TaskState.NONE -> ' '
        }

/** One status as the Tasks plugin's settings describe it. */
data class TaskStatus(
    val symbol: Char,
    val name: String,
    /** What a click on the checkbox moves it to, in the plugin. */
    val next: Char,
    val type: StatusType,
    /** The category the settings give it, as written; [category] is what it means. */
    val writtenCategory: TaskCategory? = null,
) {
    val isOpen: Boolean get() = !type.isClosed

    /** How far along it is: [writtenCategory] when it fits [type], else the type's own. */
    val category: TaskCategory? get() = type.categoryFor(writtenCategory)

    /** One of the four every vault has, which the app draws without naming. */
    val isDefault: Boolean get() = TaskStatuses.DEFAULT_STATUSES.any { it.symbol == symbol && it.type == type }
}

/**
 * A vault's task statuses: the Tasks plugin's core ones, then its custom ones,
 * read from `.obsidian/plugins/obsidian-tasks-plugin/data.json`.
 *
 * The same rules as Daftar for Linux and the Mac, which read the same vault: a
 * task cannot be open on the phone and closed at the desk.
 */
class TaskStatuses private constructor(
    /** Every status, in the settings' order, each symbol once. */
    val all: List<TaskStatus>,
) {
    private val bySymbol = all.associateBy { it.symbol }

    /**
     * What [symbol] means here. `X` is done unless the settings say otherwise,
     * and a symbol they do not list is still a thing to do, named by itself
     * in brackets -- both the plugin's own rules.
     */
    fun of(symbol: Char): TaskStatus =
        bySymbol[symbol]
            ?: if (symbol == 'X') UPPER_X else TaskStatus(symbol, "[$symbol]", 'x', StatusType.TODO)

    fun isOpen(symbol: Char): Boolean = of(symbol).isOpen

    /** The first on-hold status, which a drop on the board's Waiting column sets; null when the vault has none. */
    val onHold: TaskStatus? get() = all.firstOrNull { it.type == StatusType.ON_HOLD }

    override fun equals(other: Any?): Boolean = other is TaskStatuses && other.all == all

    override fun hashCode(): Int = all.hashCode()

    override fun toString(): String = "TaskStatuses($all)"

    companion object {
        /** The four every vault has, whatever its settings say or fail to. */
        internal val DEFAULT_STATUSES =
            listOf(
                TaskStatus(' ', "Todo", 'x', StatusType.TODO),
                TaskStatus('x', "Done", ' ', StatusType.DONE),
                TaskStatus('/', "In Progress", 'x', StatusType.IN_PROGRESS),
                TaskStatus('-', "Cancelled", ' ', StatusType.CANCELLED),
            )

        /** `X` is done too, unless the settings say what it is; not listed, so no picker offers it twice. */
        private val UPPER_X = TaskStatus('X', "Done", ' ', StatusType.DONE)

        /** For a vault with no settings, or settings that could not be read. */
        val DEFAULT: TaskStatuses = of(emptyList(), emptyList())

        /**
         * The settings' [core] statuses, then any of the four defaults
         * neither list has, then the [custom] ones. The first of a symbol
         * listed twice wins.
         */
        fun of(
            core: List<TaskStatus>,
            custom: List<TaskStatus>,
        ): TaskStatuses {
            val listed = (core + custom).map { it.symbol }.toSet()
            val out = LinkedHashMap<Char, TaskStatus>()
            (core + DEFAULT_STATUSES.filter { it.symbol !in listed } + custom).forEach {
                out.putIfAbsent(
                    it.symbol,
                    it,
                )
            }
            return TaskStatuses(out.values.toList())
        }
    }
}
