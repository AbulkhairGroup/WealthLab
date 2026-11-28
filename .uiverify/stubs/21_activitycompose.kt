@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.activity.compose

fun androidx.activity.ComponentActivity.setContent(content: () -> Unit) {}

interface ActivityResultLauncher<I> { fun launch(input: I) }
interface ActivityResultContract<I, O>
fun <I, O> rememberLauncherForActivityResult(contract: ActivityResultContract<I, O>, onResult: (O) -> Unit): ActivityResultLauncher<I> = throw UnsupportedOperationException()
