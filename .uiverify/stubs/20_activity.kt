@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.activity

import android.os.Bundle

open class ComponentActivity : android.content.Context() {
    open fun onCreate(savedInstanceState: Bundle?) {}
    open fun onNewIntent(intent: android.content.Intent) {}
    open fun onResume() {}
    val intent: android.content.Intent get() = android.content.Intent()
}
fun ComponentActivity.enableEdgeToEdge() {}
