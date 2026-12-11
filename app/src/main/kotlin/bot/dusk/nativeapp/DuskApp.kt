package bot.dusk.nativeapp

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class DuskApp : Application() {
    override fun onCreate() {
        super.onCreate()
        bot.dusk.nativeapp.ui.theme.BotTints.load(this)
        bot.dusk.nativeapp.data.NoticeRules.load(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Replies, room mentions, approvals, and requests from your bots"
                },
            )
            // Keep legacy channel registered for users who customized it in system settings.
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_BOTS, "Bot activity", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "A bot finished, asked you something or needs approval"
                },
            )
        }
    }

    companion object {
        const val CHANNEL_MESSAGES = "messages"
        const val CHANNEL_BOTS = "bots"
    }
}
