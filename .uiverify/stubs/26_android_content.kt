@file:Suppress("unused", "UNUSED_PARAMETER")
package android.content
open class Context {
    val applicationContext: Context get() = this
    fun getString(id: Int): String = ""
    val contentResolver: ContentResolver get() = ContentResolver()
    fun startActivity(i: Intent) {}
    fun sendBroadcast(intent: Intent) {}
    fun getColor(id: Int): Int = 0
    fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        throw UnsupportedOperationException("stub")
    fun getSystemService(name: String): Any? = null
    val packageName: String get() = "com.abulkhair.wealthlab"
    val filesDir: java.io.File get() = java.io.File("/data/data/com.abulkhair.wealthlab/files")
    val cacheDir: java.io.File get() = java.io.File("/data/data/com.abulkhair.wealthlab/cache")
    companion object {
        const val MODE_PRIVATE = 0
        const val NOTIFICATION_SERVICE = "notification"
        const val ALARM_SERVICE = "alarm"
        const val WIDGET_SERVICE = "appwidget"
    }
}
open class ContextWrapper(base: Context?) : Context()
class ContentResolver {
    fun openInputStream(uri: android.net.Uri): java.io.InputStream? = null
    fun openOutputStream(uri: android.net.Uri): java.io.OutputStream? = null
    fun takePersistableUriPermission(uri: android.net.Uri, flags: Int) {}
}

/** SharedPreferences + its editor (used by the encrypted secret store). */
interface SharedPreferences {
    fun getString(key: String, defValue: String?): String?
    fun getBoolean(key: String, defValue: Boolean): Boolean
    fun getLong(key: String, defValue: Long): Long
    fun getInt(key: String, defValue: Int): Int
    fun contains(key: String): Boolean
    fun edit(): Editor
    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun putLong(key: String, value: Long): Editor
        fun putInt(key: String, value: Int): Editor
        fun remove(key: String): Editor
        fun clear(): Editor
        fun apply()
        fun commit(): Boolean
    }
}


open class ComponentName(val packageName: String, val className: String) {
    constructor(context: Context, klass: Class<*>) : this(context.packageName, klass.name)
}
open class BroadcastReceiver { open fun onReceive(context: Context, intent: Intent) {} }


/**
 * Intent — explicit intents, actions, extras and flags. The app only navigates internally and
 * broadcasts local refresh signals; there is no implicit-component usage anywhere.
 */
open class Intent(val action: String? = null) {
    var data: android.net.Uri? = null
    var type: String? = null
    var flags: Int = 0
    constructor(context: Context, klass: Class<*>) : this(null)
    fun setAction(action: String?): Intent { return this }
    fun addFlags(flags: Int): Intent { this.flags = this.flags or flags; return this }
    fun setFlags(flags: Int): Intent { this.flags = flags; return this }
    fun putExtra(key: String, value: String?) {}
    fun putExtra(key: String, value: Long) {}
    fun putExtra(key: String, value: Int) {}
    fun putExtra(key: String, value: Boolean) {}
    fun getStringExtra(key: String): String? = null
    fun getLongExtra(key: String, defValue: Long): Long = defValue
    fun getIntExtra(key: String, defValue: Int): Int = defValue
    fun getBooleanExtra(key: String, defValue: Boolean): Boolean = defValue
    companion object {
        const val ACTION_SEND = "android.intent.action.SEND"
        const val ACTION_VIEW = "android.intent.action.VIEW"
        const val EXTRA_TEXT = "android.intent.extra.TEXT"
        const val FLAG_GRANT_READ_URI_PERMISSION = 1
        const val FLAG_GRANT_WRITE_URI_PERMISSION = 2
        const val FLAG_ACTIVITY_NEW_TASK = 4
        const val FLAG_ACTIVITY_CLEAR_TOP = 8
        fun createChooser(i: Intent, title: CharSequence?): Intent = i
    }
}
