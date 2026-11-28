@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.documentfile.provider

import android.content.Context
import android.net.Uri
import java.io.File

/** SAF tree access: used for user-chosen backup/export folders (no broad storage permission). */
abstract class DocumentFile {
    abstract val name: String?
    abstract val uri: Uri
    abstract val isDirectory: Boolean
    abstract val isFile: Boolean
    abstract fun exists(): Boolean
    abstract fun createFile(mimeType: String, displayName: String): DocumentFile?
    abstract fun createDirectory(displayName: String): DocumentFile?
    abstract fun listFiles(): Array<DocumentFile>
    abstract fun delete(): Boolean
    abstract fun length(): Long
    abstract fun lastModified(): Long
    companion object {
        @JvmStatic fun fromFile(file: File): DocumentFile? = null
        @JvmStatic fun fromTreeUri(context: Context, treeUri: Uri): DocumentFile? = null
    }
}
