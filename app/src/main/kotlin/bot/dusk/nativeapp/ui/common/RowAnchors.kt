package bot.dusk.nativeapp.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize

internal val LocalRowAnchors = staticCompositionLocalOf<RowAnchors?> { null }

// Coordinates stay live as lazy lists scroll. Only the outgoing page reads them, at draw time.
internal class RowAnchors {
    class Anchor(val radius: Float, val color: Color) {
        var coordinates: LayoutCoordinates? = null
    }
    data class Target(val row: BackMotion.Row, val color: Color)

    var home: LayoutCoordinates? = null
    val rows = mutableMapOf<String, Anchor>()

    fun target(key: String): Target? {
        val page = home?.takeIf { it.isAttached } ?: return null
        val anchor = rows[key] ?: return null
        val coordinates = anchor.coordinates?.takeIf { it.isAttached } ?: return null
        val bounds = page.localBoundingBoxOf(coordinates, clipBounds = false)
        val row = BackMotion.Row(bounds.left, bounds.top, bounds.width, bounds.height, anchor.radius)
        val visible = page.localBoundingBoxOf(coordinates).intersect(page.size.toSize().toRect())
        return if (row.isVisible(visible.width, visible.height)) Target(row, anchor.color) else null
    }
}

@Composable
internal fun Modifier.rowAnchor(key: String, corner: Dp, color: Color): Modifier {
    val anchors = LocalRowAnchors.current ?: return this
    val radius = with(LocalDensity.current) { corner.toPx() }
    val anchor = remember(key, radius, color) { RowAnchors.Anchor(radius, color) }
    DisposableEffect(anchors, key, anchor) {
        anchors.rows[key] = anchor
        onDispose { if (anchors.rows[key] === anchor) anchors.rows.remove(key) }
    }
    return onGloballyPositioned { anchor.coordinates = it }
}
