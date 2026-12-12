package bot.dusk.nativeapp.data

import bot.dusk.nativeapp.protocol.Place
import bot.dusk.nativeapp.protocol.SealTrustError
import org.junit.Assert.*
import org.junit.Test

class SealIdentityTest {
    @Test fun identityIsBoundToOnePairingAndOnlyRePairingResetsIt() {
        fun place(id: String) = SavedPlace(Place(id, id, id, "server", "https", addedAt = 0), "test")
        val first = place("one")
        val other = place("two")
        val vault = VaultContents("install", listOf(first, other))
        val pinned = vault.pinIdentity(first, "issuer").pinIdentity(other, "different")
        assertEquals(pinned, pinned.pinIdentity(first, "issuer"))
        assertThrows(SealTrustError::class.java) { pinned.pinIdentity(first, "substitute") }
        val replacement = first.copy(token = "new")
        val paired = pinned.copy(places = listOf(replacement))
        assertThrows(SealTrustError::class.java) { paired.pinIdentity(first, "issuer") }
        assertEquals("new issuer", paired.pinIdentity(replacement, "new issuer").places.single().sealIdentity)
    }
}
