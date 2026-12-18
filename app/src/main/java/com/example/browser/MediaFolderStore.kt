package com.example.browser

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class BrowserFileType(val badge: String) {
    FOLDER("DIR"),
    AUDIO("AUD"),
    MIDI("MID"),
    KIT_ZIP("KIT"),
    PROJECT_JSON("PRJ"),
    OTHER("FILE")
}

data class SavedMediaRoot(
    val id: String,
    val label: String,
    val treeUriString: String?, // null = built-in app directory
    val localPath: String? = null
)

data class BrowserEntry(
    val name: String,
    val fileType: BrowserFileType,
    val extensionLabel: String,
    val sizeBytes: Long,
    val mimeType: String,
    val uri: Uri?,
    val localFile: File?,
    val documentId: String? = null,
    val treeUri: Uri? = null
)

object MediaFolderStore {
    private const val PREFS_NAME = "padforge_media_folders"
    private const val KEY_ROOTS = "saved_roots_json"

    private val AUDIO_EXTS = setOf(
        "wav", "mp3", "ogg", "oga", "flac", "m4a", "aac", "opus",
        "aiff", "aif", "3gp", "amr", "wma", "caf", "mp4", "webm"
    )
    private val MIDI_EXTS = setOf("mid", "midi", "smf", "kar")
    private val ZIP_EXTS = setOf("zip", "koala")

    fun getExportsDir(context: Context): File {
        val dir = File(context.filesDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getBuiltInRoots(context: Context): List<SavedMediaRoot> {
        val exports = getExportsDir(context)
        val projects = File(context.filesDir, "projects").also { if (!it.exists()) it.mkdirs() }
        return listOf(
            SavedMediaRoot(id = "builtin_exports", label = "Exports", treeUriString = null, localPath = exports.absolutePath),
            SavedMediaRoot(id = "builtin_projects", label = "Projects", treeUriString = null, localPath = projects.absolutePath)
        )
    }

    fun loadAllRoots(context: Context): List<SavedMediaRoot> {
        val builtIns = getBuiltInRoots(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ROOTS, null) ?: return builtIns
        val userList = mutableListOf<SavedMediaRoot>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val label = obj.optString("label")
                val treeUri = obj.optString("treeUri")
                if (id.isNotEmpty() && treeUri.isNotEmpty()) {
                    userList.add(SavedMediaRoot(id = id, label = label.ifEmpty { "Folder" }, treeUriString = treeUri))
                }
            }
        } catch (_: Throwable) {
        }
        return builtIns + userList
    }

    fun addUserFolderRoot(context: Context, treeUri: Uri): SavedMediaRoot {
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val friendlyName = docId.substringAfterLast(':').substringAfterLast('/').ifEmpty { "Local Folder" }
        val newRoot = SavedMediaRoot(
            id = "saf_${treeUri.toString().hashCode()}",
            label = friendlyName,
            treeUriString = treeUri.toString()
        )
        val existing = loadAllRoots(context).filter { it.treeUriString != null && it.treeUriString != newRoot.treeUriString }
        saveUserRoots(context, existing + newRoot)
        return newRoot
    }

    fun removeUserFolderRoot(context: Context, rootId: String) {
        val remaining = loadAllRoots(context).filter { it.treeUriString != null && it.id != rootId }
        saveUserRoots(context, remaining)
    }

    private fun saveUserRoots(context: Context, userRoots: List<SavedMediaRoot>) {
        val arr = JSONArray()
        userRoots.forEach { r ->
            if (r.treeUriString != null) {
                arr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("label", r.label)
                        put("treeUri", r.treeUriString)
                    }
                )
            }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ROOTS, arr.toString())
            .apply()
    }

    fun classifyFile(name: String, mimeType: String, isDirectory: Boolean): Pair<BrowserFileType, String> {
        if (isDirectory || mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
            return BrowserFileType.FOLDER to "DIR"
        }
        val ext = name.substringAfterLast('.', "").lowercase()
        val extLabel = ext.uppercase().ifEmpty { "FILE" }
        return when {
            ext in MIDI_EXTS || mimeType.contains("midi") -> BrowserFileType.MIDI to (if (ext.isEmpty()) "MID" else extLabel)
            ext in AUDIO_EXTS || mimeType.startsWith("audio/") -> BrowserFileType.AUDIO to (if (ext.isEmpty()) "AUD" else extLabel)
            ext in ZIP_EXTS || mimeType == "application/zip" -> BrowserFileType.KIT_ZIP to extLabel
            ext == "json" -> BrowserFileType.PROJECT_JSON to "JSON"
            else -> BrowserFileType.OTHER to extLabel
        }
    }

    suspend fun listLocalFolder(dir: File): List<BrowserEntry> = withContext(Dispatchers.IO) {
        if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
        val children = dir.listFiles() ?: return@withContext emptyList()
        children
            .filter { !it.name.startsWith(".") }
            .map { file ->
                val (type, extLabel) = classifyFile(file.name, "", file.isDirectory)
                BrowserEntry(
                    name = file.name,
                    fileType = type,
                    extensionLabel = extLabel,
                    sizeBytes = if (file.isFile) file.length() else 0L,
                    mimeType = "",
                    uri = Uri.fromFile(file),
                    localFile = file
                )
            }
            .sortedWith(compareBy<BrowserEntry> { it.fileType != BrowserFileType.FOLDER }.thenBy { it.name.lowercase() })
    }

    suspend fun listSafTreeFolder(
        context: Context,
        treeUri: Uri,
        parentDocId: String? = null
    ): List<BrowserEntry> = withContext(Dispatchers.IO) {
        val docId = parentDocId ?: DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )
        val out = mutableListOf<BrowserEntry>()
        try {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                while (cursor.moveToNext()) {
                    val childId = if (idCol >= 0) cursor.getString(idCol) else continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "file" else "file"
                    if (name.startsWith(".")) continue
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "" else ""
                    val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    val (type, extLabel) = classifyFile(name, mime, isDir)
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    out.add(
                        BrowserEntry(
                            name = name,
                            fileType = type,
                            extensionLabel = extLabel,
                            sizeBytes = size,
                            mimeType = mime,
                            uri = docUri,
                            localFile = null,
                            documentId = childId,
                            treeUri = treeUri
                        )
                    )
                }
            }
        } catch (_: Throwable) {
        }
        out.sortedWith(compareBy<BrowserEntry> { it.fileType != BrowserFileType.FOLDER }.thenBy { it.name.lowercase() })
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        return when {
            bytes < 1024 -> "${bytes}B"
            bytes < 1024 * 1024 -> "${bytes / 1024}KB"
            else -> "%.1fMB".format(bytes / (1024f * 1024f))
        }
    }
}
