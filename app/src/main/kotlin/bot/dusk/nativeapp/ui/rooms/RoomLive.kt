package bot.dusk.nativeapp.ui.rooms

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.graphicsLayer
import bot.dusk.nativeapp.ui.common.OverlayBack
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import bot.dusk.nativeapp.protocol.Bot
import bot.dusk.nativeapp.protocol.Message
import bot.dusk.nativeapp.protocol.Responder
import bot.dusk.nativeapp.protocol.RoomWait
import bot.dusk.nativeapp.ui.avatar.BotAvatar
import bot.dusk.nativeapp.ui.avatar.Mood
import bot.dusk.nativeapp.ui.chat.preview
import bot.dusk.nativeapp.ui.theme.BotColors
import bot.dusk.nativeapp.ui.theme.LocalDusk
import bot.dusk.nativeapp.ui.theme.Surface
import bot.dusk.nativeapp.ui.theme.glass
import bot.dusk.nativeapp.ui.theme.motion
import bot.dusk.nativeapp.ui.theme.tint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A working halo around an avatar: a breathing ring and a dot in orbit while [active]. Still under Reduced motion
 * (a steady ring only), and nothing at all when idle.
 */
fun Modifier.workingHalo(active: Boolean, color: Color, still: Boolean): Modifier = if (!active) this else this.then(Modifier.drawBehind {
    val r = size.minDimension / 2f
    drawCircle(color.copy(alpha = 0.55f), r * 1.1f + 3.dp.toPx(), center, style = Stroke(2.dp.toPx()))
})

@Composable
fun WorkingHalo(active: Boolean, color: Color, size: Dp, content: @Composable BoxScope.() -> Unit) {
    val still = LocalDusk.current.reducedMotion
    if (!active || still) {
        Box(Modifier.size(size).workingHalo(active, color, still), contentAlignment = Alignment.Center, content = content)
        return
    }
    val spin = rememberInfiniteTransition(label = "halo")
    val breath by spin.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath")
    val orbit by spin.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "orbit")
    Box(
        Modifier.size(size).testTag("avatar.halo").drawBehind {
            val r = this.size.minDimension / 2f
            drawCircle(color.copy(alpha = 0.18f + 0.22f * breath), r * 1.1f + (2f + 4f * breath) * density, center)
            drawCircle(color.copy(alpha = 0.75f), r * 1.1f + 3.dp.toPx(), center, style = Stroke(2.dp.toPx()))
            val a = orbit * 2 * PI
            val ring = r * 1.1f + 3.dp.toPx()
            drawCircle(color, 3.dp.toPx(), Offset(center.x + (cos(a) * ring).toFloat(), center.y + (sin(a) * ring).toFloat()))
        },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Who is answering in the room right now ("Rook is replying…"), who waits on whom, and the room's turn-taking toggle:
 * all at once (every member answers) or one at a time (the workspace picks one member per message).
 */
@Composable
fun RoomLiveStrip(
    speakers: List<String>,
    waits: List<RoomWait>,
    members: List<Bot>,
    responder: Responder?,
    held: Set<String>,
    onTurns: ((Responder) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val byId = remember(members) { members.associateBy { it.id } }
    val waiting = waits.filter { !it.running && it.botId !in speakers }
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp).animateContentSize(motion.size).testTag("room.live"),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onTurns != null) {
            val together = responder == Responder.Everyone
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(scheme.surfaceContainerHigh)
                    .clickable(role = Role.Switch, onClickLabel = if (together) "One at a time" else "All at once") { onTurns(if (together) Responder.Auto else Responder.Everyone) }
                    .padding(horizontal = 12.dp, vertical = 7.dp).testTag("room.turns"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (together) Icons.Rounded.Groups else Icons.Rounded.RecordVoiceOver, null, Modifier.size(16.dp), tint = scheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text(when (responder) { Responder.Everyone -> "All at once"; Responder.Mentions -> "Mentions only"; is Responder.Member -> byId[responder.botId]?.name ?: "One lead"; else -> "dusk picks" }, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
        }
        speakers.forEach { id ->
            val bot = byId[id] ?: return@forEach
            AnimatedVisibility(true, enter = fadeIn() + expandHorizontally()) {
                Pill(bot, "${bot.name} is replying…", active = true)
            }
        }
        waiting.forEach { wait ->
            val bot = byId[wait.botId] ?: return@forEach
            val on = wait.waitingFor?.let { byId[it]?.name }
            Pill(bot, if (on != null) "${bot.name} waits for $on" else "${bot.name} is next", active = false)
        }
        held.forEach { id -> byId[id]?.let { Pill(it, "${it.name} is stopped", active = false) } }
    }
}

@Composable
private fun Pill(bot: Bot, text: String, active: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val color = BotColors.of(bot.tint)
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (active) color.copy(alpha = 0.16f) else scheme.surfaceContainer)
            .padding(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 4.dp).testTag("room.pill"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WorkingHalo(active, color, 24.dp) { BotAvatar(bot.name, bot.body, bot.tint, 22.dp, mood = if (active) Mood.Working else Mood.Idle) }
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (active) scheme.onSurface else scheme.onSurfaceVariant, maxLines = 1)
    }
}

