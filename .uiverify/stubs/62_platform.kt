@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.ui.platform

import android.content.Context

/** LocalContext lets a screen share/export through the platform without a hard dependency. */
val LocalContext: androidx.compose.runtime.ProvidableCompositionLocal<Context> =
    androidx.compose.runtime.staticCompositionLocalOf { throw UnsupportedOperationException("stub") }
