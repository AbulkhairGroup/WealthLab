@file:Suppress("unused")
package android.net
class Uri { val scheme: String? get() = null; val host: String? get() = null; val path: String? get() = null; val lastPathSegment: String? get() = null
    companion object {
        fun parse(s: String): Uri = Uri()
        fun fromFile(file: java.io.File): Uri = Uri()
    } }
