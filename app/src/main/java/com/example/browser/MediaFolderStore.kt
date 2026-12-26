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
    PLUGIN_SYNTH("SYNTH"),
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

data class BrowserPersistedState(
    val selectedRootId: String?,
    val filterName: String,
    val localStackPaths: List<String>,
    val safStack: List<Pair<String, String>>
)

object MediaFolderStore {
    private const val PREFS_NAME = "padforge_media_folders"
    private const val KEY_ROOTS = "saved_roots_json"
    private const val KEY_LAST_ROOT_ID = "last_selected_root_id"
    private const val KEY_LAST_FILTER = "last_browser_filter"
    private const val KEY_LAST_LOCAL_STACK = "last_local_stack_json"
    private const val KEY_LAST_SAF_STACK = "last_saf_stack_json"

    private val AUDIO_EXTS = setOf(
        "wav", "mp3", "ogg", "oga", "flac", "m4a", "aac", "opus",
        "aiff", "aif", "3gp", "amr", "wma", "caf", "mp4", "webm"
    )
    private val MIDI_EXTS = setOf("mid", "midi", "smf", "kar")
    private val ZIP_EXTS = setOf("zip", "koala")

    fun getKitsDir(context: Context): File {
        val dir = File(context.filesDir, "kits")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getExportsDir(context: Context): File {
        val dir = File(context.filesDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getBuiltInRoots(context: Context): List<SavedMediaRoot> {
        val kits = getKitsDir(context)
        val projects = File(context.filesDir, "projects").also { if (!it.exists()) it.mkdirs() }
        val exports = getExportsDir(context)
        return listOf(
            SavedMediaRoot(id = "builtin_kits", label = "Kits", treeUriString = null, localPath = kits.absolutePath),
            SavedMediaRoot(id = "builtin_projects", label = "Projects", treeUriString = null, localPath = projects.absolutePath),
            SavedMediaRoot(id = "builtin_exports", label = "Exports", treeUriString = null, localPath = exports.absolutePath)
        )
    }

    /**
     * User-added folders (Recents) ALWAYS appear FIRST in order of most recent use/addition,
     * followed by built-in directories so manually added kits never get buried or reset.
     */
    fun loadAllRoots(context: Context): List<SavedMediaRoot> {
        val builtIns = getBuiltInRoots(context)
        val userList = loadUserRoots(context)
        return userList + builtIns
    }

    private fun loadUserRoots(context: Context): List<SavedMediaRoot> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ROOTS, null) ?: return emptyList()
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
        return userList
    }

    fun addUserFolderRoot(context: Context, treeUri: Uri): SavedMediaRoot {
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val friendlyName = docId.substringAfterLast(':').substringAfterLast('/').ifEmpty { "Local Folder" }
        val newRoot = SavedMediaRoot(
            id = "saf_${treeUri.toString().hashCode()}",
            label = friendlyName,
            treeUriString = treeUri.toString()
        )
        // Put newly added folder FIRST in Recents!
        val existing = loadUserRoots(context).filter { it.treeUriString != newRoot.treeUriString }
        saveUserRoots(context, listOf(newRoot) + existing)
        // Immediately persist this folder as the active Browser location with ALL files visible
        saveLastBrowserState(
            context = context,
            selectedRootId = newRoot.id,
            filterName = "ALL",
            localStackPaths = emptyList(),
            safStack = emptyList()
        )
        return newRoot
    }

    /**
     * Moves a user-added folder to the front of Recents when opened.
     */
    fun touchUserFolderRoot(context: Context, rootId: String) {
        val userRoots = loadUserRoots(context)
        val target = userRoots.firstOrNull { it.id == rootId } ?: return
        if (userRoots.firstOrNull()?.id == rootId) return
        val rest = userRoots.filterNot { it.id == rootId }
        saveUserRoots(context, listOf(target) + rest)
    }

    fun removeUserFolderRoot(context: Context, rootId: String) {
        val remaining = loadUserRoots(context).filter { it.id != rootId }
        saveUserRoots(context, remaining)
        val state = loadLastBrowserState(context)
        if (state.selectedRootId == rootId) {
            val nextId = remaining.firstOrNull()?.id ?: "builtin_kits"
            saveLastBrowserState(context, nextId, state.filterName, emptyList(), emptyList())
        }
    }

    fun resolveInitialRootId(context: Context, roots: List<SavedMediaRoot>): String {
        val saved = loadLastBrowserState(context).selectedRootId
        if (saved != null && roots.any { it.id == saved }) return saved
        return roots.firstOrNull { it.treeUriString != null }?.id
            ?: roots.firstOrNull()?.id
            ?: "builtin_kits"
    }

    fun saveLastBrowserState(
        context: Context,
        selectedRootId: String,
        filterName: String,
        localStackPaths: List<String>,
        safStack: List<Pair<String, String>>
    ) {
        val localArr = JSONArray().apply { localStackPaths.forEach { put(it) } }
        val safArr = JSONArray().apply {
            safStack.forEach { (docId, name) ->
                put(JSONObject().apply {
                    put("docId", docId)
                    put("name", name)
                })
            }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_ROOT_ID, selectedRootId)
            .putString(KEY_LAST_FILTER, filterName)
            .putString(KEY_LAST_LOCAL_STACK, localArr.toString())
            .putString(KEY_LAST_SAF_STACK, safArr.toString())
            .apply()
    }

    fun loadLastBrowserState(context: Context): BrowserPersistedState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastRoot = prefs.getString(KEY_LAST_ROOT_ID, null)
        val lastFilter = prefs.getString(KEY_LAST_FILTER, "ALL") ?: "ALL"
        val localPaths = mutableListOf<String>()
        try {
            val arr = JSONArray(prefs.getString(KEY_LAST_LOCAL_STACK, "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val p = arr.optString(i)
                if (p.isNotEmpty() && File(p).exists()) localPaths.add(p)
            }
        } catch (_: Throwable) {
        }
        val safStack = mutableListOf<Pair<String, String>>()
        try {
            val arr = JSONArray(prefs.getString(KEY_LAST_SAF_STACK, "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val d = obj.optString("docId")
                val n = obj.optString("name")
                if (d.isNotEmpty()) safStack.add(d to n.ifEmpty { "Folder" })
            }
        } catch (_: Throwable) {
        }
        return BrowserPersistedState(
            selectedRootId = lastRoot,
            filterName = lastFilter,
            localStackPaths = localPaths,
            safStack = safStack
        )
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
