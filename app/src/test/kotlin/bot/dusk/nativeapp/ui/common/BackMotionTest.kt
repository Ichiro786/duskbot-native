package bot.dusk.nativeapp.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackMotionTest {
    @Test fun peekKeepsTheWholePageOpaque() {
        for (p in listOf(.05f, .1f, .25f, .5f, .7f)) {
            assertEquals(1f, BackMotion.alpha(p), 0f)
            assertTrue(BackMotion.scale(p) in .9f..<1f)
            assertTrue(BackMotion.shift(p) > 0f)
        }
    }

    @Test fun shortSwipesRevealThePageEarlyWithoutReversing() {
        assertTrue(BackMotion.shift(.25f) > BackMotion.shift(1f) * .25f)
        for (step in 1..100) {
            val previous = (step - 1) / 100f
            val p = step / 100f
            assertTrue(BackMotion.shift(p) >= BackMotion.shift(previous))
            assertTrue(BackMotion.scale(p) <= BackMotion.scale(previous))
            assertTrue(BackMotion.alpha(p) <= BackMotion.alpha(previous))
        }
    }

    @Test fun cancellationRestoresThePageAndCommitFadesLate() {
        assertEquals(1f, BackMotion.scale(0f), 0f)
        assertEquals(0f, BackMotion.shift(0f), 0f)
        assertEquals(1f, BackMotion.alpha(0f), 0f)
        assertEquals(.9f, BackMotion.scale(1f), .001f)
        assertEquals(.5f, BackMotion.alpha(.85f), .001f)
        assertEquals(0f, BackMotion.alpha(1f), 0f)
    }
}
