@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.activity.result.contract

import android.content.Context
import android.content.Intent

/** Base contract every ActivityResultContracts.* subclass extends. */
open class ActivityResultContract<I, O> {
    open fun createIntent(context: Context, input: I): Intent = Intent()
    open fun parseResult(resultCode: Int, intent: Intent?): O = throw UnsupportedOperationException("stub")
}
