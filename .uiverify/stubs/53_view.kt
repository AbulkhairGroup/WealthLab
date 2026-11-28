@file:Suppress("unused", "UNUSED_PARAMETER")
package android.view

import android.content.Context

open class View(val context: Context) {
    companion object {
        const val VISIBLE = 0
        const val INVISIBLE = 4
        const val GONE = 8
    }
    var visibility: Int = VISIBLE
    fun setOnClickListener(l: ((View) -> Unit)?) {}
}
open class ViewGroup(context: Context) : View(context)
