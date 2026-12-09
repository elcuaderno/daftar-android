package me.parham1995.notes.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import me.parham1995.notes.data.database.NoteDao
import me.parham1995.notes.data.database.SyncStateDao
import me.parham1995.notes.markdown.AreaMap
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.Inbox
import me.parham1995.notes.markdown.JobApplication
import me.parham1995.notes.markdown.JobSearch
import me.parham1995.notes.markdown.ReviewNote
import me.parham1995.notes.markdown.WeeklyReview
import me.parham1995.notes.obsidian.PlanSettings
import me.parham1995.notes.obsidian.SettingsFromVault
import me.parham1995.notes.sync.VaultFilter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One vault's places and areas as the screens read them (`redesign.md` in
 * daftar-linux's `docs/specs/`, sections 2, 3 and 6): its `.daftar.toml`'s
 * tables, which area each note is in, the focus, the job search and the
 * inbox note.
 */
data class VaultPlaces(
    val vaultId: Long = 0,
    val layout: VaultLayout = VaultLayout(),
    val areas: AreaMap = AreaMap(emptyList()),
    val focus: Focus? = null,
    val jobs: JobSearch = JobSearch(emptyList()),
    /** The inbox note's vault path, and its text; null when the vault has none. */
    val inboxPath: String = Inbox.NOTE,
    val inbox: String? = null,
    val review: ReviewNote? = null,
    /** `[plan]`, for Plan Day (`day-planning.md` §3.2). */
    val plan: PlanSettings = PlanSettings(),
) {
    /** The focused area's name, or null with no focus. */
    val focusName: String? get() = focus?.let(areas::nameOf)
}

@Singleton
class PlacesRepository
    @Inject
    constructor(
        private val settings: SettingsStore,
        private val config: ObsidianConfigStore,
        private val notes: NoteDao,
        private val files: VaultFileStore,
        private val syncState: SyncStateDao,
    ) {
        /** The places of whichever vault [vault] names, kept current: a sync, a write, a change of focus. */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun places(vault: Flow<Long>): Flow<VaultPlaces> =
            vault
                .distinctUntilChanged()
                .flatMapLatest { id ->
                    val inputs =
                        combine(
                            config.layout(flowOf(id), settings.settings),
                            notes.jobs(id),
                            notes.reviews(id),
                            settings.focus(id),
                            settings.settings.map { it.write.scratchpadPath }.distinctUntilChanged(),
                        ) { layout, jobs, reviews, focus, scratchpad ->
                            Inputs(
                                id,
                                layout,
                                jobs,
                                reviews,
                                focus,
                                scratchpad,
                            )
                        }
                    combine(inputs, syncState.observe().map { it?.lastSyncAt }.distinctUntilChanged()) { it, _ -> it }
                }.mapLatest { build(it) }
                .flowOn(Dispatchers.Default)

        /** Sets the focus of [vaultId], or clears it with null (section 6.5). */
        suspend fun setFocus(
            vaultId: Long,
            focus: Focus?,
        ) = settings.setFocus(vaultId, Focus.said(focus))

        private data class Inputs(
            val vaultId: Long,
            val layout: VaultLayout,
            val jobs: List<me.parham1995.notes.data.database.JobNoteRow>,
            val reviews: List<String>,
            val focus: String?,
            val scratchpad: String,
        )

        private suspend fun build(inputs: Inputs): VaultPlaces {
            val applications =
                inputs.jobs.mapNotNull { row ->
                    row.jobStage?.let { JobApplication(row.path, it, row.jobNext, row.jobNextStep) }
                }
            val daftar = SettingsFromVault.resolved(files.readText(inputs.vaultId, VaultFilter.DAFTAR))
            val jobs =
                JobSearch(
                    applications,
                    waiting = daftar.texts("jobs.waiting") ?: JobSearch.DEFAULT_WAITING,
                    closed = daftar.texts("jobs.closed") ?: JobSearch.DEFAULT_CLOSED,
                )
            val inboxPath = Inbox.path(inputs.scratchpad)
            val areas = AreaMap(inputs.layout.areas, applications.map { it.path })
            return VaultPlaces(
                vaultId = inputs.vaultId,
                layout = inputs.layout,
                areas = areas,
                focus = Focus.read(inputs.focus, areas.areas),
                jobs = jobs,
                inboxPath = inboxPath,
                inbox = files.readText(inputs.vaultId, inboxPath),
                review = WeeklyReview.newest(inputs.reviews),
                plan = PlanSettings.of(daftar),
            )
        }
    }
