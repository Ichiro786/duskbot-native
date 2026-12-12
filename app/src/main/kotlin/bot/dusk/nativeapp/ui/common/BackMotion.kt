package bot.dusk.nativeapp.ui.common

/** Fractions of page size at seek progress p, from rest (0) to committed (1). */
internal object BackMotion {
    private fun out(p: Float) = p * (2f - p)
    fun scale(p: Float) = 1f - .02f * out(p)
    fun shift(p: Float) = p
    fun alpha(@Suppress("UNUSED_PARAMETER") p: Float) = 1f
    fun corner(p: Float) = smooth(p, 0f, .15f)

    private fun smooth(p: Float, start: Float, end: Float): Float {
        val t = ((p - start) / (end - start)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun previousScale(p: Float) = .96f + .04f * out(p)
    fun previousShift(p: Float) = -.06f * (1f - out(p))
    fun scrim(p: Float, dark: Boolean) = (if (dark) .5f else .32f) * (1f - p)

    // Choose once per pop. Follow layout changes, but never switch motion mid-gesture.
    class Target<T : Any> {
        private var started = false
        private var last: T? = null

        fun resolve(visible: T?): T? {
            if (!started || last != null) last = visible ?: last
            started = true
            return last
        }
    }

    data class Row(val x: Float, val y: Float, val width: Float, val height: Float, val radius: Float) {
        fun isVisible(visibleWidth: Float, visibleHeight: Float) =
            width > 0f && height > 0f && visibleWidth > 0f && visibleHeight > 0f &&
                visibleWidth * visibleHeight >= width * height * .5f
    }

    data class Pose(
        val x: Float, val y: Float, val scale: Float, val width: Float, val height: Float,
        val radius: Float, val cover: Float, val alpha: Float,
    )

    // Express the existing leading-edge slide with a top-left pivot.
    fun slidePose(p: Float, width: Float, height: Float, cornerPx: Float, rtl: Boolean): Pose {
        val scale = scale(p)
        return Pose(
            x = width * (if (rtl) 1f - scale - shift(p) else shift(p)),
            y = height * (1f - scale) / 2f,
            scale = scale, width = width * scale, height = height * scale,
            radius = cornerPx * corner(p) * scale, cover = 0f, alpha = alpha(p),
        )
    }

    // Uniformly fill the crop, even for a tall carousel card on a landscape page.
    fun containerPose(p: Float, width: Float, height: Float, row: Row, cornerPx: Float, rtl: Boolean): Pose {
        val m = smooth(p, 0f, 1f)
        val follow = width * .1f * (4f * p * (1f - p))
        val round = smooth(p, .15f, 1f)
        val w = width * (1f - m) + row.width * m
        val h = height * (1f - m) + row.height * m
        return Pose(
            x = row.x * m + if (rtl) -follow else follow,
            y = row.y * m,
            scale = maxOf(w / width, h / height),
            width = w, height = h,
            radius = cornerPx * corner(p) * (1f - round) + row.radius * round,
            cover = smooth(p, .55f, .82f),
            alpha = 1f - smooth(p, .84f, 1f),
        )
    }
}
