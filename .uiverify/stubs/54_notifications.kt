@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.core.app

import android.app.PendingIntent
import android.content.Context

/** NotificationCompat: local reminders only — no FCM, no push. */
class NotificationCompat {
    class Builder(context: Context, channelId: String) {
        fun setSmallIcon(icon: Int): Builder = this
        fun setContentTitle(title: CharSequence?): Builder = this
        fun setContentText(text: CharSequence?): Builder = this
        fun setStyle(style: Any?): Builder = this
        fun setContentIntent(intent: PendingIntent?): Builder = this
        fun setAutoCancel(autoCancel: Boolean): Builder = this
        fun setPriority(priority: Int): Builder = this
        fun setWhen(timestamp: Long): Builder = this
        fun addAction(icon: Int, title: CharSequence?, intent: PendingIntent?): Builder = this
        fun build(): android.app.Notification = throw UnsupportedOperationException("stub")
    }
    class BigTextStyle {
        fun bigText(text: CharSequence?): BigTextStyle = this
    }
    companion object {
        const val PRIORITY_HIGH = 1
        const val PRIORITY_DEFAULT = 0
        const val PRIORITY_LOW = -1
        @JvmStatic fun from(context: Context): Any = Any()
    }
}
object NotificationManagerCompat {
    @JvmStatic fun from(context: Context): NotificationManagerCompat = NotificationManagerCompat
    fun notify(id: Int, notification: Any) {}
    fun cancel(id: Int) {}
    fun areNotificationsEnabled(): Boolean = true
}
