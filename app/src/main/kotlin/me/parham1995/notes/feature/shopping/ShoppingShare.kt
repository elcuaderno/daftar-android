package me.parham1995.notes.feature.shopping

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.text.Html
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import me.parham1995.notes.data.LifeRepository
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.markdown.HtmlMarkdown
import me.parham1995.notes.markdown.SharedItems

/** The shopping list in the share sheet (`shopping-list.md`, section 3): when it is there, and what it reads. */
object ShoppingShare {
    /** Whether the vault [active] names has a shopping list that can be written. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun offered(
        active: Flow<Long>,
        life: LifeRepository,
        writes: VaultWriteRepository,
    ): Flow<Boolean> =
        active
            .distinctUntilChanged()
            .flatMapLatest { id ->
                combine(life.of(flowOf(id)), writes.canWrite(id)) { note, writable -> note != null && writable }
            }.distinctUntilChanged()

    /**
     * Puts the target in the share sheet when [offered], and takes it away
     * when not. Android keeps the state across restarts, so it is written
     * only when it differs.
     */
    fun offer(
        context: Context,
        offered: Boolean,
    ) {
        val target = ComponentName(context, ShoppingShareActivity::class.java)
        val state =
            if (offered) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
        val packages = context.packageManager
        if (packages.getComponentEnabledSetting(target) == state) return
        packages.setComponentEnabledSetting(target, state, PackageManager.DONT_KILL_APP)
    }

    /**
     * The items [intent] shares ([SharedItems]). Its HTML is read only when it
     * has no plain text, and its subject never: it is rarely something to buy.
     */
    fun items(intent: Intent?): List<String> {
        if (intent?.action != Intent.ACTION_SEND) return emptyList()
        // As CharSequence: an app that shares styled text puts a Spanned in the extra.
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        return SharedItems.of(text.ifBlank { intent.getStringExtra(Intent.EXTRA_HTML_TEXT)?.let(::plain).orEmpty() })
    }

    /** [html] as lines. What has no list and no heading in it is only its text. */
    private fun plain(html: String): String =
        HtmlMarkdown.convert(html) ?: Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()
}
