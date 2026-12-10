package bot.dusk.nativeapp.data

import android.Manifest
import android.app.PendingIntent
import android.content.Context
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
        if (push.isRead) { runCatching { manager.cancel(push.threadId, ID) }; return }
        if (ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val target = Uri.parse(NotificationRoute.buildOpenUri(push.botId.ifBlank { null }, push.groupId, push.threadId))
        val open = PendingIntent.getActivity(
            context, push.threadId.hashCode(),
            Intent(Intent.ACTION_VIEW, target, context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val built = NotificationCompat.Builder(context, DuskApp.CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(push.botName)
            .setContentText(push.line)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setGroup(NotificationRoute.stackKey(push.botId.ifBlank { null }, push.groupId))
            .apply { push.badge?.let { setNumber(it) } }
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(push.threadId, ID, built) }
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
