package bot.dusk.nativeapp.data

import org.junit.Assert.*
import org.junit.Test

class VoiceStateTest {
    @Test fun cancellingTheLastAskResumesListeningWithoutRevivingEndedCalls() {
        val asking = CallUi(phase = CallUi.Phase.Thinking, asking = "two")
        assertEquals("one", asking.afterRequest("one").asking)
        assertEquals(CallUi.Phase.Listening, asking.afterRequest(null).phase)
        assertNull(asking.afterRequest(null).asking)
        val ended = CallUi(phase = CallUi.Phase.Ended)
        assertEquals(ended, ended.afterRequest("late"))
    }
}
