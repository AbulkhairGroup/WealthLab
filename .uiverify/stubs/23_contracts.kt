@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.activity.result.contract

import android.net.Uri

/** SAF/file contracts the backup + export screens launch. */
object ActivityResultContracts {
    class OpenDocument : ActivityResultContract<Array<String>, Uri?>()
    class OpenDocumentTree : ActivityResultContract<Uri?, Uri?>()
    class CreateDocument(val mimeType: String = "*/*") : ActivityResultContract<String, Uri?>()
    class GetContent : ActivityResultContract<String, Uri?>()
    class TakePicture : ActivityResultContract<Any?, Any?>()
    class RequestPermission : ActivityResultContract<String, Boolean>()
    class StartActivityForResult : ActivityResultContract<android.content.Intent, Any?>()
}
