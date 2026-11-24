package com.vibes.notably.data

import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Point
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import com.vibes.notably.R
import java.io.File
import java.io.FileNotFoundException

/**
 * Exposes `filesDir/scanned_photos` through Android's Storage Access Framework (SAF) so the
 * device's built-in Files app / file explorer can browse, inspect, share, or delete cached
 * scanned JPEGs from private app storage without requiring root.
 */
class NotablyCacheDocumentsProvider : DocumentsProvider() {

  private fun cacheDir(): File {
    val ctx = context ?: throw IllegalStateException("Context unavailable")
    return File(ctx.filesDir, SCANNED_PHOTOS_DIR_NAME).apply {
      if (!exists()) mkdirs()
    }
  }

  private fun authority(): String = "${context!!.packageName}.documents"

  override fun onCreate(): Boolean = true

  override fun queryRoots(projection: Array<out String>?): Cursor {
    val result = MatrixCursor(projection ?: DEFAULT_ROOT_PROJECTION)
    val dir = cacheDir()
    val row = result.newRow()
    row.add(Root.COLUMN_ROOT_ID, ROOT_ID)
    row.add(Root.COLUMN_DOCUMENT_ID, ROOT_DOC_ID)
    row.add(Root.COLUMN_TITLE, "Notably Photo Cache")
    row.add(Root.COLUMN_SUMMARY, "Cached scanned photos (${dir.listFiles()?.count { it.isFile } ?: 0})")
    row.add(Root.COLUMN_FLAGS, Root.FLAG_LOCAL_ONLY or Root.FLAG_SUPPORTS_RECENTS)
    row.add(Root.COLUMN_MIME_TYPES, "image/*")
    row.add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
    row.add(Root.COLUMN_AVAILABLE_BYTES, dir.usableSpace)
    return result
  }

  override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
    val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
    includeFile(result, documentId, getFileForDocId(documentId))
    return result
  }

  override fun queryChildDocuments(
    parentDocumentId: String,
    projection: Array<out String>?,
    sortOrder: String?,
  ): Cursor {
    if (parentDocumentId != ROOT_DOC_ID) {
      throw FileNotFoundException("Not a directory: $parentDocumentId")
    }
    val dir = cacheDir()
    val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
    val files = dir.listFiles()
      ?.filter { it.isFile }
      ?.sortedByDescending { it.lastModified() }
      .orEmpty()
    for (file in files) {
      includeFile(result, file.name, file)
    }
    context?.contentResolver?.let { resolver ->
      result.setNotificationUri(
        resolver,
        DocumentsContract.buildChildDocumentsUri(authority(), ROOT_DOC_ID),
      )
    }
    return result
  }

  override fun isChildDocument(parentDocumentId: String?, documentId: String?): Boolean {
    if (parentDocumentId != ROOT_DOC_ID || documentId.isNullOrBlank()) return false
    return runCatching { getFileForDocId(documentId).isFile }.getOrDefault(false)
  }

  override fun getDocumentType(documentId: String): String {
    if (documentId == ROOT_DOC_ID) return Document.MIME_TYPE_DIR
    return mimeTypeForFile(getFileForDocId(documentId))
  }

  override fun openDocument(
    documentId: String,
    mode: String,
    signal: CancellationSignal?,
  ): ParcelFileDescriptor {
    if (mode.contains('w', ignoreCase = true) || mode.contains('t', ignoreCase = true)) {
      throw FileNotFoundException("Write mode is not supported for cached photos")
    }
    val file = getFileForDocId(documentId)
    if (!file.isFile) {
      throw FileNotFoundException("Document is not a file: $documentId")
    }
    return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
  }

  override fun openDocumentThumbnail(
    documentId: String,
    sizeHint: Point?,
    signal: CancellationSignal?,
  ): AssetFileDescriptor {
    val file = getFileForDocId(documentId)
    if (!file.isFile) {
      throw FileNotFoundException("No thumbnail for directory: $documentId")
    }
    val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    return AssetFileDescriptor(pfd, 0L, file.length())
  }

  override fun deleteDocument(documentId: String) {
    if (documentId == ROOT_DOC_ID) {
      throw FileNotFoundException("Cannot delete root cache folder")
    }
    val file = getFileForDocId(documentId)
    if (!file.delete()) {
      throw FileNotFoundException("Failed to delete $documentId")
    }
    context?.let { ctx ->
      ctx.contentResolver.notifyChange(
        DocumentsContract.buildChildDocumentsUri(authority(), ROOT_DOC_ID),
        null,
      )
      NotablyRepository.getInstance(ctx).refreshCacheStats()
    }
  }

  private fun getFileForDocId(docId: String): File {
    val base = cacheDir().canonicalFile
    if (docId == ROOT_DOC_ID) return base
    val candidate = File(base, docId).canonicalFile
    if (candidate.parentFile != base) {
      throw FileNotFoundException("Invalid document path: $docId")
    }
    if (!candidate.exists()) {
      throw FileNotFoundException("Document does not exist: $docId")
    }
    return candidate
  }

  private fun includeFile(result: MatrixCursor, docId: String, file: File) {
    val row = result.newRow()
    val isDir = docId == ROOT_DOC_ID || file.isDirectory
    val mimeType = if (isDir) Document.MIME_TYPE_DIR else mimeTypeForFile(file)
    val flags = if (isDir) {
      0
    } else {
      Document.FLAG_SUPPORTS_THUMBNAIL or Document.FLAG_SUPPORTS_DELETE
    }
    row.add(Document.COLUMN_DOCUMENT_ID, docId)
    row.add(Document.COLUMN_DISPLAY_NAME, if (isDir) SCANNED_PHOTOS_DIR_NAME else file.name)
    row.add(Document.COLUMN_SIZE, if (isDir) null else file.length())
    row.add(Document.COLUMN_MIME_TYPE, mimeType)
    row.add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
    row.add(Document.COLUMN_FLAGS, flags)
  }

  private fun mimeTypeForFile(file: File): String {
    return when (file.extension.lowercase()) {
      "jpg", "jpeg" -> "image/jpeg"
      "png" -> "image/png"
      "webp" -> "image/webp"
      else -> "application/octet-stream"
    }
  }

  companion object {
    const val SCANNED_PHOTOS_DIR_NAME = "scanned_photos"
    const val ROOT_ID = "scanned_photos"
    const val ROOT_DOC_ID = "scanned_photos_dir"

    private val DEFAULT_ROOT_PROJECTION = arrayOf(
      Root.COLUMN_ROOT_ID,
      Root.COLUMN_MIME_TYPES,
      Root.COLUMN_FLAGS,
      Root.COLUMN_ICON,
      Root.COLUMN_TITLE,
      Root.COLUMN_SUMMARY,
      Root.COLUMN_DOCUMENT_ID,
      Root.COLUMN_AVAILABLE_BYTES,
    )

    private val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
      Document.COLUMN_DOCUMENT_ID,
      Document.COLUMN_MIME_TYPE,
      Document.COLUMN_DISPLAY_NAME,
      Document.COLUMN_LAST_MODIFIED,
      Document.COLUMN_FLAGS,
      Document.COLUMN_SIZE,
    )
  }
}
