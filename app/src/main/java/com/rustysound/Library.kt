package com.rustysound

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

data class Song(val uri: String, val title: String)
data class Album(val name: String, val songs: List<Song>)

private val extensions = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus")

/** Seçilen klasörü ve alt klasörlerini tarar; müzik içeren her klasör bir albümdür. */
fun scan(context: Context, tree: Uri): List<Album> {
    val albums = mutableListOf<Album>()
    fun walk(id: String, name: String) {
        val songs = mutableListOf<Song>()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        context.contentResolver.query(children, columns, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val childId = c.getString(0)
                val file = c.getString(1) ?: continue
                if (c.getString(2) == Document.MIME_TYPE_DIR) walk(childId, file)
                else if (file.substringAfterLast('.').lowercase() in extensions) {
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, childId)
                    songs += Song(uri.toString(), file.substringBeforeLast('.'))
                }
            }
        }
        if (songs.isNotEmpty()) albums += Album(name, songs.sortedBy { it.title.lowercase() })
    }
    val root = DocumentsContract.getTreeDocumentId(tree)
    walk(root, root.substringAfterLast(':').substringAfterLast('/').ifEmpty { "Müzik" })
    return albums.sortedBy { it.name.lowercase() }
}
