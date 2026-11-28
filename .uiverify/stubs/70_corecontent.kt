@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.core.content

import android.content.Context
import java.io.File

/** ContextCompat: permission checks + app-private files without deprecated APIs. */
object ContextCompat {
    @JvmStatic fun checkSelfPermission(context: Context, permission: String): Int = 0
    @JvmStatic fun getColor(context: Context, id: Int): Int = 0
    @JvmStatic fun getFilesDir(context: Context): File = context.filesDir
    @JvmStatic fun getExternalFilesDir(context: Context, type: String?): File? = null
    @JvmStatic fun startForegroundService(context: Context, intent: android.content.Intent) {}
}
object FileProvider {
    @JvmStatic fun getUriForFile(context: Context, authority: String, file: File): android.net.Uri = android.net.Uri()
}
