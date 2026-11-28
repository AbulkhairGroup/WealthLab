@file:Suppress("unused", "UNUSED_PARAMETER")
package android.content.pm

open class PackageManager {
    companion object {
        const val PERMISSION_GRANTED = 0
        const val PERMISSION_DENIED = -1
        const val GET_META_DATA = 128
    }
    fun checkPermission(permission: String, packageName: String): Int = PERMISSION_GRANTED
    fun getPackageInfo(packageName: String, flags: Int): PackageInfo = PackageInfo()
    fun getApplicationLabel(info: Any): CharSequence = ""
}
class PackageInfo { var versionName: String? = null; var versionCode: Int = 0 }
