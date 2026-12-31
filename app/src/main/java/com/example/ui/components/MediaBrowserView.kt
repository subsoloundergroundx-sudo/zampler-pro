package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.browser.BrowserEntry
import com.example.browser.BrowserFileType
import com.example.browser.MediaFolderStore
import com.example.browser.BrowserFavoritesStore
import com.example.browser.SampleInfoAnalyzer
import com.example.browser.SavedMediaRoot
import com.example.browser.SampleBadgeInfo
import com.example.ui.theme.LocalPadForgeVisuals

enum class BrowserFilter(val label: String) {
    ALL("ALL"),
    FAV("FAV"),
    AUDIO("AUDIO"),
    MIDI("MIDI"),
    KITS("KITS"),
    SYNTHS("SYNTH")
}

@Composable
fun MediaBrowserView(
    roots: List<SavedMediaRoot>,
    selectedRootId: String,
    breadcrumbLabel: String,
    canNavigateUp: Boolean,
    entries: List<BrowserEntry>,
    isLoading: Boolean,
    activePreviewName: String?,
    isPreviewPlaying: Boolean,
    previewLoop: Boolean,
    autoPreviewOnTap: Boolean,
    previewProgressNorm: Float,
    selectedPadNumber: Int,
    onSelectRoot: (SavedMediaRoot) -> Unit,
    onRemoveRoot: (SavedMediaRoot) -> Unit,
    onAddFolderClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onNavigateUp: () -> Unit,
    onOpenFolder: (BrowserEntry) -> Unit,
    onPreviewToggle: (BrowserEntry) -> Unit,
    onSeekPreview: (Float) -> Unit,
    onTogglePreviewLoop: (Boolean) -> Unit,
    onToggleAutoPreview: (Boolean) -> Unit,
    onStopPreview: () -> Unit,
    onLoadToPad: (BrowserEntry) -> Unit,
    onLoadToTimeline: (BrowserEntry) -> Unit,
    onImportMidi: (BrowserEntry) -> Unit,
    onImportKitZip: (BrowserEntry) -> Unit,
    onLoadPatchJson: (BrowserEntry) -> Unit = {},
    onStartAudioDrag: ((BrowserEntry, Offset) -> Unit)? = null,
    onMoveAudioDrag: ((Offset) -> Unit)? = null,
    onEndAudioDrag: (() -> Unit)? = null,
    onCancelAudioDrag: (() -> Unit)? = null,
    activeFilter: BrowserFilter? = null,
    onFilterChange: ((BrowserFilter) -> Unit)? = null,
    favoriteKeys: Set<String> = emptySet(),
    onToggleFavorite: ((category: String, key: String) -> Unit)? = null,
    sampleBadges: Map<String, SampleBadgeInfo> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    var searchQuery by remember { mutableStateOf("") }
    var internalFilter by remember { mutableStateOf(BrowserFilter.ALL) }
    val filter = activeFilter ?: internalFilter
    val setFilter: (BrowserFilter) -> Unit = { next ->
        internalFilter = next
        onFilterChange?.invoke(next)
    }

    val filteredEntries = remember(entries, searchQuery, filter, favoriteKeys) {
        val q = searchQuery.trim()
        val builtInSynths = listOf(
            BrowserEntry(
                name = "SYNFONEX",
                fileType = BrowserFileType.PLUGIN_SYNTH,
                extensionLabel = "SYNTH",
                sizeBytes = 0L,
                mimeType = "application/x-synfonex",
                uri = null,
                localFile = null
            )
        )
        val synthMatches = if (filter == BrowserFilter.ALL || filter == BrowserFilter.SYNTHS ||
            (filter == BrowserFilter.FAV && ("SYNTH::SYNFONEX" in favoriteKeys))
        ) {
            builtInSynths.filter { q.isBlank() || it.name.contains(q, ignoreCase = true) }
        } else emptyList()
        val fileMatches = entries.filter { entry ->
            val matchesQuery = q.isBlank() || entry.name.contains(q, ignoreCase = true)
            val entryFavKey = SampleInfoAnalyzer.entryKey(entry)
            val entryCatKey = "${entry.fileType.name}::$entryFavKey"
            val matchesFilter = when (filter) {
                BrowserFilter.ALL -> true
                BrowserFilter.FAV -> entryCatKey in favoriteKeys || entryFavKey in favoriteKeys
                BrowserFilter.AUDIO -> entry.fileType == BrowserFileType.FOLDER || entry.fileType == BrowserFileType.AUDIO
                BrowserFilter.MIDI -> entry.fileType == BrowserFileType.FOLDER || entry.fileType == BrowserFileType.MIDI
                BrowserFilter.KITS -> entry.fileType == BrowserFileType.FOLDER ||
                    entry.fileType == BrowserFileType.KIT_ZIP ||
                    entry.fileType == BrowserFileType.PROJECT_JSON
                BrowserFilter.SYNTHS -> entry.fileType == BrowserFileType.PLUGIN_SYNTH
            }
            matchesQuery && matchesFilter
        }
        synthMatches + fileMatches
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(v.bgPrimary)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("media_browser_view"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 1. Header Toolbar: Title + Add Local Android Folder + Refresh
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (v.isWp8) "browser" else "LOCAL EXPLORER",
                    color = v.textPrimary,
                    fontSize = if (v.isWp8) 20.sp else 13.sp,
                    fontWeight = if (v.isWp8) FontWeight.Light else FontWeight.Black,
                    fontFamily = v.titleFont
                )
                Text(
                    text = breadcrumbLabel,
                    color = v.accentPrimary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (canNavigateUp) {
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(v.bgSurface)
                            .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                            .clickable { onNavigateUp() }
                            .testTag("browser_up_btn")
                            .semantics { contentDescription = "Up Folder" },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Up Folder", tint = v.textPrimary, modifier = Modifier.size(18.dp))
                    }
                }

                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgSurface)
                        .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { onRefreshClick() }
                        .testTag("browser_refresh_btn")
                        .semantics { contentDescription = "Refresh Folder" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh Folder", tint = v.accentPrimary, modifier = Modifier.size(18.dp))
                }

                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.accentPrimary)
                        .clickable { onAddFolderClick() }
                        .padding(horizontal = 10.dp)
                        .testTag("browser_add_folder_btn")
                        .semantics { contentDescription = "Add Local Android Folder" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Filled.CreateNewFolder, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("+ FOLDER", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = v.titleFont)
                }
            }
        }

        // 2. Saved Root Folders Row (Exports, Projects, + Added Android Folders)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            roots.forEachIndexed { idx, root ->
                val isSelected = root.id == selectedRootId
                val isUserRecent = root.treeUriString != null
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (isSelected) v.accentPrimary.copy(alpha = 0.24f) else v.bgSurface)
                        .border(
                            if (isSelected) 1.5.dp else 1.dp,
                            if (isSelected) v.accentPrimary else if (isUserRecent) v.accentSecondary.copy(alpha = 0.65f) else v.borderColor,
                            RoundedCornerShape(v.cornerRadiusDp)
                        )
                        .clickable { onSelectRoot(root) }
                        .padding(horizontal = 10.dp)
                        .testTag("browser_root_${root.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Filled.Folder,
                        contentDescription = null,
                        tint = if (isSelected) v.accentPrimary else if (isUserRecent) v.accentSecondary else v.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            text = root.label.uppercase(),
                            color = if (isSelected) v.textPrimary else v.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (isUserRecent && idx == 0) {
                            Text(
                                text = "RECENTE",
                                color = v.accentPrimary,
                                fontSize = 7.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                    if (root.treeUriString != null) {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clickable { onRemoveRoot(root) }
                                .semantics { contentDescription = "Remove ${root.label}" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove Folder", tint = v.textSecondary, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        // 3. Search + Type Filter Chips (AUDIO / MIDI / KITS)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter files...", fontSize = 11.sp, color = v.textSecondary) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = v.accentPrimary,
                    unfocusedBorderColor = v.borderColor,
                    focusedTextColor = v.textPrimary,
                    unfocusedTextColor = v.textPrimary,
                    focusedContainerColor = v.bgPanel,
                    unfocusedContainerColor = v.bgPanel
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("browser_search_input")
            )

            BrowserFilter.values().forEach { f ->
                val sel = filter == f
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (sel) v.accentPrimary else v.bgSurface)
                        .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { setFilter(f) }
                        .padding(horizontal = 8.dp)
                        .testTag("browser_filter_${f.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = f.label,
                        color = if (sel) v.onAccentPrimary else v.textSecondary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 4. File List
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(v.bgPanel)
                .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
        ) {
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("SCANNING FOLDER...", color = v.accentPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            } else if (filteredEntries.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "NO SUPPORTED FILES HERE",
                            color = v.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tap + FOLDER to mount your Android Music, Downloads, MIDI or Sample directories.",
                            color = v.textSecondary,
                            fontSize = 10.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("browser_file_list"),
                    contentPadding = PaddingValues(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    itemsIndexed(filteredEntries) { idx, entry ->
                        val favKey = SampleInfoAnalyzer.entryKey(entry)
                        val favCat = entry.fileType.name
                        val isFav = "$favCat::$favKey" in favoriteKeys || favKey in favoriteKeys
                        val badge = sampleBadges[favKey]
                        BrowserFileRow(
                            index = idx,
                            entry = entry,
                            selectedPadNumber = selectedPadNumber,
                            isCurrentlyPreviewed = activePreviewName == entry.name && isPreviewPlaying,
                            isFavorite = isFav,
                            sampleBadge = badge,
                            onToggleFavorite = onToggleFavorite?.let { cb -> { cb(favCat, favKey) } },
                            onRowClick = {
                                when (entry.fileType) {
                                    BrowserFileType.FOLDER -> onOpenFolder(entry)
                                    BrowserFileType.AUDIO, BrowserFileType.MIDI -> {
                                        if (autoPreviewOnTap) onPreviewToggle(entry)
                                    }
                                    BrowserFileType.KIT_ZIP -> onImportKitZip(entry)
                                    BrowserFileType.PROJECT_JSON -> onLoadPatchJson(entry)
                                    BrowserFileType.PLUGIN_SYNTH -> onLoadToPad(entry)
                                    else -> Unit
                                }
                            },
                            onPreviewClick = { onPreviewToggle(entry) },
                            onLoadToPad = { onLoadToPad(entry) },
                            onLoadToTimeline = { onLoadToTimeline(entry) },
                            onImportMidi = { onImportMidi(entry) },
                            onImportKit = { onImportKitZip(entry) },
                            onLoadPatch = { onLoadPatchJson(entry) },
                            onStartAudioDrag = if ((entry.fileType == BrowserFileType.AUDIO || entry.fileType == BrowserFileType.PLUGIN_SYNTH) && onStartAudioDrag != null) {
                                { rootOff -> onStartAudioDrag(entry, rootOff) }
                            } else null,
                            onMoveAudioDrag = onMoveAudioDrag,
                            onEndAudioDrag = onEndAudioDrag,
                            onCancelAudioDrag = onCancelAudioDrag
                        )
                    }
                }
            }
        }

        // 5. Sticky Koala-style Bottom Audio Preview Deck
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(v.bgSurface)
                .border(1.dp, if (isPreviewPlaying) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("browser_preview_deck")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (isPreviewPlaying) v.accentRecord else v.accentPrimary)
                        .clickable {
                            if (isPreviewPlaying) onStopPreview()
                        }
                        .testTag("browser_deck_stop_btn")
                        .semantics { contentDescription = if (isPreviewPlaying) "Stop Preview" else "Preview Idle" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPreviewPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activePreviewName ?: "TAP AUDIO OR MIDI TO PREVIEW",
                        color = v.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Slider(
                        value = previewProgressNorm.coerceIn(0f, 1f),
                        onValueChange = { onSeekPreview(it) },
                        enabled = activePreviewName != null,
                        colors = SliderDefaults.colors(
                            thumbColor = v.accentPrimary,
                            activeTrackColor = v.accentPrimary,
                            inactiveTrackColor = v.borderColor
                        ),
                        modifier = Modifier.fillMaxWidth().height(28.dp).testTag("browser_preview_slider")
                    )
                }

                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (previewLoop) v.accentSecondary else v.bgPanel)
                        .border(1.dp, if (previewLoop) v.accentSecondary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { onTogglePreviewLoop(!previewLoop) }
                        .testTag("browser_preview_loop_btn")
                        .semantics { contentDescription = "Toggle Preview Loop" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Repeat, contentDescription = "Loop", tint = Color.White, modifier = Modifier.size(18.dp))
                }

                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (autoPreviewOnTap) v.accentPrimary else v.bgPanel)
                        .border(1.dp, if (autoPreviewOnTap) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { onToggleAutoPreview(!autoPreviewOnTap) }
                        .padding(horizontal = 6.dp)
                        .testTag("browser_auto_preview_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "AUTO",
                        color = if (autoPreviewOnTap) Color.White else v.textSecondary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowserFileRow(
    index: Int,
    entry: BrowserEntry,
    selectedPadNumber: Int,
    isCurrentlyPreviewed: Boolean,
    isFavorite: Boolean = false,
    sampleBadge: SampleBadgeInfo? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onRowClick: () -> Unit,
    onPreviewClick: () -> Unit,
    onLoadToPad: () -> Unit,
    onLoadToTimeline: () -> Unit,
    onImportMidi: () -> Unit,
    onImportKit: () -> Unit,
    onLoadPatch: () -> Unit,
    onStartAudioDrag: ((Offset) -> Unit)? = null,
    onMoveAudioDrag: ((Offset) -> Unit)? = null,
    onEndAudioDrag: (() -> Unit)? = null,
    onCancelAudioDrag: (() -> Unit)? = null
) {
    val v = LocalPadForgeVisuals.current
    val haptic = LocalHapticFeedback.current
    var rowCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val badgeColor = when (entry.fileType) {
        BrowserFileType.FOLDER -> v.accentPrimary
        BrowserFileType.AUDIO -> Color(0xFF00A300)
        BrowserFileType.MIDI -> Color(0xFFE3C800)
        BrowserFileType.KIT_ZIP -> Color(0xFFD80073)
        BrowserFileType.PROJECT_JSON -> Color(0xFF1BA1E2)
        BrowserFileType.PLUGIN_SYNTH -> Color(0xFF00E676)
        BrowserFileType.OTHER -> v.textSecondary
    }
    val icon = when (entry.fileType) {
        BrowserFileType.FOLDER -> Icons.Filled.Folder
        BrowserFileType.AUDIO -> Icons.Filled.AudioFile
        BrowserFileType.MIDI -> Icons.Filled.MusicNote
        BrowserFileType.KIT_ZIP -> Icons.Filled.FolderZip
        else -> Icons.Filled.AudioFile
    }

    val dragModifier = if (onStartAudioDrag != null) {
        Modifier
            .onGloballyPositioned { rowCoords = it }
            .pointerInput(entry.name, entry.uri, entry.localFile?.absolutePath) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { localPos ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val rootPos = rowCoords?.localToRoot(localPos) ?: localPos
                        onStartAudioDrag(rootPos)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val rootPos = rowCoords?.localToRoot(change.position) ?: change.position
                        onMoveAudioDrag?.invoke(rootPos)
                    },
                    onDragEnd = { onEndAudioDrag?.invoke() },
                    onDragCancel = { onCancelAudioDrag?.invoke() }
                )
            }
    } else Modifier

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(if (isCurrentlyPreviewed) v.accentPrimary.copy(alpha = 0.22f) else v.bgSurface)
            .border(
                1.dp,
                if (isCurrentlyPreviewed) v.accentPrimary else v.borderColor,
                RoundedCornerShape(v.cornerRadiusDp)
            )
            .then(dragModifier)
            .clickable { onRowClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("browser_row_$index"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(18.dp))

        Box(
            modifier = Modifier
                .background(badgeColor.copy(alpha = 0.18f))
                .border(1.dp, badgeColor)
                .padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Text(entry.extensionLabel, color = badgeColor, fontSize = 8.sp, fontWeight = FontWeight.Black)
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                color = v.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val sizeTxt = MediaFolderStore.formatSize(entry.sizeBytes)
                if (sizeTxt.isNotEmpty()) {
                    Text(sizeTxt, color = v.textSecondary, fontSize = 9.sp)
                }
                if (sampleBadge != null && entry.fileType == BrowserFileType.AUDIO) {
                    val label = sampleBadge.compactLabel()
                    if (label.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(v.accentPrimary.copy(alpha = 0.16f))
                                .border(0.75.dp, v.accentPrimary.copy(alpha = 0.65f), RoundedCornerShape(3.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = label,
                                color = v.accentPrimary,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        if (onToggleFavorite != null && entry.fileType != BrowserFileType.FOLDER) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable { onToggleFavorite() }
                    .testTag("browser_fav_btn_$index")
                    .semantics { contentDescription = if (isFavorite) "Remove favorite ${entry.name}" else "Favorite ${entry.name}" },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarOutline,
                    contentDescription = null,
                    tint = if (isFavorite) Color(0xFFFFC107) else v.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        when (entry.fileType) {
            BrowserFileType.AUDIO -> {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (isCurrentlyPreviewed) v.accentRecord else v.accentPrimary)
                        .clickable { onPreviewClick() }
                        .testTag("browser_play_btn_$index")
                        .semantics { contentDescription = "Preview ${entry.name}" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isCurrentlyPreviewed) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgPanel)
                        .border(1.dp, v.accentPrimary, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { onLoadToPad() }
                        .padding(horizontal = 6.dp)
                        .testTag("browser_load_pad_btn_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("->P$selectedPadNumber", color = v.accentPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }

                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgPanel)
                        .border(1.dp, v.accentSecondary, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { onLoadToTimeline() }
                        .padding(horizontal = 6.dp)
                        .testTag("browser_load_tl_btn_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("->TL", color = v.accentSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
            BrowserFileType.MIDI -> {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (isCurrentlyPreviewed) v.accentRecord else v.accentPrimary)
                        .clickable { onPreviewClick() }
                        .testTag("browser_play_btn_$index")
                        .semantics { contentDescription = "Preview MIDI ${entry.name}" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isCurrentlyPreviewed) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgPanel)
                        .border(1.dp, badgeColor, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { onImportMidi() }
                        .padding(horizontal = 8.dp)
                        .testTag("browser_import_midi_btn_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("->PAT", color = badgeColor, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
            BrowserFileType.KIT_ZIP -> {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 56.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(badgeColor)
                        .clickable { onImportKit() }
                        .padding(horizontal = 8.dp)
                        .testTag("browser_import_kit_btn_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("IMPORT", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
            BrowserFileType.PROJECT_JSON -> {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 56.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(badgeColor)
                        .clickable { onLoadPatch() }
                        .padding(horizontal = 8.dp)
                        .testTag("browser_load_patch_btn_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("APPLY", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
            BrowserFileType.PLUGIN_SYNTH -> {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(badgeColor)
                        .clickable { onLoadToPad() }
                        .padding(horizontal = 8.dp)
                        .testTag("browser_inject_synfonex_btn_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("->P$selectedPadNumber", fontFamily = v.bodyFont, color = Color(0xFF03140B), fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
            }
            else -> Unit
        }
    }
}
