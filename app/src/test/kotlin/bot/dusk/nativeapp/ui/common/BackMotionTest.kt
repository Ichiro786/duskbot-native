package bot.dusk.nativeapp.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackMotionTest {
    @Test fun outgoingTracksFingerWithoutFading() {
        for (step in 0..100) {
            val p = step / 100f
            assertEquals(p, BackMotion.shift(p), 0f)
            assertEquals(1f, BackMotion.alpha(p), 0f)
            assertTrue(BackMotion.scale(p) in .98f..1f)
        }
        assertEquals(1f, BackMotion.scale(0f), 0f)
        assertEquals(.985f, BackMotion.scale(.5f), .00001f)
        assertEquals(.98f, BackMotion.scale(1f), .00001f)
        assertEquals(0f, BackMotion.corner(0f), 0f)
        assertEquals(.15625f, BackMotion.corner(.0375f), .00001f)
        assertEquals(1f, BackMotion.corner(.15f), 0f)
        assertEquals(1f, BackMotion.corner(1f), 0f)
    }

    @Test fun previousPageReturnsToRestAsScrimLifts() {
        assertEquals(.96f, BackMotion.previousScale(0f), 0f)
        assertEquals(.99f, BackMotion.previousScale(.5f), .00001f)
        assertEquals(-.06f, BackMotion.previousShift(0f), 0f)
        assertEquals(-.015f, BackMotion.previousShift(.5f), .00001f)
        assertEquals(1f, BackMotion.previousScale(1f), 0f)
        assertEquals(0f, BackMotion.previousShift(1f), 0f)
        for (step in 1..100) {
            val before = (step - 1) / 100f
            val p = step / 100f
            assertTrue(BackMotion.previousScale(p) >= BackMotion.previousScale(before))
            assertTrue(BackMotion.previousShift(p) >= BackMotion.previousShift(before))
            for (dark in listOf(false, true)) {
                assertTrue(BackMotion.scrim(p, dark) < BackMotion.scrim(before, dark))
                assertEquals((if (dark) .5f else .32f) * (1f - p), BackMotion.scrim(p, dark), .00001f)
            }
        }
    }
}
