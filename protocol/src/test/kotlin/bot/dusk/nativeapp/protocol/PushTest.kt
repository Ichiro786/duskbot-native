package bot.dusk.nativeapp.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PushTest {
    @Test fun workspaceRoundTrip() {
        val p = PushPayload.from(mapOf("dusk" to "1", "kind" to "message", "threadId" to "t", "environmentId" to "second"))!!
        val uri = NotificationRoute.buildOpenUri(null, null, p.threadId, p.environmentId)
        assertEquals("second", Links.parseOpenLink(uri)?.get("env"))
        assertNull(Links.parseOpenLink(uri + "&env=other"))
    }
    @Test fun dataPushParses() {
        val p = PushPayload.from(mapOf("dusk" to "1", "kind" to "message", "botId" to "b1", "threadId" to "t1", "id" to "m1", "botName" to "Scout", "badge" to "3"))!!
        assertEquals("Scout", p.botName); assertEquals(3, p.badge); assertEquals("New message", p.line)
    }

    @Test fun askAndRead() {
        assertEquals("Needs your answer", PushPayload.from(mapOf("dusk" to "1", "kind" to "approval", "threadId" to "t", "requestId" to "r"))!!.line)
        assertTrue(PushPayload.from(mapOf("dusk" to "1", "kind" to "read", "threadId" to "t"))!!.isRead)
    }

    @Test fun notOurs() {
        assertNull(PushPayload.from(mapOf("kind" to "message", "threadId" to "t")))
        assertNull(PushPayload.from(mapOf("dusk" to "1", "kind" to "message")))
    }
}
