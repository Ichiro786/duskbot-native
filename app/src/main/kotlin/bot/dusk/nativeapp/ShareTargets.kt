package bot.dusk.nativeapp

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.viewModelScope
import bot.dusk.nativeapp.ui.avatar.Avatars
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun shareId(place: String, bot: String) = "share:$place:$bot"
private data class Target(val id: String, val name: String, val body: String?, val color: String)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal fun AppModel.watchShareTargets(context: Context) {
    viewModelScope.launch {
        workspace.collectLatest { ws ->
            if (ws == null && places.value == null) return@collectLatest
            val place = ws?.saved?.place?.id
            val targets = if (ws == null || place == null) flowOf(emptyList()) else
                combine(ws.state.filter { it.loaded }, settings.shareBots(place)) { state, selected ->
                    state.bots.filter { !it.hidden && it.id in selected }.map {
                        Target(shareId(place, it.id), it.name, it.body, it.color)
                    }
                }
            targets.distinctUntilChanged().collect { list ->
                withContext(Dispatchers.IO) {
                    try {
                        val shortcuts = list.take(ShortcutManagerCompat.getMaxShortcutCountPerActivity(context))
                            .mapIndexed { rank, bot ->
                                ShortcutInfoCompat.Builder(context, bot.id)
                                    .setShortLabel(bot.name.ifBlank { "Bot" })
                                    .setCategories(setOf("bot.dusk.SHARE"))
                                    .setRank(rank)
                                    .setIntent(Intent(context, MainActivity::class.java)
                                        .setAction(Intent.ACTION_VIEW).putExtra(Intent.EXTRA_SHORTCUT_ID, bot.id))
                                    .setIcon(IconCompat.createWithBitmap(Avatars.renderBitmap(bot.body, bot.color)))
                                    .build()
                            }
                        val obsolete = ShortcutManagerCompat.getDynamicShortcuts(context).map { it.id }
                            .filter { id -> id.startsWith("share:") && shortcuts.none { it.id == id } }
                        if (obsolete.isNotEmpty()) ShortcutManagerCompat.removeDynamicShortcuts(context, obsolete)
                        val existing = ShortcutManagerCompat.getDynamicShortcuts(context).filterNot { it.id.startsWith("share:") }
                        if (shortcuts.isNotEmpty()) ShortcutManagerCompat.setDynamicShortcuts(context, existing + shortcuts)
                    } catch (_: RuntimeException) {
                        // Android may still have the launcher locked during startup.
                    }
                }
            }
        }
    }
}
