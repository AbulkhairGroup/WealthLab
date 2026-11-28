@file:Suppress("unused")
package android

/** Manifest.permission constants the app checks. */
object Manifest {
    object permission {
        const val POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"
        const val SCHEDULE_EXACT_ALARM = "android.permission.SCHEDULE_EXACT_ALARM"
        const val USE_EXACT_ALARM = "android.permission.USE_EXACT_ALARM"
        const val RECEIVE_BOOT_COMPLETED = "android.permission.RECEIVE_BOOT_COMPLETED"
        const val INTERNET = "android.permission.INTERNET"
    }
}
