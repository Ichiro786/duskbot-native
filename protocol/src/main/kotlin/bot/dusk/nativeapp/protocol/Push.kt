package bot.dusk.nativeapp.protocol

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * A data-only FCM push from the workspace (server/mobile/push.ts fcmMessage, for an app that draws its own): who
 * wrote, in which conversation, never what was said. `read` takes a conversation's notification away.
 */
data class PushPayload(
    val kind: String,
    val id: String,
    val botId: String,
    val botName: String,
    val threadId: String,
    val groupId: String?,
    val requestId: String?,
    val badge: Int?,
    val environmentId: String? = null,
) {
    val isRead get() = kind == READ

    /** The line the notification shows: an ask reads as one, everything else as a message. */
    val line: String get() = when {
        requestId != null || kind == "approval" || kind == "question" -> "Needs your answer"
        kind == "done" || kind == "turn.done" -> "Finished"
        else -> "New message"
    }

    companion object {
        const val READ = "read"

        fun from(data: Map<String, String>): PushPayload? {
            if (data["dusk"] != "1") return null
            val kind = data["kind"] ?: return null
            val threadId = data["threadId"]?.takeIf { it.isNotBlank() } ?: return null
            return PushPayload(
                kind = kind,
                id = data["id"].orEmpty(),
                botId = data["botId"].orEmpty(),
                botName = data["botName"]?.takeIf { it.isNotBlank() } ?: "dusk bot",
                threadId = threadId,
                groupId = data["groupId"]?.takeIf { it.isNotBlank() },
                requestId = data["requestId"]?.takeIf { it.isNotBlank() },
                badge = data["badge"]?.toIntOrNull(),
                environmentId = data["environmentId"]?.takeIf { it.isNotBlank() },
            )
        }
    }
}

/** PUT /api/mobile/push: this phone's FCM token, drawing its own notifications. Answers whether the workspace can send. */
suspend fun WorkspaceClient.registerPush(token: String): Boolean =
    (request("PUT", "/api/mobile/push", buildJsonObject { put("service", "fcm"); put("token", token); put("draws", true) })
        as? kotlinx.serialization.json.JsonObject)?.bool("delivering") == true

/** DELETE /api/mobile/push: no more pushes to this phone. */
suspend fun WorkspaceClient.unregisterPush() { request("DELETE", "/api/mobile/push") }
