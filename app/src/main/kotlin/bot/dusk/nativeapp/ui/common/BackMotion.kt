package bot.dusk.nativeapp.ui.common

/** Fractions of page size at seek progress p, from rest (0) to committed (1). */
internal object BackMotion {
    private fun out(p: Float) = p * (2f - p)
    fun scale(p: Float) = 1f - .02f * out(p)
    fun shift(p: Float) = p
    fun alpha(@Suppress("UNUSED_PARAMETER") p: Float) = 1f
    fun corner(p: Float): Float {
        val t = (p / .15f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun previousScale(p: Float) = .96f + .04f * out(p)
    fun previousShift(p: Float) = -.06f * (1f - out(p))
    fun scrim(p: Float, dark: Boolean) = (if (dark) .5f else .32f) * (1f - p)
}
