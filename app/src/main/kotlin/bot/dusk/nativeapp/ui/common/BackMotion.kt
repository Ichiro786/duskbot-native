package bot.dusk.nativeapp.ui.common

/** Fractions of the outgoing page's size, sampled at the gesture's current position. */
internal object BackMotion {
    private fun travel(progress: Float) = progress * (2f - progress)
    fun scale(progress: Float) = 1f - .1f * travel(progress)
    fun shift(progress: Float) = .04f * travel(progress)
    fun alpha(progress: Float) = ((1f - progress) / .3f).coerceIn(0f, 1f)
}
