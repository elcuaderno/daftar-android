package me.parham1995.notes.feature.shopping

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import me.parham1995.notes.MainActivity
import me.parham1995.notes.R
import me.parham1995.notes.data.ignoringFailure
import me.parham1995.notes.navigation.EXTRA_OPEN
import me.parham1995.notes.navigation.PLACE_PREFIX
import me.parham1995.notes.obsidian.Place

/** The shopping list among the launcher's shortcuts (`shopping-list.md`, section 3). */
object ShoppingShortcut {
    const val ID = "shopping"

    /** Puts the shortcut there when [offered], and takes it away when not. A launcher may refuse either. */
    fun offer(
        context: Context,
        offered: Boolean,
    ) = ignoringFailure {
        if (offered) {
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut(context))
        } else {
            ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(ID))
        }
    }

    private fun shortcut(context: Context): ShortcutInfoCompat =
        ShortcutInfoCompat
            .Builder(context, ID)
            .setShortLabel(context.getString(R.string.place_shopping))
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(
                Intent(context, MainActivity::class.java)
                    .setAction(Intent.ACTION_MAIN)
                    .putExtra(EXTRA_OPEN, PLACE_PREFIX + Place.SHOPPING.id),
            ).build()
}
