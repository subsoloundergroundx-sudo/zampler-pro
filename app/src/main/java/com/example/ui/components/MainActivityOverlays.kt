package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.example.NativeEngine
import com.example.audio.KoalaLaunchQuantize
import com.example.audio.QuickMicPadRecorder
import com.example.browser.BrowserFavoritesStore
import com.example.browser.SampleBadgeInfo
import com.example.media.ImportLinkKind
import com.example.media.MediaVideoImportHelper
import com.example.media.classifyImportUrl
import com.example.ui.graphics.FpsMeterOverlay
import com.example.ui.graphics.GraphicsCapabilities
import com.example.ui.graphics.GraphicsPreferencesStore
import com.example.ui.graphics.GraphicsSettings
import com.example.ui.graphics.inspectGraphicsCapabilities
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Compact state holder for secondary feature state (favorites, badges, render folder,
 * quick-record, and media import) so PadSamplerApp avoids exceeding the JVM method-size limit.
 */
@Stable
class PadSamplerAuxState(context: Context) {
    val browserFavStore: BrowserFavoritesStore = BrowserFavoritesStore(context)
    var browserFavoriteKeys by mutableStateOf(browserFavStore.allFavoriteKeys())
    val browserSampleBadges = mutableStateMapOf<String, SampleBadgeInfo>()

    var koalaLaunchQuantize by mutableStateOf(KoalaLaunchQuantize.OFF)
    val themePrefsStore = com.example.ui.theme.ThemePreferencesStore(context)
    var recQuantizeMode by mutableStateOf(themePrefsStore.loadRecQuantizeMode())

    val renderFolderPrefs: SharedPreferences =
        context.getSharedPreferences("padforge_render_prefs", Context.MODE_PRIVATE)
    var customRenderTreeUri by mutableStateOf(renderFolderPrefs.getString("render_tree_uri", null))
    var customRenderDirLabel by mutableStateOf(renderFolderPrefs.getString("render_tree_label", null))

    var quickRecTargetPad by mutableStateOf<Int?>(null)
    var isQuickMicRecActive by mutableStateOf(false)
    var isQuickMainRecActive by mutableStateOf(false)
    val quickMicRecorder: QuickMicPadRecorder = QuickMicPadRecorder(context)
    var quickMainTempRaw by mutableStateOf<File?>(null)

    var importBusy by mutableStateOf(false)
    var importProgress by mutableFloatStateOf(0f)
    var importStatusMessage by mutableStateOf("")
    var pendingImportVideoDest by mutableStateOf(MediaImportDestination.PAD_EDITOR)
    val recentImportedFiles = mutableStateListOf<File>()

    val graphicsStore: GraphicsPreferencesStore = GraphicsPreferencesStore(context)
    var graphicsSettings by mutableStateOf(graphicsStore.load())
    var graphicsCapabilities by mutableStateOf<GraphicsCapabilities?>(null)
    var pendingSharedUrl by mutableStateOf("")
}

