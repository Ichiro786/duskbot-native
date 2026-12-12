package bot.dusk.nativeapp.data

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import bot.dusk.nativeapp.protocol.NoticeLayout
import bot.dusk.nativeapp.protocol.NoticeText
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import bot.dusk.nativeapp.BuildConfig
import bot.dusk.nativeapp.DuskApp
import bot.dusk.nativeapp.MainActivity
import bot.dusk.nativeapp.R
import bot.dusk.nativeapp.protocol.NotificationRoute
import bot.dusk.nativeapp.protocol.PushPayload
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Pushes through FCM, opt-in per build: a build made with its Firebase app's public identifiers (BuildConfig.FCM_*)
 * gets a token and registers it with the workspace (PUT /api/mobile/push, drawing its own notifications); a build
 * without them never starts Firebase, and notices keep coming from the live event stream while the app runs.
 */
object Push {
    val configured: Boolean
        get() = BuildConfig.FCM_APP_ID.isNotBlank() && BuildConfig.FCM_API_KEY.isNotBlank() &&
            BuildConfig.FCM_PROJECT_ID.isNotBlank() && BuildConfig.FCM_SENDER_ID.isNotBlank()

    private val _token = MutableStateFlow<String?>(null)
    /** The current token once asked for; a refreshed one replaces it, and the workspace is told again. */
    val token: StateFlow<String?> = _token

    @Synchronized
    private fun app(context: Context): FirebaseApp? {
        if (!configured) return null
        return FirebaseApp.getApps(context).firstOrNull() ?: runCatching {
            FirebaseApp.initializeApp(
                context.applicationContext,
                FirebaseOptions.Builder()
                    .setApplicationId(BuildConfig.FCM_APP_ID)
                    .setApiKey(BuildConfig.FCM_API_KEY)
                    .setProjectId(BuildConfig.FCM_PROJECT_ID)
                    .setGcmSenderId(BuildConfig.FCM_SENDER_ID)
                    .build(),
            )
        }.getOrNull()
    }

    /** Asks Firebase for this phone's token; null when push isn't built in or Play services can't give one. */
    suspend fun fetchToken(context: Context): String? {
        app(context) ?: return null
        val fetched = runCatching {
            suspendCancellableCoroutine { done ->
                FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                    done.resume(if (task.isSuccessful) task.result else null)
                }
            }
        }.getOrNull()
        if (fetched != null) _token.value = fetched
        return fetched
    }

    internal fun tokenChanged(token: String) { _token.value = token }

    private const val ID = 1

    /** Draws a push the way the in-app notices are drawn, one per conversation, so either replaces the other. */
    fun show(context: Context, push: PushPayload) {
        val manager = NotificationManagerCompat.from(context)
        val prefix = push.environmentId?.let { "$it:" }.orEmpty()
        val tag = prefix + push.threadId
        if (push.isRead) { runCatching { manager.cancel(tag, ID) }; return }
        if (ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val target = Uri.parse(NotificationRoute.buildOpenUri(push.botId.ifBlank { null }, push.groupId, push.threadId, push.environmentId))
        val open = PendingIntent.getActivity(
            context, push.threadId.hashCode(),
            Intent(Intent.ACTION_VIEW, target, context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val roomName = NoticeRules.roomName(push.groupId)
        val layout = NoticeText.layout(push.kind, push.botName, roomName, null, "")
        if (!NoticeRules.allows(push.botId.ifBlank { null }, push.kind, layout.mentionsYou)) return
        // The preview itself is sealed to the phone's key and not read here, so the line says what happened.
        val line = if (layout.mentionsYou) "Mentioned you" else push.line
        val built = messaging(context, layout.copy(text = line), null)
            .setGroup(prefix + NotificationRoute.stackKey(push.botId.ifBlank { null }, push.groupId))
            .apply { push.badge?.let { setNumber(it) } }
            .setContentIntent(open)
            .build()
        runCatching { manager.notify(tag, ID, built) }
    }

    /**
     * A notification in Android's conversation style: the bot as the sender (with its avatar), the room as the
     * conversation title in a group, and the clean preview as the message, so names never run into the text.
     */
    fun messaging(context: Context, layout: NoticeLayout, avatar: android.graphics.Bitmap?): NotificationCompat.Builder {
        val me = androidx.core.app.Person.Builder().setName("You").build()
        val sender = androidx.core.app.Person.Builder().setName(layout.sender)
            .apply { if (avatar != null) setIcon(androidx.core.graphics.drawable.IconCompat.createWithBitmap(avatar)) }.build()
        val style = NotificationCompat.MessagingStyle(me)
        style.setGroupConversation(layout.conversation != null)
        if (layout.conversation != null) style.setConversationTitle(layout.conversation)
        style.addMessage(NotificationCompat.MessagingStyle.Message(layout.text, System.currentTimeMillis(), sender))
        return NotificationCompat.Builder(context, DuskApp.CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(layout.conversation?.let { "${layout.sender} · $it" } ?: layout.sender)
            .setContentText(layout.text)
            .setStyle(style)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .apply { if (avatar != null) setLargeIcon(avatar) }
            .setAutoCancel(true)
    }

    /** The in-app notice's slot for a conversation, shared with pushes. */
    fun notify(context: Context, threadId: String?, fallbackId: Int, notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = NotificationManagerCompat.from(context)
        runCatching { if (threadId != null) manager.notify(threadId, ID, notification) else manager.notify(fallbackId, notification) }
    }
}

/** Receives the workspace's data-only pushes; only drawn while the app isn't on screen. */
class DuskPushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) = Push.tokenChanged(token)

    override fun onMessageReceived(message: RemoteMessage) {
        PushPayload.from(message.data)?.let { Push.show(applicationContext, it) }
    }
}
