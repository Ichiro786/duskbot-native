package bot.dusk.nativeapp.protocol

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.bouncycastle.crypto.hpke.HPKE
import org.bouncycastle.crypto.params.ECDomainParameters
import org.bouncycastle.crypto.params.ECPublicKeyParameters
import org.bouncycastle.jce.ECNamedCurveTable
import java.math.BigInteger

// --- 1. Sealed Fields (HPKE P-256 / HKDF-SHA256 / AES-256-GCM matching server/sealed-fields.ts) ---

object SealedFields {
    private const val SEALED_VALUE_INFO = "dusk bot sealed value v1"
    private const val SEALED_VALUE_LABEL = "openmausbot-sealed-value-v1"
    private val curveSpec = ECNamedCurveTable.getParameterSpec("secp256r1")
    private val domain = ECDomainParameters(curveSpec.curve, curveSpec.g, curveSpec.n, curveSpec.h)

    /** Exact JSON array AAD matching `sealedValueAAD(keyId, purpose, target)` in `shared/saved-secrets.ts`. */
    fun aad(keyId: String, purpose: String, target: List<String> = emptyList()): ByteArray =
        buildJsonArray {
            add(JsonPrimitive(SEALED_VALUE_LABEL))
            add(JsonPrimitive(keyId))
            add(JsonPrimitive(purpose))
            add(buildJsonArray { target.forEach { add(JsonPrimitive(it)) } })
        }.toString().toByteArray()

    /** Seals a map of field values for `server/sealed-fields.ts` `unsealFields`. */
    fun sealValues(
        values: Map<String, String>,
        key: CardSealKey,
        purpose: String,
        target: List<String> = emptyList(),
    ): SealedCardSecret {
        CardSeal.verifySealKey(key)
        val payload = buildJsonObject {
            put("values", buildJsonObject { values.forEach { (k, v) -> put(k, v) } })
        }.toString().toByteArray()
        return try {
            val x = BigInteger(1, Codec.unbase64(key.x))
            val y = BigInteger(1, Codec.unbase64(key.y))
            val point = curveSpec.curve.createPoint(x, y)
            val pubParams = ECPublicKeyParameters(point, domain)
            val hpke = HPKE(HPKE.mode_base, HPKE.kem_P256_SHA256, HPKE.kdf_HKDF_SHA256, HPKE.aead_AES_GCM256)
            val out = hpke.seal(pubParams, SEALED_VALUE_INFO.toByteArray(), aad(key.keyId, purpose, target), payload, null, null, null)
            SealedCardSecret(
                keyId = key.keyId,
                encapsulatedKey = Codec.base64url(out[0]),
                ciphertext = Codec.base64url(out[1]),
            )
        } finally {
            payload.fill(0)
        }
    }
}

/** Fetches the server's ephemeral HPKE public key (`GET /api/seal-key`). */
suspend fun WorkspaceClient.sealKey(): CardSealKey? =
    (request("GET", "/api/seal-key") as? JsonObject)?.obj("sealKey")?.let(CardSealKey::from)

/** Connects a 1Password service account token (`ops_...`) remotely using HPKE sealed-fields (`POST /api/logins/1password`). */
suspend fun WorkspaceClient.connectOnePassword(token: String): OnePasswordStatus {
    val clean = token.trim()
    if (!clean.startsWith("ops_")) throw IllegalArgumentException("1Password service account tokens start with ops_.")
    val key = sealKey() ?: throw IllegalStateException("The workspace did not return a sealing key.")
    suspend fun postWith(k: CardSealKey): OnePasswordStatus {
        val sealed = SealedFields.sealValues(mapOf("token" to clean), k, purpose = "onepassword.connect")
        val op = (request("POST", "/api/logins/1password", buildJsonObject { put("sealed", sealed.toJson()) }) as? JsonObject)?.obj("onePassword")
        return OnePasswordStatus(op?.bool("connected") == true, op?.arr("vaults")?.size ?: 0, op?.str("error"))
    }
    return try {
        postWith(key)
    } catch (e: HttpError) {
        val fresh = (e.answer as? JsonObject)?.obj("sealKey")?.let(CardSealKey::from)
        if (fresh != null && fresh.keyId != key.keyId) postWith(fresh) else throw e
    }
}

// --- 2. Live Voice Call State Machine ---