@Composable
fun ImportMediaTabContainer(
    aux: PadSamplerAuxState,
    context: Context,
    coroutineScope: CoroutineScope,
    selectedPadIndex: Int,
    videoImportLauncher: ManagedActivityResultLauncher<Array<String>, Uri?>,
    onLoadFileToDestination: (File, MediaImportDestination, Int) -> Unit,
    onStartAudioDrag: (File, Offset) -> Unit = { _, _ -> },
    onAudioDragMove: (Offset) -> Unit = {},
    onAudioDragEnd: () -> Unit = {},
    onAudioDragCancel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    ImportMediaTab(
        selectedPadNumber = selectedPadIndex + 1,
        recentImports = aux.recentImportedFiles,
        isBusy = aux.importBusy,
        progress = aux.importProgress,
        statusMessage = aux.importStatusMessage,
        initialSharedUrl = aux.pendingSharedUrl,
        onConsumeSharedUrl = { aux.pendingSharedUrl = "" },
        onPickLocalVideo = { dest ->
            aux.pendingImportVideoDest = dest
            videoImportLauncher.launch(arrayOf("video/*"))
        },
        onImportUrl = { rawUrl, dest ->
            val kind = classifyImportUrl(rawUrl)
            if (kind == ImportLinkKind.INVALID) {
                aux.importStatusMessage = "URL inválida. Cole um link http:// ou https://."
                return@ImportMediaTab
            }
            val targetPad = selectedPadIndex
            coroutineScope.launch {
                aux.importBusy = true
                aux.importProgress = 0.05f
                aux.importStatusMessage = "Processando link (${kind.label})..."
                val dl = withContext(Dispatchers.IO) {
                    MediaVideoImportHelper.resolveAndExtractMediaUrl(
                        context = context,
                        rawInput = rawUrl,
                        onStatus = { msg ->
                            coroutineScope.launch(Dispatchers.Main) { aux.importStatusMessage = msg }
                        },
                        onProgress = { p ->
                            coroutineScope.launch(Dispatchers.Main) { aux.importProgress = p }
                        }
                    )
                }
                aux.importBusy = false
                dl.onSuccess { file ->
                    aux.importProgress = 1f
                    aux.importStatusMessage = "Pronto: ${file.name} (segure e arraste ou toque PAD/SEQ/TL)"
                    if (file !in aux.recentImportedFiles) aux.recentImportedFiles.add(0, file)
                    onLoadFileToDestination(file, dest, targetPad)
                }.onFailure { err ->
                    aux.importProgress = 0f
                    aux.importStatusMessage = err.message ?: "Erro ao extrair áudio do link"
                }
            }
        },
        onLoadExistingFile = { file, dest ->
            onLoadFileToDestination(file, dest, selectedPadIndex)
        },
        onStartAudioDrag = onStartAudioDrag,
        onAudioDragMove = onAudioDragMove,
        onAudioDragEnd = onAudioDragEnd,
        onAudioDragCancel = onAudioDragCancel,
        modifier = modifier
    )
}