/** The room's brief as a bar under the top bar: one line until opened, remembered per room. */
@Composable
fun BulletinBar(roomId: String, bulletin: String, modifier: Modifier = Modifier) {
    if (bulletin.isBlank()) return
    var open by rememberSaveable(roomId) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth()
            .glass(RoundedCornerShape(20.dp), elevated = false)
            .clickable(role = Role.Button, onClickLabel = if (open) "Collapse brief" else "Expand brief") { open = !open }
            .animateContentSize(motion.size)
            .padding(horizontal = 14.dp, vertical = 10.dp).testTag("room.bulletin"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Campaign, null, Modifier.size(18.dp), tint = scheme.primary)
            Spacer(Modifier.width(10.dp))
            Text(
                if (open) "Room brief" else bulletin.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty(),
                style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = scheme.onSurfaceVariant)
        }
        if (open) Text(
            bulletin, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp).heightCap(),
        )
    }
}

@Composable
private fun Modifier.heightCap(): Modifier = this.then(Modifier.verticalScroll(rememberScrollState()))

/**
 * The pins drawer: slides in from the right edge (a swipe left from the edge, or the pin button) over the transcript,
 * in frosted glass. It holds the conversation's pinned message, which the person or a bot pinned, with Jump and
 * Unpin, and the room's brief.
 */
@Composable
fun BoxScope.PinsDrawer(
    open: Boolean,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    pinned: Message?,
    pinnedAuthor: String?,
    bulletin: String,
    onJump: (String) -> Unit,
    onUnpin: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    // The edge: a thin strip on the right that opens the drawer on a leftward swipe.
    if (!open) Box(
        Modifier.align(Alignment.CenterEnd).fillMaxHeight(0.6f).width(18.dp).testTag("pins.edge")
            .pointerInput(Unit) {
                var pulled = 0f
                detectHorizontalDragGestures(onDragStart = { pulled = 0f }) { _, drag -> pulled += drag; if (pulled < -48f) { pulled = 0f; onOpen() } }
            },
    )
    val still = LocalDusk.current.reducedMotion
    AnimatedVisibility(
        open, Modifier.align(Alignment.CenterEnd),
        enter = if (still) EnterTransition.None else slideInHorizontally(motion.offset) { it } + fadeIn(),
        exit = if (still) ExitTransition.None else slideOutHorizontally(motion.offset) { it } + fadeOut(),
    ) {
        val shown = remember { Animatable(1f) }
        LaunchedEffect(open) { if (open) shown.snapTo(1f) }
        OverlayBack(shown, closing = !open, peek = .12f, onCommit = onClose)
        var drag by remember { mutableFloatStateOf(0f) }
        Column(
            Modifier.fillMaxHeight().width(320.dp).graphicsLayer { translationX = (1f - shown.value) * size.width }.statusBarsPadding().padding(top = 72.dp, bottom = 96.dp, end = 8.dp)
                .glass(RoundedCornerShape(28.dp), surface = Surface.Overlay)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(onDragEnd = { if (drag > 80f) onClose(); drag = 0f }) { _, d -> drag = (drag + d).coerceAtLeast(0f) }
                }
                .padding(18.dp).testTag("pins.drawer"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PushPin, null, tint = scheme.primary)
                Spacer(Modifier.width(10.dp))
                Text("Pinned", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("Close") }
            }
            if (pinned == null) Text("Nothing is pinned here. Hold a message and choose Pin; a bot can pin one too.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            else Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(scheme.surfaceContainerHigh)
                    .clickable(role = Role.Button, onClickLabel = "Jump to message") { onJump(pinned.id); onClose() }
                    .padding(14.dp).testTag("pins.item"),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(pinnedAuthor ?: if (pinned.isUser) "You" else "Bot", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                Text(preview(pinned), style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis)
                Row {
                    TextButton(onClick = { onJump(pinned.id); onClose() }, Modifier.testTag("pins.jump")) {
                        Text("Jump"); Spacer(Modifier.width(4.dp)); Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(16.dp))
                    }
                    if (onUnpin != null) TextButton(onClick = onUnpin, Modifier.testTag("pins.unpin")) { Text("Unpin") }
                }
            }
            if (bulletin.isNotBlank()) {
                Text("Room brief", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                Text(bulletin, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()))
            }
        }
    }
}

/** For the drawer's semantics: who pinned is not on the wire, so the label names the message's author. */
fun pinAuthor(message: Message?, names: Map<String, String>, botName: String?): String? = when {
    message == null -> null
    message.isUser -> "You"
    else -> message.from?.let { names[it] } ?: botName
}

@Suppress("unused")
private fun Modifier.label(text: String) = semantics { contentDescription = text }