sealed interface LiveCallState {
    data object Idle : LiveCallState
    data object Connecting : LiveCallState
    data class Active(val call: LiveCallInfo, val muted: Boolean = false, val speaker: Boolean = true) : LiveCallState
    data class Reconnecting(val call: LiveCallInfo) : LiveCallState
    data class Ended(val call: LiveCallInfo?) : LiveCallState
    data class Failed(val message: String, val needsKey: Boolean = false) : LiveCallState
}

sealed interface LiveCallEvent {
    data object StartRequested : LiveCallEvent
    data class CallObserved(val call: LiveCallInfo?) : LiveCallEvent
    data object ToggleMute : LiveCallEvent
    data object ToggleSpeaker : LiveCallEvent
    data object ConnectionLost : LiveCallEvent
    data class EndedByUser(val call: LiveCallInfo?) : LiveCallEvent
    data class ErrorOccurred(val message: String, val needsKey: Boolean = false) : LiveCallEvent
}

object LiveCallReducer {
    fun reduce(state: LiveCallState, event: LiveCallEvent): LiveCallState = when (event) {
        LiveCallEvent.StartRequested -> LiveCallState.Connecting
        is LiveCallEvent.CallObserved -> when {
            event.call != null -> {
                val muted = (state as? LiveCallState.Active)?.muted ?: false
                val speaker = (state as? LiveCallState.Active)?.speaker ?: true
                LiveCallState.Active(event.call, muted = muted, speaker = speaker)
            }
            state is LiveCallState.Active || state is LiveCallState.Reconnecting -> LiveCallState.Ended((state as? LiveCallState.Active)?.call ?: (state as? LiveCallState.Reconnecting)?.call)
            else -> LiveCallState.Idle
        }
        LiveCallEvent.ToggleMute -> if (state is LiveCallState.Active) state.copy(muted = !state.muted) else state
        LiveCallEvent.ToggleSpeaker -> if (state is LiveCallState.Active) state.copy(speaker = !state.speaker) else state
        LiveCallEvent.ConnectionLost -> if (state is LiveCallState.Active) LiveCallState.Reconnecting(state.call) else state
        is LiveCallEvent.EndedByUser -> LiveCallState.Ended(event.call)
        is LiveCallEvent.ErrorOccurred -> LiveCallState.Failed(event.message, event.needsKey)
    }
}

// --- 3. In-Chat Find, Unread Divider & Folder Helpers ---

object ChatSearch {
    /** Returns message IDs matching [query] case-insensitively in transcript order. */
    fun findMatches(messages: List<Message>, query: String): List<String> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return emptyList()
        return messages.filter { !it.hidden && it.text.lowercase().contains(needle) }.map { it.id }
    }

    /** Returns the first message ID after [lastReadMessageId] to anchor an "Unread messages" divider, or null. */
    fun unreadDividerId(messages: List<Message>, lastReadMessageId: String?): String? {
        if (lastReadMessageId.isNullOrBlank() || messages.isEmpty()) return null
        val idx = messages.indexOfFirst { it.id == lastReadMessageId }
        if (idx < 0 || idx >= messages.lastIndex) return null
        return messages.subList(idx + 1, messages.size).firstOrNull { !it.hidden && !it.isUser }?.id
    }

    /** Formats a conversation transcript as clean Markdown for Copy chat Markdown. */
    fun toMarkdown(messages: List<Message>, botName: String?): String = buildString {
        messages.filter { !it.hidden && it.text.isNotBlank() && it.kind != "activity" }.forEach { msg ->
            val who = if (msg.isUser) "You" else (botName ?: "Assistant")
            appendLine("### $who")
            appendLine(msg.text.trim())
            appendLine()
        }
    }.trim()
}

object FolderState {
    /** Counts unread bots inside a folder (used for collapsed folder unread badges). */
    fun unreadCount(bots: List<Bot>, section: String): Int =
        bots.count { !it.hidden && it.section == section && it.unread }

    /** Reorders a list of section names by moving [fromIndex] to [toIndex]. */
    fun reorder(sections: List<String>, fromIndex: Int, toIndex: Int): List<String> {
        if (fromIndex !in sections.indices || toIndex !in sections.indices || fromIndex == toIndex) return sections
        val list = sections.toMutableList()
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        return list
    }
}
