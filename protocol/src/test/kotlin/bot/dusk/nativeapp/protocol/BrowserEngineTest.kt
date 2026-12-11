package bot.dusk.nativeapp.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BrowserEngineTest {
    private fun parse(s: String) = BrowserEngine.from(Json.parseToJsonElement(s).jsonObject)

    @Test fun readyOnlyWhenInstalledAndIdle() {
        assertTrue(parse("""{"kind":"engine","version":"1"}""")!!.ready)
        assertFalse(parse("""{"kind":"engine","installing":true}""")!!.ready)
        val missing = parse("""{"kind":"unavailable","reason":"No Chromium","installable":true,"installError":"disk full"}""")!!
        assertFalse(missing.ready); assertTrue(missing.installable)
        assertEquals("disk full", missing.error); assertEquals("No Chromium", missing.reason)
        assertFalse(parse("""{"kind":"unavailable","installable":false}""")!!.installable)
        assertNull(BrowserEngine.from(null as JsonObject?))
    }

    @Test fun recognisesTheMissingBrowserAnswer() {
        assertTrue(BrowserEngine.missing("Install the browser first."))
        assertFalse(BrowserEngine.missing("The workspace answered 502"))
        assertFalse(BrowserEngine.missing(null))
    }
}
