package bot.dusk.nativeapp.data

import bot.dusk.nativeapp.protocol.Snapshot
import bot.dusk.nativeapp.protocol.WireJson
import bot.dusk.nativeapp.ui.chat.ChatOpenCostTest
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatSliceTest {
    @Test fun coldThreadWaitsForItsOwner() {
        val target = bot.dusk.nativeapp.OpenTarget(threadId = "t1")
        assertEquals(null, target.resolve(WorkspaceState()))
        assertEquals(null, target.resolve(WorkspaceState(loaded = true)))
        val snapshot = WorkspaceState(loaded = true, bots = workspace().bots)
        assertEquals("bot1", target.resolve(snapshot)?.botId)
    }

    private fun workspace() = Snapshot.from(WireJson.parseToJsonElement(ChatOpenCostTest.workspaceJson(bots = 4, messages = 6)).jsonObject)

    @Test fun aChatIgnoresOtherBotsChanges() {
        val snap = workspace()
        val base = WorkspaceState(loaded = true, bots = snap.bots, working = setOf("t0"))
        val slice = base.forChat("bot1", null)
        assertEquals(listOf("bot1"), slice.bots.map { it.id })
        assertTrue(slice.working.isEmpty())
        // Another bot starts working and is renamed: the open chat's slice is unchanged, so it doesn't recompose.
        val busier = base.copy(working = setOf("t0", "t2"), bots = base.bots.map { if (it.id == "bot2") it.copy(name = "Renamed") else it })
        assertEquals(slice, busier.forChat("bot1", null))
        // Its own thread working does change it.
        assertEquals(setOf("t1"), base.copy(working = setOf("t1")).forChat("bot1", null).working)
    }

    @Test fun reconnectKeepsUnchangedMessagesAndLists() {
        val first = workspace().bots.first().messages!!
        val again = workspace().bots.first().messages!!
        assertNotSame(first, again)
        assertSame("an identical transcript keeps its list, so remember(messages) holds", first, reuseMessages(first, again))
        val grown = again + again.last().copy(id = "new")
        val merged = reuseMessages(first, grown)!!
        assertSame(first[0], merged[0])
        assertEquals("new", merged.last().id)
        val edited = again.mapIndexed { i, m -> if (i == 2) m.copy(text = "edited") else m }
        val kept = reuseMessages(first, edited)!!
        assertSame(first[1], kept[1]); assertEquals("edited", kept[2].text)
    }
}
