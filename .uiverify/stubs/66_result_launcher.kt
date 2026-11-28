@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.activity.result

import androidx.activity.result.contract.ActivityResultContract

/** Handle returned by rememberLauncherForActivityResult. */
interface ActivityResultLauncher<I> {
    fun launch(input: I)
    fun unregister()
}
interface ActivityResultCaller
class ActivityResultRegistry