@Composable
fun EmptyPadQuickRecordDialog(
    targetIdx: Int,
    padLabel: String,
    aux: PadSamplerAuxState,
    context: Context,
    sampleRate: Int,
    coroutineScope: CoroutineScope,
    micPermissionLauncher: ManagedActivityResultLauncher<String, Boolean>,
    onLoadFileToPad: (File, Int) -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    AlertDialog(
        onDismissRequest = {
            if (!aux.isQuickMicRecActive && !aux.isQuickMainRecActive) aux.quickRecTargetPad = null
        },
        containerColor = visuals.bgPopup,
        title = {
            Text(
                text = "GRAVAR NO PAD $padLabel",
                fontFamily = visuals.titleFont,
                fontWeight = FontWeight.Black,
                fontSize = 13.sp,
                color = visuals.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = when {
                        aux.isQuickMicRecActive -> "Gravando microfone... toque em PARAR para salvar no pad."
                        aux.isQuickMainRecActive -> "Capturando áudio MAIN/CANAL... toque em PARAR para carregar no pad."
                        else -> "Escolha a fonte para gravar direto neste pad vazio:"
                    },
                    fontFamily = visuals.bodyFont,
                    fontSize = 11.sp,
                    color = visuals.textSecondary
                )
                Button(
                    onClick = {
                        if (aux.isQuickMicRecActive) {
                            val wav = aux.quickMicRecorder.stopRecording()
                            aux.isQuickMicRecActive = false
                            if (wav != null) {
                                onLoadFileToPad(wav, targetIdx)
                                aux.quickRecTargetPad = null
                            }
                        } else if (!aux.isQuickMainRecActive) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                val r = aux.quickMicRecorder.startRecording(if (sampleRate > 0) sampleRate else 48000)
                                if (r.isSuccess) {
                                    aux.isQuickMicRecActive = true
                                } else {
                                    Toast.makeText(context, r.exceptionOrNull()?.message ?: "Erro no microfone", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("empty_pad_rec_mic_btn")
                ) {
                    Text(if (aux.isQuickMicRecActive) "PARAR MIC" else "GRAVAR MIC")
                }
                Button(
                    onClick = {
                        if (aux.isQuickMainRecActive) {
                            val outWav = File(context.cacheDir, "pad_main_${System.currentTimeMillis()}.wav")
                            coroutineScope.launch(Dispatchers.IO) {
                                val ok = NativeEngine.stopMasterRecordingAndExport(
                                    outWav.absolutePath,
                                    NativeEngine.RENDER_FMT_WAV16,
                                    if (sampleRate > 0) sampleRate else 48000,
                                    true
                                )
                                withContext(Dispatchers.Main) {
                                    aux.isQuickMainRecActive = false
                                    aux.quickMainTempRaw?.delete()
                                    aux.quickMainTempRaw = null
                                    if (ok && outWav.exists()) {
                                        onLoadFileToPad(outWav, targetIdx)
                                        aux.quickRecTargetPad = null
                                    }
                                }
                            }
                        } else if (!aux.isQuickMicRecActive) {
                            val raw = File(context.cacheDir, "pad_main_raw_${System.currentTimeMillis()}.raw")
                            aux.quickMainTempRaw = raw
                            if (NativeEngine.startMasterRecording(raw.absolutePath, true)) {
                                aux.isQuickMainRecActive = true
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("empty_pad_rec_main_btn")
                ) {
                    Text(if (aux.isQuickMainRecActive) "PARAR MAIN / CANAL" else "GRAVAR MAIN / CANAL")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            if (!aux.isQuickMicRecActive && !aux.isQuickMainRecActive) {
                TextButton(onClick = { aux.quickRecTargetPad = null }) { Text("FECHAR") }
            }
        }
    )
}

@Composable
fun SharedIntentPromptDialog(
    shared: Intent,
    context: Context,
    selectedPadIndex: Int,
    coroutineScope: CoroutineScope,
    onDismiss: () -> Unit,
    onOpenImportTab: () -> Unit,
    onLoadFileToDestination: (File, MediaImportDestination, Int) -> Unit,
    onShareUrlToImport: (String) -> Unit = {}
) {
    val visuals = LocalPadForgeVisuals.current
    val sharedUri = IntentCompat.getParcelableExtra(shared, Intent.EXTRA_STREAM, Uri::class.java)
    val sharedText = shared.getStringExtra(Intent.EXTRA_TEXT)
    val labelText = sharedText?.take(120) ?: sharedUri?.lastPathSegment ?: "Arquivo compartilhado"

    fun importShared(dest: MediaImportDestination) {
        onDismiss()
        if (sharedUri != null) {
            val isVideo = shared.type?.startsWith("video/") == true
            coroutineScope.launch {
                val file = if (isVideo) {
                    withContext(Dispatchers.IO) { MediaVideoImportHelper.extractAudioToWav(context, sharedUri) }.getOrNull()
                } else {
                    withContext(Dispatchers.IO) {
                        val dst = File(context.cacheDir, "shared_${System.currentTimeMillis()}.wav")
                        runCatching {
                            context.contentResolver.openInputStream(sharedUri)?.use { inp ->
                                dst.outputStream().use { out -> inp.copyTo(out) }
                            }
                        }.getOrNull()?.let { dst }
                    }
                }
                if (file != null) onLoadFileToDestination(file, dest, selectedPadIndex)
            }
        } else {
            if (!sharedText.isNullOrBlank()) {
                onShareUrlToImport(sharedText)
            }
            onOpenImportTab()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = visuals.bgPopup,
        title = {
            Text(
                "ARQUIVO RECEBIDO",
                fontFamily = visuals.titleFont,
                fontWeight = FontWeight.Black,
                fontSize = 13.sp,
                color = visuals.textPrimary
            )
        },
        text = {
            Text(labelText, fontFamily = visuals.bodyFont, fontSize = 11.sp, color = visuals.textSecondary)
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { importShared(MediaImportDestination.PAD_EDITOR) }) {
                    Text(if (sharedUri != null) "ABRIR NO PAD" else "ABRIR NO IMPORT")
                }
                if (sharedUri != null) {
                    TextButton(onClick = { importShared(MediaImportDestination.TIMELINE) }) {
                        Text("TIMELINE")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCELAR") }
        }
    )
}

@Composable
fun BoxScope.PadSamplerFloatingOverlays(
    showPadActionBar: Boolean,
    copyPadMode: Boolean,
    copyHoldActive: Boolean,
    deletePadMode: Boolean,
    deleteSelectedPads: Set<Int>,
    effectiveCopyMode: Boolean,
    layoutEditMode: Boolean,
    modularLayoutState: ModularLayoutState,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    recCountdownSec: Int,
    onDismissActionBar: () -> Unit,
    onSetCopyPadMode: (Boolean) -> Unit,
    onSetCopyHoldActive: (Boolean) -> Unit,
    onSetDeletePadMode: (Boolean) -> Unit,
    onSetDeleteSelectedPads: (Set<Int>) -> Unit,
    onBatchDeleteSelectedPads: () -> Unit,
    onCancelCountdown: () -> Unit,
    onUpdateLayoutState: (ModularLayoutState) -> Unit,
    graphicsSettings: GraphicsSettings = GraphicsSettings(),
    activeBottomTab: Int = 0
) {
    val visuals = LocalPadForgeVisuals.current
    val barDensity = LocalDensity.current

    // Floating draggable Pad Actions Pill: Copy (multi-touch hold or tap-to-arm) & Multi-Delete (red batch select)
    val showPadPill = showPadActionBar || copyPadMode || copyHoldActive || deletePadMode ||
        (layoutEditMode && activeBottomTab in 0..1)
    if (showPadPill) {
        BackHandler(enabled = !layoutEditMode && (showPadActionBar || copyPadMode || deletePadMode)) {
            if (deletePadMode || copyPadMode) {
                onSetCopyPadMode(false)
                onSetCopyHoldActive(false)
                onSetDeletePadMode(false)
                onSetDeleteSelectedPads(emptySet())
            } else {
                onDismissActionBar()
            }
        }
        var padActionsWidthPx by remember { mutableFloatStateOf(with(barDensity) { 196.dp.toPx() }) }
        var padActionsHeightPx by remember { mutableFloatStateOf(with(barDensity) { 54.dp.toPx() }) }
        var padActionsDragX by remember { mutableFloatStateOf(0f) }
        var padActionsDragY by remember { mutableFloatStateOf(0f) }
        var isDraggingPadActions by remember { mutableStateOf(false) }

        val wallMarginPx = with(barDensity) { 6.dp.toPx() }
        val topSafeMarginPx = with(barDensity) { 108.dp.toPx() }
        val maxPillX = (viewportWidthPx - padActionsWidthPx - wallMarginPx).coerceAtLeast(wallMarginPx)
        val minPillY = topSafeMarginPx.coerceAtMost((viewportHeightPx - padActionsHeightPx - wallMarginPx).coerceAtLeast(wallMarginPx))
        val maxPillY = (viewportHeightPx - padActionsHeightPx - wallMarginPx).coerceAtLeast(minPillY)
        val spanPillX = (maxPillX - wallMarginPx).coerceAtLeast(1f)
        val spanPillY = (maxPillY - minPillY).coerceAtLeast(1f)
        val curPillX = (wallMarginPx + modularLayoutState.padActionsPosXFrac * spanPillX + padActionsDragX).coerceIn(wallMarginPx, maxPillX)
        val curPillY = (minPillY + modularLayoutState.padActionsPosYFrac * spanPillY + padActionsDragY).coerceIn(minPillY, maxPillY)

        if (layoutEditMode && isDraggingPadActions) {
            val snapCenterX = kotlin.math.abs((curPillX + padActionsWidthPx * 0.5f) - viewportWidthPx * 0.5f) < 18f
            val snapCenterY = kotlin.math.abs((curPillY + padActionsHeightPx * 0.5f) - viewportHeightPx * 0.5f) < 18f
            androidx.compose.foundation.Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(58f)
            ) {
                val guideCol = visuals.accentSecondary.copy(alpha = 0.65f)
                drawLine(
                    color = guideCol.copy(alpha = if (snapCenterX) 0.95f else 0.28f),
                    start = androidx.compose.ui.geometry.Offset(size.width * 0.5f, 0f),
                    end = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height),
                    strokeWidth = if (snapCenterX) 3f else 1.5f
                )
                drawLine(
                    color = guideCol.copy(alpha = if (snapCenterY) 0.95f else 0.28f),
                    start = androidx.compose.ui.geometry.Offset(0f, size.height * 0.5f),
                    end = androidx.compose.ui.geometry.Offset(size.width, size.height * 0.5f),
                    strokeWidth = if (snapCenterY) 3f else 1.5f
                )
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(curPillX.roundToInt(), curPillY.roundToInt()) }
                .zIndex(if (isDraggingPadActions) 86f else 74f)
                .graphicsLayer {
                    shadowElevation = if (isDraggingPadActions) 18f else 10f
                }
                .onGloballyPositioned { coords ->
                    padActionsWidthPx = coords.size.width.toFloat().coerceAtLeast(1f)
                    padActionsHeightPx = coords.size.height.toFloat().coerceAtLeast(1f)
                }
                .then(
                    if (layoutEditMode) {
                        Modifier.pointerInput(modularLayoutState.padActionsPosXFrac, modularLayoutState.padActionsPosYFrac, spanPillX, spanPillY, wallMarginPx) {
                            detectDragGestures(
                                onDragStart = { isDraggingPadActions = true },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    padActionsDragX += dragAmount.x
                                    padActionsDragY += dragAmount.y
                                },
                                onDragEnd = {
                                    isDraggingPadActions = false
                                    val committedX = (((wallMarginPx + modularLayoutState.padActionsPosXFrac * spanPillX + padActionsDragX) - wallMarginPx) / spanPillX).coerceIn(0f, 1f)
                                    val committedY = (((minPillY + modularLayoutState.padActionsPosYFrac * spanPillY + padActionsDragY) - minPillY) / spanPillY).coerceIn(0f, 1f)
                                    padActionsDragX = 0f
                                    padActionsDragY = 0f
                                    onUpdateLayoutState(setPadActionsPosition(modularLayoutState, committedX, committedY))
                                },
                                onDragCancel = {
                                    isDraggingPadActions = false
                                    padActionsDragX = 0f
                                    padActionsDragY = 0f
                                }
                            )
                        }
                    } else Modifier
                )
                .border(
                    width = if (layoutEditMode) 1.8.dp else 1.2.dp,
                    color = when {
                        layoutEditMode -> visuals.accentSecondary
                        deletePadMode -> Color(0xFFFF6B6B)
                        effectiveCopyMode -> visuals.accentPrimary
                        else -> visuals.borderColor
                    },
                    shape = RoundedCornerShape(28.dp)
                )
                .testTag("pad_actions_floating_pill"),
            shape = RoundedCornerShape(28.dp),
            color = visuals.bgPanel.copy(alpha = if (visuals.isSkeuomorphic) 0.98f else 0.94f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (layoutEditMode) {
                    Icon(
                        imageVector = Icons.Filled.DragHandle,
                        contentDescription = "Arrastar barra de copiar/deletar",
                        tint = visuals.accentSecondary,
                        modifier = Modifier.padding(start = 6.dp, end = 2.dp).size(18.dp)
                    )
                }

                // COPY: Hold + drag pad (multi-touch) OR tap to toggle copy-drag mode
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(if (effectiveCopyMode) visuals.accentPrimary else visuals.bgSurface)
                        .border(
                            width = if (effectiveCopyMode) 1.5.dp else 1.dp,
                            color = if (effectiveCopyMode) Color.White.copy(alpha = 0.85f) else visuals.borderColor,
                            shape = RoundedCornerShape(24.dp)
                        )
                        .then(
                            if (!layoutEditMode) {
                                Modifier.pointerInput(copyPadMode) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val downTime = down.uptimeMillis
                                        onSetCopyHoldActive(true)
                                        onSetDeletePadMode(false)
                                        onSetDeleteSelectedPads(emptySet())
                                        var cancelled = false
                                        var upTime = downTime
                                        while (true) {
                                            val evt = awaitPointerEvent()
                                            val pressed = evt.changes.filter { it.pressed }
                                            if (pressed.isEmpty()) {
                                                upTime = evt.changes.maxOfOrNull { it.uptimeMillis } ?: downTime
                                                break
                                            }
                                            if (pressed.any { it.isConsumed }) {
                                                cancelled = true
                                            }
                                        }
                                        onSetCopyHoldActive(false)
                                        val heldMs = upTime - downTime
                                        if (!cancelled && heldMs < 260L) {
                                            onSetCopyPadMode(!copyPadMode)
                                        }
                                    }
                                }
                            } else Modifier
                        )
                        .testTag("pad_action_copy_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copiar pad",
                        tint = if (effectiveCopyMode) visuals.onAccentPrimary else visuals.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // DELETE: Tap to enter red multi-select mode; tap again with selection to delete all at once
                val deleteRed = Color(0xFFD32F2F)
                val deleteActive = deletePadMode
                val deleteCount = deleteSelectedPads.size
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            when {
                                deleteActive && deleteCount > 0 -> deleteRed
                                deleteActive -> deleteRed.copy(alpha = 0.28f)
                                else -> visuals.bgSurface
                            }
                        )
                        .border(
                            width = if (deleteActive) 1.5.dp else 1.dp,
                            color = if (deleteActive) Color(0xFFFF6B6B) else visuals.borderColor,
                            shape = RoundedCornerShape(24.dp)
                        )
                        .clickable(enabled = !layoutEditMode) {
                            if (!deletePadMode) {
                                onSetCopyPadMode(false)
                                onSetCopyHoldActive(false)
                                onSetDeleteSelectedPads(emptySet())
                                onSetDeletePadMode(true)
                            } else if (deleteSelectedPads.isNotEmpty()) {
                                onBatchDeleteSelectedPads()
                            } else {
                                onSetDeletePadMode(false)
                            }
                        }
                        .padding(horizontal = if (deleteCount > 0) 10.dp else 0.dp)
                        .testTag("pad_action_delete_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (deleteActive && deleteCount > 0) Icons.Filled.Delete else Icons.Filled.DeleteOutline,
                            contentDescription = if (deleteCount > 0) "Apagar $deleteCount pads" else "Selecionar pads para apagar",
                            tint = if (deleteActive) Color.White else visuals.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        if (deleteCount > 0) {
                            Text(
                                text = "$deleteCount",
                                fontFamily = visuals.bodyFont,
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }

                // CLOSE button
                IconButton(
                    onClick = {
                        if (!layoutEditMode) {
                            onDismissActionBar()
                            onSetCopyPadMode(false)
                            onSetCopyHoldActive(false)
                            onSetDeletePadMode(false)
                            onSetDeleteSelectedPads(emptySet())
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("pad_action_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Fechar barra de ações dos pads",
                        tint = visuals.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    // FL Studio-style 3-Second Recording Count-In Overlay (tap to cancel)
    if (recCountdownSec > 0) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .zIndex(95f)
                .clip(RoundedCornerShape(18.dp))
                .background(visuals.bgPopup.copy(alpha = 0.94f))
                .border(2.5.dp, visuals.accentRecord, RoundedCornerShape(18.dp))
                .clickable(onClick = onCancelCountdown)
                .padding(horizontal = 32.dp, vertical = 20.dp)
                .testTag("rec_countdown_overlay"),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "GRAVANDO EM",
                    fontFamily = visuals.titleFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    color = visuals.accentRecord
                )
                Text(
                    text = "$recCountdownSec",
                    fontFamily = visuals.titleFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 54.sp,
                    color = visuals.textPrimary
                )
                Text(
                    text = "Toque para cancelar",
                    fontFamily = visuals.bodyFont,
                    fontSize = 10.sp,
                    color = visuals.textSecondary
                )
            }
        }
    }

    // Floating Visualizer Widgets (Vectorscope + Oscilloscope)
    // Shown ONLY on Sample (0), Mixer (2), and Timeline (3) — auto-hidden on Sequencer (1) & others!
    val showVisualizers = shouldShowVisualizerWidgets(activeBottomTab)
    if (showVisualizers && modularLayoutState.visualizerWidgets.vectorscopeEnabled) {
        VectorscopeWidgetOverlay(
            config = modularLayoutState.visualizerWidgets,
            isEditMode = layoutEditMode,
            viewportWidthPx = viewportWidthPx,
            viewportHeightPx = viewportHeightPx,
            onUpdatePlacement = { x, y, s -> onUpdateLayoutState(setVectorscopePlacement(modularLayoutState, x, y, s)) },
            onUpdateOpacity = { alpha -> onUpdateLayoutState(setVectorscopeOpacity(modularLayoutState, alpha)) },
            onTogglePin = { onUpdateLayoutState(toggleVectorscopePinned(modularLayoutState)) },
            onRemove = { onUpdateLayoutState(toggleVectorscopeWidget(modularLayoutState)) }
        )
    }
    if (showVisualizers && modularLayoutState.visualizerWidgets.oscilloscopeEnabled) {
        OscilloscopeWidgetOverlay(
            config = modularLayoutState.visualizerWidgets,
            isEditMode = layoutEditMode,
            viewportWidthPx = viewportWidthPx,
            viewportHeightPx = viewportHeightPx,
            onUpdatePlacement = { x, y, s -> onUpdateLayoutState(setOscilloscopePlacement(modularLayoutState, x, y, s)) },
            onUpdateSpeed = { speedX -> onUpdateLayoutState(setOscilloscopeSpeed(modularLayoutState, speedX)) },
            onUpdateFps = { fps -> onUpdateLayoutState(setOscilloscopeFps(modularLayoutState, fps)) },
            onTogglePin = { onUpdateLayoutState(toggleOscilloscopePinned(modularLayoutState)) },
            onRemove = { onUpdateLayoutState(toggleOscilloscopeWidget(modularLayoutState)) }
        )
    }

    if (graphicsSettings.showFpsOverlay) {
        FpsMeterOverlay(
            graphicsSettings = graphicsSettings,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 56.dp, end = 8.dp)
                .zIndex(98f)
        )
    }
}

