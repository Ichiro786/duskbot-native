package bot.dusk.nativeapp.ui.common

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.ResizeMode.Companion.ScaleToBounds
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import bot.dusk.nativeapp.ui.theme.LocalDusk
import bot.dusk.nativeapp.ui.theme.Motion

/** The shared-element scope the whole navigation graph runs in, so a home row can grow into its chat. Null in previews and tests. */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }

/** The screen's own enter/exit animation, which shared elements on it follow. Null outside the navigation graph. */
val LocalScreenScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** The shared key a chat's home row and its chat screen use: the row grows into the screen (a container transform). */
fun chatBoundsKey(botId: String?, roomId: String?): String = if (roomId != null) "chat/room/$roomId" else "chat/bot/$botId"

/**
 * Marks a home row or a chat screen as one container in the Home → Chat transform. The chat is laid out at full size and
 * scaled into the row's bounds, so the transcript never re-measures per frame. Does nothing with Reduced motion on, or
 * outside the navigation graph.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.chatBounds(key: String, screen: Boolean = false): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val scope = LocalScreenScope.current ?: return this
    if (LocalDusk.current.reducedMotion) return this
    return with(shared) {
        this@chatBounds.sharedBounds(
            rememberSharedContentState(key),
            animatedVisibilityScope = scope,
            enter = fadeIn(Motion.effects(false)),
            exit = fadeOut(Motion.effectsFast(false)),
            boundsTransform = { _: Rect, _: Rect -> spring(Motion.SpatialDamping, Motion.SpatialStiffness * 0.9f, Rect.VisibilityThreshold) },
            resizeMode = ScaleToBounds(if (screen) ContentScale.FillWidth else ContentScale.Crop, Alignment.TopCenter),
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(if (screen) 0.dp else 24.dp)),
        )
    }
}

/**
 * How screens come and go: a shared axis. The new screen slides in a short way on a spatial spring while the old one slides
 * the other way; their fades are sequenced (out first, then in), so two screens are never seen through each other. Into a
 * chat from Home, the row's container transform does the moving and the screens only fade. Reduced motion cuts.
 */
object ScreenMotion {
    private fun shift(full: Int) = (full * Motion.AxisShiftFraction).toInt()
    private fun axis(still: Boolean) = if (still) spring(stiffness = Spring.StiffnessHigh, visibilityThreshold = IntOffset(1, 1)) else Motion.offset(false)

    fun enter(still: Boolean): EnterTransition =
        if (still) EnterTransition.None else slideInHorizontally(axis(false)) { shift(it) } + fadeIn(Motion.fadeThroughIn(false))

    fun exit(still: Boolean): ExitTransition =
        if (still) ExitTransition.None else slideOutHorizontally(axis(false)) { -shift(it) } + fadeOut(Motion.fadeThroughOut(false))

    fun popEnter(still: Boolean): EnterTransition =
        if (still) EnterTransition.None else slideInHorizontally(axis(false)) { -shift(it) } + fadeIn(Motion.fadeThroughIn(false))

    fun popExit(still: Boolean): ExitTransition =
        if (still) ExitTransition.None else slideOutHorizontally(axis(false)) { shift(it) } + fadeOut(Motion.fadeThroughOut(false))

    /** Into or out of a chat from the home: the row grows into the chat, so the screens only fade, and home recedes slightly. */
    fun chatEnter(still: Boolean): EnterTransition = if (still) EnterTransition.None else fadeIn(Motion.effects(false))
    fun homeExit(still: Boolean): ExitTransition = if (still) ExitTransition.None else fadeOut(Motion.effectsSlow(false)) + scaleOut(Motion.spatial(false), targetScale = 0.96f)
    fun homePopEnter(still: Boolean): EnterTransition = if (still) EnterTransition.None else fadeIn(Motion.effects(false)) + scaleIn(Motion.spatial(false), initialScale = 0.96f)
    fun chatPopExit(still: Boolean): ExitTransition = if (still) ExitTransition.None else fadeOut(Motion.effectsSlow(false))

    fun isChat(route: String?) = route != null && (route.startsWith("chat/") || route.startsWith("room/"))
}

/** Whether this navigation moves between Home and a chat, where the container transform runs instead of the shared axis. */
fun AnimatedContentTransitionScope<NavBackStackEntry>.homeToChat(home: String): Boolean =
    initialState.destination.route == home && ScreenMotion.isChat(targetState.destination.route)

fun AnimatedContentTransitionScope<NavBackStackEntry>.chatToHome(home: String): Boolean =
    targetState.destination.route == home && ScreenMotion.isChat(initialState.destination.route)
