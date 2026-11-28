@file:Suppress("unused", "UNUSED_PARAMETER")
package android.widget

import android.content.Intent
import android.graphics.Bitmap
import android.view.View

/** Home-screen widget rendering: RemoteViews + the setters the provider uses. */
open class RemoteViews(packageName: String, layoutId: Int) {
    fun setTextViewText(viewId: Int, text: CharSequence?): Unit {}
    fun setTextViewTextSize(viewId: Int, units: Int, size: Float): Unit {}
    fun setTextColor(viewId: Int, color: Int): Unit {}
    fun setOnClickPendingIntent(viewId: Int, pendingIntent: Any?): Unit {}
    fun setImageViewResource(viewId: Int, srcId: Int): Unit {}
    fun setImageViewBitmap(viewId: Int, bitmap: Any?): Unit {}
    fun setInt(viewId: Int, methodName: String, value: Int): Unit {}
    fun setProgressBar(viewId: Int, max: Int, progress: Int, indeterminate: Boolean): Unit {}
    fun setViewVisibility(viewId: Int, visibility: Int): Unit {}
    fun removeAllViews(viewId: Int): Unit {}
    fun addView(viewId: Int, child: RemoteViews) {}
}
open class TextView(context: android.content.Context) : View(context) { var text: CharSequence? = null }
open class Button(context: android.content.Context) : View(context)
