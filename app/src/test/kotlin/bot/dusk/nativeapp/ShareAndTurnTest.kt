package bot.dusk.nativeapp

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareAndTurnTest {
    @Test fun sharingReservesOneSlotWhenPinsFillTheLauncher() {
        assertEquals(0, shareLimit(0, 1))
        assertEquals(1, shareLimit(4, 6))
        assertEquals(4, shareLimit(6, 2))
        assertEquals(6, shareLimit(6, 0))
    }

    @Test fun chipsUseWholeWords() {
        assertEquals("Reply", turnChip("Needs you"))
        assertEquals("Search", turnChip("Searching the web"))
        assertEquals("Tool", turnChip("Using a tool"))
        assertEquals("Read", turnChip("Reading a page"))
        assertEquals("Stopped", turnChip("Stopped"))
    }
}
