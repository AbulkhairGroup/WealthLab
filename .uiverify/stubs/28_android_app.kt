@file:Suppress("unused", "UNUSED_PARAMETER")
package android.app
open class Application : android.content.Context() {
    open fun onCreate() {}
    open fun onTerminate() {}
    open fun onLowMemory() {}
}
class Notification(private val tag: String? = null, private val id: Int = 0)

open class NotificationChannel(val id: String, val name: CharSequence?, val importance: Int) {
    var description: String = ""
    var enableVibration: Boolean = true
    var setShowBadge: Boolean = true
}
open class NotificationManager {
    companion object {
        const val IMPORTANCE_NONE = 0
        const val IMPORTANCE_MIN = 1
        const val IMPORTANCE_LOW = 2
        const val IMPORTANCE_DEFAULT = 3
        const val IMPORTANCE_HIGH = 4
    }
    fun createNotificationChannel(channel: NotificationChannel) {}
    fun notify(id: Int, notification: Notification) {}
    fun cancel(id: Int) {}
}
class PendingIntent {
    companion object {
        const val FLAG_IMMUTABLE = 67108864
        const val FLAG_UPDATE_CURRENT = 134217728
        const val FLAG_CANCEL_CURRENT = 268435456
        @JvmStatic fun getActivity(context: android.content.Context, requestCode: Int, intent: android.content.Intent, flags: Int): PendingIntent = PendingIntent()
        @JvmStatic fun getBroadcast(context: android.content.Context, requestCode: Int, intent: android.content.Intent, flags: Int): PendingIntent = PendingIntent()
        @JvmStatic fun getService(context: android.content.Context, requestCode: Int, intent: android.content.Intent, flags: Int): PendingIntent = PendingIntent()
    }
}
