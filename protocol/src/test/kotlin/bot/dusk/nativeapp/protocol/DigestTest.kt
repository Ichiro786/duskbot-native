package bot.dusk.nativeapp.protocol

import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DigestTest {
    private fun json(text: String) = WireJson.parseToJsonElement(text).jsonObject

    @Test fun digestRowParses() {
        val m = Message.from(json("""{"id":"d1","role":"bot","kind":"digest","text":"","digest":{"turnId":"t1","botId":"b","threadId":"th","at":1,"durationMs":130000,"firstReplyMs":2400,"tools":[{"name":"Bash","count":12,"failed":1},{"name":"Edit","count":2}],"files":{"changed":["a.kt"],"added":["b.kt","c.kt"],"deleted":[]},"memory":[],"reply":"Done.","usage":{"input":1200,"output":340,"costUsd":0.0123},"model":"m-1","hookCoverage":"full"}}"""))!!
        assertTrue(m.hidden)
        val d = m.digest!!
        assertEquals(14, d.toolCalls)
        assertEquals(3, d.files)
        assertEquals("2m 10s · 14 tool calls · 3 files", d.summary())
        assertEquals(0.0123, d.costUsd)
    }

    @Test fun onlyDigestRows() {
        assertNull(Message.from(json("""{"id":"x","role":"bot","kind":"text","text":"hi","digest":{"turnId":"t"}}"""))!!.digest)
        assertEquals("t9", Message.from(json("""{"id":"x","role":"bot","kind":"text","text":"hi","turnId":"t9"}"""))!!.turnId)
    }

    @Test fun durations() {
        assertEquals("450ms", TurnDigest.duration(450))
        assertEquals("42s", TurnDigest.duration(42_000))
        assertEquals("1h 2m", TurnDigest.duration(3_720_000))
    }

    private fun assertTrue(v: Boolean) = kotlin.test.assertTrue(v)
}
