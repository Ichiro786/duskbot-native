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

    private val row = BackMotion.Row(20f, 500f, 360f, 80f, 6f)
    private fun pose(p: Float, rtl: Boolean = false) =
        BackMotion.containerPose(p, 400f, 800f, row, 28f, rtl)

    @Test fun closesFromFullPageToExactRow() {
        assertEquals(BackMotion.Pose(0f, 0f, 1f, 400f, 800f, 0f, 0f, 1f), pose(0f))
        assertEquals(BackMotion.Pose(20f, 500f, .9f, 360f, 80f, 6f, 1f, 0f), pose(1f))
        assertEquals(28f, pose(.15f).radius, .001f)
    }

    @Test fun shrinksWithoutSquashingAndCoversBeforeFading() {
        var last = pose(0f)
        for (i in 1..100) {
            val next = pose(i / 100f)
            assertTrue(next.scale <= last.scale && next.height <= last.height)
            assertTrue(next.height <= 800f * next.scale + .001f)
            assertTrue(next.cover >= last.cover && next.alpha <= last.alpha)
            assertTrue(next.alpha == 1f || next.cover == 1f)
            last = next
        }
        assertEquals(0f, pose(.55f).cover, 0f)
        assertEquals(1f, pose(.82f).cover, 0f)
        assertEquals(1f, pose(.84f).alpha, 0f)
    }

    @Test fun onlyFingerFollowMirrorsInRtl() {
        assertEquals(50f, pose(.5f).x, .001f)
        assertEquals(pose(.5f).copy(x = -30f), pose(.5f, true))
        assertEquals(pose(1f), pose(1f, true))
    }

    @Test fun slideStaysSlideAndShrinkKeepsLastVisibleTarget() {
        val slide = BackMotion.Target<String>()
        assertEquals(null, slide.resolve(null))
        assertEquals(null, slide.resolve("late"))
        val shrink = BackMotion.Target<String>()
        assertEquals("first", shrink.resolve("first"))
        assertEquals("moved", shrink.resolve("moved"))
        assertEquals("moved", shrink.resolve(null))
    }

    @Test fun landscapePageCoversTallCarouselCard() {
        val card = BackMotion.Row(16f, 120f, 228f, 188f, 32f)
        val end = BackMotion.containerPose(1f, 800f, 400f, card, 28f, false)
        assertEquals(card.width, end.width, 0f)
        assertEquals(card.height, end.height, 0f)
        assertTrue(end.scale * 400f >= card.height)
    }

    @Test fun missingRowMatchesLeadingEdgeSlide() {
        for (rtl in listOf(false, true)) for (i in 0..100) {
            val p = i / 100f
            val slide = BackMotion.slidePose(p, 400f, 800f, 28f, rtl)
            val leadingEdge = if (rtl) slide.x + slide.width else slide.x
            assertEquals(if (rtl) 400f * (1f - p) else 400f * p, leadingEdge, .0001f)
            assertEquals(400f, slide.y + slide.height / 2f, .0001f)
            assertEquals(BackMotion.scale(p), slide.scale, 0f)
            assertEquals(1f, slide.alpha, 0f)
            assertEquals(0f, slide.cover, 0f)
        }
    }

    @Test fun onlyRowsAtLeastHalfVisibleCanReceiveThePage() {
        assertTrue(row.isVisible(360f, 40f))
        assertTrue(row.isVisible(180f, 80f))
        assertTrue(!row.isVisible(360f, 39f))
        assertTrue(!row.isVisible(180f, 79f))
        assertTrue(!row.isVisible(-1f, -1f))
        assertTrue(!row.copy(width = 0f).isVisible(0f, 80f))
    }
}
