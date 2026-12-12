package bot.dusk.nativeapp.protocol

import kotlin.test.*

class RcTest {
    @Test fun invalidLinks() {
        for (id in listOf("", "a%2Fb", "%zz", "a".repeat(201))) {
            assertNull(DeepLinks.parse("duskbot://bot/$id"))
            assertNull(DeepLinks.parse("https://dusk.bot/m/bot/$id"))
        }
        assertNull(Links.signIn("duskbot://signin?c=%zz").code)
        assertEquals("ABCDEFGH", Links.signIn("duskbot://signin?c=abcdefgh&email=%").code)
    }
}
