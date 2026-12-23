package com.akash.agni.backup

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.InputStream
import java.io.OutputStream

/** A folder picked with the system's folder picker, through the Storage Access Framework. */
class SafFolder(private val resolver: ContentResolver, private val tree: Uri) : BackupFolder {

    private fun uri(id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)

    private val rootId get() = DocumentsContract.getTreeDocumentId(tree)

    private fun query(uri: Uri): List<BackupFolder.Entry> {
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_FLAGS)
        return checkNotNull(resolver.query(uri, columns, null, null, null)).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(BackupFolder.Entry(c.getString(0), c.getString(1).orEmpty(), c.getInt(2) and Document.FLAG_SUPPORTS_RENAME != 0))
                }
            }
        }
    }

    /** The folder's own name, for the card. */
    fun name(): String? = runCatching { query(uri(rootId)).firstOrNull()?.name }.getOrNull()

    override fun files(): List<BackupFolder.Entry> = try {
        // A deleted folder can list as empty, so ask for the folder itself first.
        check(query(uri(rootId)).isNotEmpty())
        query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, rootId))
    } catch (e: Exception) {
        // Revoked permission, removed card, deleted folder: each provider fails in its own way.
        throw FolderGone(e)
    }

    override fun create(name: String, mime: String): BackupFolder.Entry {
        val created = checkNotNull(DocumentsContract.createDocument(resolver, uri(rootId), mime, name))
        return query(created).first()
    }

    override fun write(entry: BackupFolder.Entry): OutputStream =
        checkNotNull(resolver.openOutputStream(uri(entry.id), "wt"))

    override fun read(entry: BackupFolder.Entry): InputStream = checkNotNull(resolver.openInputStream(uri(entry.id)))

    override fun rename(entry: BackupFolder.Entry, name: String): BackupFolder.Entry? = runCatching {
        DocumentsContract.renameDocument(resolver, uri(entry.id), name)?.let { query(it).first() }
    }.getOrNull()

    override fun delete(entry: BackupFolder.Entry) {
        DocumentsContract.deleteDocument(resolver, uri(entry.id))
    }
}
