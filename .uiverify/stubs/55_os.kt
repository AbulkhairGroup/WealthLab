@file:Suppress("unused")
package android.os

/** Build.VERSION.SDK_INT drives the app's API-level branches (exact alarms, notifications). */
object Build {
    /** API levels the app compares against (Build.VERSION_CODES.*). */
    object VERSION_CODES {
        const val LOLLIPOP = 21
        const val M = 23
        const val N = 24
        const val O = 26
        const val P = 28
        const val Q = 29
        const val R = 30
        const val S = 31
        const val S_V2 = 32
        const val TIRAMISU = 33
        const val UPSIDE_DOWN_CAKE = 34
    }
    object VERSION {
        const val SDK_INT: Int = 34
        const val CODENAME: String = "REL"
    }
    const val MANUFACTURER: String = "stub"
    const val MODEL: String = "stub"
    const val BRAND: String = "stub"
}
