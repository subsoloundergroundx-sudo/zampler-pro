package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.theme.LocalPadForgeVisuals
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * All 5 workspaces supported by the modular magnetic layout editor (mirrored in Rust `zampler-control`).
 */
enum class WorkspaceLayoutTab(val id: Int, val label: String) {
    SAMPLE(0, "SAMPLE"),
    SEQUENCE(1, "SEQUENCE"),
    MIX(2, "MIX"),
    TIMELINE(3, "TIMELINE"),
    BROWSER(4, "BROWSER");

    companion object {
        fun fromTabIndex(index: Int): WorkspaceLayoutTab =
            entries.firstOrNull { it.id == index } ?: SAMPLE
    }
}

enum class ModularPanelId(val label: String, val workspace: WorkspaceLayoutTab) {
    // Sample Tab
    EDITOR("EDITOR", WorkspaceLayoutTab.SAMPLE),
    PADS("PADS", WorkspaceLayoutTab.SAMPLE),
    BANK_BAR("BANKS", WorkspaceLayoutTab.SAMPLE),
    // Sequence Tab
    SEQ_TOOLBAR("BAR", WorkspaceLayoutTab.SEQUENCE),
    SEQ_GRID("GRID", WorkspaceLayoutTab.SEQUENCE),
    SEQ_PADS("PADS", WorkspaceLayoutTab.SEQUENCE),
    SEQ_BANK_BAR("BANKS", WorkspaceLayoutTab.SEQUENCE),
    // Mixer Tab
    MIX_HEADER("ROUTING", WorkspaceLayoutTab.MIX),
    MIX_STRIPS("STRIPS", WorkspaceLayoutTab.MIX),
    MIX_MASTER("MASTER", WorkspaceLayoutTab.MIX),
    // Timeline Tab
    TL_RULER("RULER", WorkspaceLayoutTab.TIMELINE),
    TL_LANES("LANES", WorkspaceLayoutTab.TIMELINE),
    TL_INSPECTOR("INSP.", WorkspaceLayoutTab.TIMELINE),
    // Browser Tab
    BR_RECENTS("RECENTS", WorkspaceLayoutTab.BROWSER),
    BR_LIST("FILES", WorkspaceLayoutTab.BROWSER),
    BR_PREVIEW("PREVIEW", WorkspaceLayoutTab.BROWSER)
}

@Immutable
data class ModularPanelSpec(
    val id: ModularPanelId,
    val order: Int,
    val heightWeight: Float = 1.0f,
    val widthScale: Float = 1.0f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
)

enum class ModularLayoutPreset(
    val id: String,
    val label: String,
    val padsOnTop: Boolean,
    val editorScale: Float,
    val padsScale: Float
) {
    CLASSIC("classic", "CLASSIC", padsOnTop = false, editorScale = 1.0f, padsScale = 1.0f),
    LIVE_PADS("live_pads", "LIVE PADS", padsOnTop = true, editorScale = 0.85f, padsScale = 1.25f),
    PRO_EDITOR("pro_editor", "EDITOR+", padsOnTop = false, editorScale = 1.25f, padsScale = 0.90f),
    COMPACT("compact", "COMPACT", padsOnTop = false, editorScale = 0.90f, padsScale = 0.95f)
}

enum class TopBarItemId(val id: Int, val label: String) {
    MENU(0, "MENU"),
    BRAND(1, "PF"),
    UNDO(2, "UNDO"),
    REDO(3, "REDO"),
    PLAY_MODE(4, "PAT"),
    BPM(5, "BPM"),
    MREC(6, "MREC"),
    REC(7, "REC"),
    PLAY(8, "PLAY"),
    STOP(9, "STOP"),
    SETTINGS(10, "CFG");

    companion object {
        fun fromId(id: Int): TopBarItemId? = entries.firstOrNull { it.id == id }
    }
}

@Immutable
data class ModularLayoutState(
    val panels: List<ModularPanelSpec> = defaultModularPanels(),
    val snapEnabled: Boolean = true,
    val snapGridDp: Float = 8f,
    val activePresetId: String = ModularLayoutPreset.CLASSIC.id,
    val tabOrder: List<Int> = DEFAULT_TAB_ORDER,
    val padSlotOrder: List<Int> = DEFAULT_PAD_SLOT_ORDER,
    val padSizes: Map<Int, Float> = emptyMap(),
    val sequencerBlockOrder: List<Int> = DEFAULT_SEQ_BLOCK_ORDER,
    val topBarOrder: List<Int> = DEFAULT_TOP_BAR_ORDER,
    val topBarOnBottom: Boolean = false,
    val topBarFloating: Boolean = false,
    val topBarPosXFrac: Float = 0.0f,
    val topBarPosYFrac: Float = 0.0f,
    val topBarWidthFrac: Float = 1.0f,
    val topBarScale: Float = 1.0f,
    val sampleSideBySide: Boolean = false,
    val padActionsPosXFrac: Float = 0.50f,
    val padActionsPosYFrac: Float = 0.08f,
    // Independent Sequence workspace state (editing SAMPLE never mutates SEQUENCE and vice versa)
    val seqPadSlotOrder: List<Int> = DEFAULT_PAD_SLOT_ORDER,
    val seqPadSizes: Map<Int, Float> = emptyMap(),
    val seqSnapEnabled: Boolean = true,
    val seqActivePresetId: String = ModularLayoutPreset.CLASSIC.id,
    // Floating visualizer widgets managed inside Layout Edit Mode
    val visualizerWidgets: VisualizerWidgetConfig = VisualizerWidgetConfig()
) {
    val padsOnTop: Boolean
        get() = (panels.firstOrNull { it.id == ModularPanelId.PADS }?.order ?: 1) <
            (panels.firstOrNull { it.id == ModularPanelId.EDITOR }?.order ?: 0)

    fun specFor(id: ModularPanelId): ModularPanelSpec =
        panels.firstOrNull { it.id == id } ?: ModularPanelSpec(id = id, order = id.ordinal)

    fun panelsForWorkspace(tab: WorkspaceLayoutTab): List<ModularPanelSpec> =
        panels.filter { it.id.workspace == tab }.sortedBy { it.order }

    fun snapEnabledFor(tab: WorkspaceLayoutTab): Boolean =
        if (tab == WorkspaceLayoutTab.SEQUENCE) seqSnapEnabled else snapEnabled

    fun padSlotOrderFor(tab: WorkspaceLayoutTab): List<Int> =
        if (tab == WorkspaceLayoutTab.SEQUENCE) seqPadSlotOrder else padSlotOrder

    fun padSizesFor(tab: WorkspaceLayoutTab): Map<Int, Float> =
        if (tab == WorkspaceLayoutTab.SEQUENCE) seqPadSizes else padSizes

    fun padSizeFor(padIndex: Int): Float =
        (padSizes[padIndex] ?: 1.0f).coerceIn(MIN_PAD_SIZE_SCALE, MAX_PAD_SIZE_SCALE)

    fun padIndexAtVisualSlot(bankOffset: Int, visualSlotInBank: Int): Int {
        val globalSlot = (bankOffset + visualSlotInBank).coerceIn(0, padSlotOrder.lastIndex)
        return padSlotOrder.getOrElse(globalSlot) { globalSlot }
    }
}

const val MIN_VISUALIZER_SCALE = 0.65f
const val MAX_VISUALIZER_SCALE = 1.65f
const val MIN_VISUALIZER_OPACITY = 0.10f
const val MAX_VISUALIZER_OPACITY = 1.00f
val ALLOWED_OSCILLOSCOPE_SPEEDS: List<Int> = listOf(1, 2, 3, 5, 6)
val ALLOWED_OSCILLOSCOPE_FPS: List<Int> = listOf(30, 60)

@Immutable
data class VisualizerWidgetConfig(
    val vectorscopeEnabled: Boolean = false,
    val vectorscopeOpacity: Float = 0.72f,
    val vectorscopePosXFrac: Float = 0.04f,
    val vectorscopePosYFrac: Float = 0.18f,
    val vectorscopeScale: Float = 1.0f,
    val vectorscopePinned: Boolean = false,
    val oscilloscopeEnabled: Boolean = false,
    val oscilloscopeSpeedX: Int = 2,
    val oscilloscopeFps: Int = 60,
    val oscilloscopePosXFrac: Float = 0.54f,
    val oscilloscopePosYFrac: Float = 0.18f,
    val oscilloscopeScale: Float = 1.0f,
    val oscilloscopePinned: Boolean = false
)

/**
 * Floating Vectorscope & Oscilloscope widgets are ONLY shown on:
 * - Sample (`0`)
 * - Mixer (`2`)
 * - Timeline (`3`)
 * Automatically hidden on Sequencer (`1`), Browser (`4`), Mixdown (`5`), and Import (`6`).
 */
fun shouldShowVisualizerWidgets(activeBottomTab: Int): Boolean =
    activeBottomTab == 0 || activeBottomTab == 2 || activeBottomTab == 3

fun sanitizeVisualizerWidgetConfig(cfg: VisualizerWidgetConfig): VisualizerWidgetConfig {
    val safeSpeed = if (cfg.oscilloscopeSpeedX in ALLOWED_OSCILLOSCOPE_SPEEDS) {
        cfg.oscilloscopeSpeedX
    } else {
        ALLOWED_OSCILLOSCOPE_SPEEDS.minByOrNull { abs(it - cfg.oscilloscopeSpeedX) } ?: 2
    }
    val safeFps = if (cfg.oscilloscopeFps in ALLOWED_OSCILLOSCOPE_FPS) cfg.oscilloscopeFps else 60
    return cfg.copy(
        vectorscopeOpacity = cfg.vectorscopeOpacity.coerceIn(MIN_VISUALIZER_OPACITY, MAX_VISUALIZER_OPACITY),
        vectorscopePosXFrac = cfg.vectorscopePosXFrac.coerceIn(0f, 1f),
        vectorscopePosYFrac = cfg.vectorscopePosYFrac.coerceIn(0f, 1f),
        vectorscopeScale = cfg.vectorscopeScale.coerceIn(MIN_VISUALIZER_SCALE, MAX_VISUALIZER_SCALE),
        oscilloscopeSpeedX = safeSpeed,
        oscilloscopeFps = safeFps,
        oscilloscopePosXFrac = cfg.oscilloscopePosXFrac.coerceIn(0f, 1f),
        oscilloscopePosYFrac = cfg.oscilloscopePosYFrac.coerceIn(0f, 1f),
        oscilloscopeScale = cfg.oscilloscopeScale.coerceIn(MIN_VISUALIZER_SCALE, MAX_VISUALIZER_SCALE)
    )
}

fun toggleVectorscopeWidget(state: ModularLayoutState): ModularLayoutState =
    state.copy(visualizerWidgets = state.visualizerWidgets.copy(vectorscopeEnabled = !state.visualizerWidgets.vectorscopeEnabled))

fun setVectorscopeOpacity(state: ModularLayoutState, opacity: Float): ModularLayoutState =
    state.copy(visualizerWidgets = sanitizeVisualizerWidgetConfig(state.visualizerWidgets.copy(vectorscopeOpacity = opacity)))

fun setVectorscopePlacement(state: ModularLayoutState, xFrac: Float, yFrac: Float, scale: Float): ModularLayoutState =
    state.copy(
        visualizerWidgets = sanitizeVisualizerWidgetConfig(
            state.visualizerWidgets.copy(vectorscopePosXFrac = xFrac, vectorscopePosYFrac = yFrac, vectorscopeScale = scale)
        )
    )

fun toggleVectorscopePinned(state: ModularLayoutState): ModularLayoutState =
    state.copy(visualizerWidgets = state.visualizerWidgets.copy(vectorscopePinned = !state.visualizerWidgets.vectorscopePinned))

fun toggleOscilloscopeWidget(state: ModularLayoutState): ModularLayoutState =
    state.copy(visualizerWidgets = state.visualizerWidgets.copy(oscilloscopeEnabled = !state.visualizerWidgets.oscilloscopeEnabled))

fun setOscilloscopeSpeed(state: ModularLayoutState, speedX: Int): ModularLayoutState =
    state.copy(visualizerWidgets = sanitizeVisualizerWidgetConfig(state.visualizerWidgets.copy(oscilloscopeSpeedX = speedX)))

fun setOscilloscopeFps(state: ModularLayoutState, fps: Int): ModularLayoutState =
    state.copy(visualizerWidgets = sanitizeVisualizerWidgetConfig(state.visualizerWidgets.copy(oscilloscopeFps = fps)))

fun setOscilloscopePlacement(state: ModularLayoutState, xFrac: Float, yFrac: Float, scale: Float): ModularLayoutState =
    state.copy(
        visualizerWidgets = sanitizeVisualizerWidgetConfig(
            state.visualizerWidgets.copy(oscilloscopePosXFrac = xFrac, oscilloscopePosYFrac = yFrac, oscilloscopeScale = scale)
        )
    )

fun toggleOscilloscopePinned(state: ModularLayoutState): ModularLayoutState =
    state.copy(visualizerWidgets = state.visualizerWidgets.copy(oscilloscopePinned = !state.visualizerWidgets.oscilloscopePinned))

fun toggleSnapForTab(state: ModularLayoutState, tab: WorkspaceLayoutTab): ModularLayoutState =
    if (tab == WorkspaceLayoutTab.SEQUENCE) {
        state.copy(seqSnapEnabled = !state.seqSnapEnabled)
    } else {
        state.copy(snapEnabled = !state.snapEnabled)
    }

const val MIN_PAD_SIZE_SCALE = 0.72f
const val MAX_PAD_SIZE_SCALE = 1.45f
const val MIN_PANEL_HEIGHT_WEIGHT = 0.50f
const val MAX_PANEL_HEIGHT_WEIGHT = 1.80f
const val MIN_PANEL_WIDTH_SCALE = 0.55f
const val MAX_PANEL_WIDTH_SCALE = 1.00f
const val MIN_TOP_BAR_WIDTH_FRAC = 0.30f
const val MAX_TOP_BAR_WIDTH_FRAC = 1.00f
const val MIN_TOP_BAR_SCALE = 0.55f
const val MAX_TOP_BAR_SCALE = 1.25f
val DEFAULT_TAB_ORDER: List<Int> = listOf(0, 1, 2, 3, 4, 5, 6)
val DEFAULT_TOP_BAR_ORDER: List<Int> = TopBarItemId.entries.map { it.id }
val DEFAULT_PAD_SLOT_ORDER: List<Int> = (0 until 64).toList()
val DEFAULT_SEQ_BLOCK_ORDER: List<Int> = (0 until 24).toList()

fun clampGridSize(scale: Float): Float =
    scale.coerceIn(MIN_PAD_SIZE_SCALE, MAX_PAD_SIZE_SCALE)

/**
 * Magnetically reflows pads inside a 16-pad bank when a pad is dragged to a new visual slot.
 * Neighbors shift cleanly with zero overlap.
 */
fun reorderPadMagneticSlot(
    state: ModularLayoutState,
    bankOffset: Int,
    srcPadIndex: Int,
    targetVisualSlotInBank: Int
): ModularLayoutState {
    val safeOffset = (bankOffset / 16).coerceIn(0, 3) * 16
    val bankPads = (safeOffset until safeOffset + 16)
        .map { state.padSlotOrder.getOrElse(it) { it } }
        .toMutableList()
    val srcPos = bankPads.indexOf(srcPadIndex)
    val dstPos = targetVisualSlotInBank.coerceIn(0, 15)
    if (srcPos < 0 || srcPos == dstPos) return state
    val moving = bankPads.removeAt(srcPos)
    bankPads.add(dstPos, moving)
    val nextOrder = state.padSlotOrder.toMutableList()
    for (i in 0 until 16) {
        nextOrder[safeOffset + i] = bankPads[i]
    }
    return state.copy(padSlotOrder = nextOrder, activePresetId = "custom")
}

fun reorderPadMagneticSlotForTab(
    state: ModularLayoutState,
    tab: WorkspaceLayoutTab,
    bankOffset: Int,
    srcPadIndex: Int,
    targetVisualSlotInBank: Int
): ModularLayoutState {
    val sourceOrder = state.padSlotOrderFor(tab)
    val safeOffset = (bankOffset / 16).coerceIn(0, 3) * 16
    val bankPads = (safeOffset until safeOffset + 16)
        .map { sourceOrder.getOrElse(it) { it } }
        .toMutableList()
    val srcPos = bankPads.indexOf(srcPadIndex)
    val dstPos = targetVisualSlotInBank.coerceIn(0, 15)
    if (srcPos < 0 || srcPos == dstPos) return state
    val moving = bankPads.removeAt(srcPos)
    bankPads.add(dstPos, moving)
    val nextOrder = sourceOrder.toMutableList()
    for (i in 0 until 16) {
        nextOrder[safeOffset + i] = bankPads[i]
    }
    return if (tab == WorkspaceLayoutTab.SEQUENCE) {
        state.copy(seqPadSlotOrder = nextOrder, seqActivePresetId = "custom")
    } else {
        state.copy(padSlotOrder = nextOrder, activePresetId = "custom")
    }
}

fun resizePadInLayoutForTab(
    state: ModularLayoutState,
    tab: WorkspaceLayoutTab,
    padIndex: Int,
    newScale: Float
): ModularLayoutState {
    val clamped = clampGridSize(newScale)
    val nextSizes = state.padSizesFor(tab).toMutableMap()
    if (abs(clamped - 1.0f) < 0.02f) {
        nextSizes.remove(padIndex)
    } else {
        nextSizes[padIndex] = clamped
    }
    return if (tab == WorkspaceLayoutTab.SEQUENCE) {
        state.copy(seqPadSizes = nextSizes, seqActivePresetId = "custom")
    } else {
        state.copy(padSizes = nextSizes, activePresetId = "custom")
    }
}

/**
 * Updates an individual pad's pinched grid scale with clamped bounds (SAMPLE workspace).
 */
fun resizePadInLayout(
    state: ModularLayoutState,
    padIndex: Int,
    newScale: Float
): ModularLayoutState = resizePadInLayoutForTab(state, WorkspaceLayoutTab.SAMPLE, padIndex, newScale)

/**
 * Magnetically reorders sequencer/pattern blocks without overlap.
 */
fun reorderSequencerBlock(
    state: ModularLayoutState,
    srcBlockIndex: Int,
    targetVisualPos: Int
): ModularLayoutState {
    val list = if (state.sequencerBlockOrder.size == 24) {
        state.sequencerBlockOrder.toMutableList()
    } else {
        DEFAULT_SEQ_BLOCK_ORDER.toMutableList()
    }
    val from = list.indexOf(srcBlockIndex)
    val to = targetVisualPos.coerceIn(0, list.lastIndex)
    if (from < 0 || from == to) return state
    val item = list.removeAt(from)
    list.add(to, item)
    return state.copy(sequencerBlockOrder = list, activePresetId = "custom")
}

/**
 * Reorders the mode tab bar (`tabOrder`) cleanly when a user long-press drags a tab.
 */
fun reorderTabBar(
    state: ModularLayoutState,
    tabId: Int,
    targetVisualIndex: Int
): ModularLayoutState {
    val list = if (state.tabOrder.size == DEFAULT_TAB_ORDER.size && state.tabOrder.toSet() == DEFAULT_TAB_ORDER.toSet()) {
        state.tabOrder.toMutableList()
    } else {
        DEFAULT_TAB_ORDER.toMutableList()
    }
    val from = list.indexOf(tabId)
    val to = targetVisualIndex.coerceIn(0, list.lastIndex)
    if (from < 0 || from == to) return state
    val moved = list.removeAt(from)
    list.add(to, moved)
    return state.copy(tabOrder = list, activePresetId = "custom")
}

/**
 * Magnetically reorders any item inside the transport TopBar (Menu, Brand, Undo, Redo,
 * PAT/SONG, BPM, M-REC, REC, PLAY, STOP, Settings) left-to-right with zero overlap.
 */
fun reorderTopBarItem(
    state: ModularLayoutState,
    itemId: Int,
    targetVisualIndex: Int
): ModularLayoutState {
    val list = if (state.topBarOrder.size == DEFAULT_TOP_BAR_ORDER.size && state.topBarOrder.toSet() == DEFAULT_TOP_BAR_ORDER.toSet()) {
        state.topBarOrder.toMutableList()
    } else {
        DEFAULT_TOP_BAR_ORDER.toMutableList()
    }
    val from = list.indexOf(itemId)
    val to = targetVisualIndex.coerceIn(0, list.lastIndex)
    if (from < 0 || from == to) return state
    val moved = list.removeAt(from)
    list.add(to, moved)
    return state.copy(topBarOrder = list, activePresetId = "custom")
}

/**
 * Docks the transport TopBar at the top (`false`) or bottom (`true`) of the workspace.
 */
fun setTopBarOnBottom(
    state: ModularLayoutState,
    onBottom: Boolean
): ModularLayoutState {
    if (state.topBarOnBottom == onBottom && !state.topBarFloating) return state
    return state.copy(
        topBarOnBottom = onBottom,
        topBarFloating = false,
        topBarPosXFrac = 0f,
        topBarPosYFrac = if (onBottom) 1f else 0f,
        topBarWidthFrac = 1f,
        topBarScale = 1f,
        activePresetId = "custom"
    )
}

enum class TopBarDropZone {
    DOCK_TOP,
    DOCK_BOTTOM,
    FLOATING
}

/**
 * Resolves whether a dragged TopBar should magnetically dock at the top rail,
 * dock cleanly at the bottom rail (with full-width reflow and zero overlap),
 * or remain a free-floating mini pill.
 */
fun resolveTopBarDropZone(
    xFrac: Float,
    yFrac: Float,
    widthFrac: Float,
    scale: Float,
    snapEnabled: Boolean,
    dockingFromBar: Boolean = false
): TopBarDropZone {
    val edgeThreshold = if (snapEnabled) 0.16f else 0.08f
    val y = yFrac.coerceIn(0f, 1f)
    val wideEnoughToDock = dockingFromBar || widthFrac >= 0.70f || (snapEnabled && scale >= 0.85f && xFrac in 0.0f..0.30f)
    return when {
        wideEnoughToDock && y <= edgeThreshold -> TopBarDropZone.DOCK_TOP
        wideEnoughToDock && y >= (1f - edgeThreshold) -> TopBarDropZone.DOCK_BOTTOM
        else -> TopBarDropZone.FLOATING
    }
}

/**
 * Magnetically moves a SAMPLE workspace module (`EDITOR` or `PADS`) in BOTH X and Y:
 * horizontal drags switch into a clean side-by-side 2-column Row (`left`/`right`);
 * vertical drags switch into a clean stacked 2-row Column (`top`/`bottom`).
 * Zero overlap guaranteed, and exact placement survives pressing DONE.
 */
fun applySampleModuleDrop(
    state: ModularLayoutState,
    draggedPanel: ModularPanelId,
    dxPx: Float,
    dyPx: Float,
    thresholdPx: Float
): ModularLayoutState {
    if (draggedPanel != ModularPanelId.EDITOR && draggedPanel != ModularPanelId.PADS) return state
    val otherPanel = if (draggedPanel == ModularPanelId.EDITOR) ModularPanelId.PADS else ModularPanelId.EDITOR
    val ax = abs(dxPx)
    val ay = abs(dyPx)
    if (maxOf(ax, ay) < thresholdPx) return state

    val horizontal = ax > ay * 1.05f
    val putDraggedFirst = if (horizontal) dxPx < 0f else dyPx < 0f
    val nextPanels = state.panels.map { spec ->
        when (spec.id) {
            draggedPanel -> spec.copy(order = if (putDraggedFirst) 0 else 1, offsetX = 0f, offsetY = 0f)
            otherPanel -> spec.copy(order = if (putDraggedFirst) 1 else 0, offsetX = 0f, offsetY = 0f)
            else -> spec
        }
    }
    return state.copy(
        panels = nextPanels,
        sampleSideBySide = horizontal,
        activePresetId = "custom"
    )
}

/**
 * Sets free-floating 2D position (normalized `[0..1]` within viewport slack),
 * width fraction (`0.30..1.00`), and GPU visual scale (`0.55..1.25`) for the transport bar.
 * When `snapEnabled` is true, strongly snaps near screen edges (8%) or center (6%).
 */
fun setTopBarFreePlacement(
    state: ModularLayoutState,
    floating: Boolean,
    xFrac: Float,
    yFrac: Float,
    widthFrac: Float,
    scale: Float
): ModularLayoutState {
    fun snapEdge(v: Float): Float {
        val c = v.coerceIn(0f, 1f)
        if (!state.snapEnabled) return c
        return when {
            c < 0.08f -> 0f
            c > 0.92f -> 1f
            abs(c - 0.5f) < 0.06f -> 0.5f
            else -> c
        }
    }
    val w = widthFrac.coerceIn(MIN_TOP_BAR_WIDTH_FRAC, MAX_TOP_BAR_WIDTH_FRAC)
    val s = scale.coerceIn(MIN_TOP_BAR_SCALE, MAX_TOP_BAR_SCALE)
    val snappedW = if (state.snapEnabled) ((w * 20f).roundToInt() / 20f).coerceIn(MIN_TOP_BAR_WIDTH_FRAC, MAX_TOP_BAR_WIDTH_FRAC) else w
    val snappedS = if (state.snapEnabled) ((s * 20f).roundToInt() / 20f).coerceIn(MIN_TOP_BAR_SCALE, MAX_TOP_BAR_SCALE) else s
    return state.copy(
        topBarFloating = floating,
        topBarPosXFrac = snapEdge(xFrac),
        topBarPosYFrac = snapEdge(yFrac),
        topBarWidthFrac = snappedW,
        topBarScale = snappedS,
        activePresetId = "custom"
    )
}

/**
 * Resets the transport bar back to full-width docked at the top with default item order.
 */
fun setPadActionsPosition(
    state: ModularLayoutState,
    xFrac: Float,
    yFrac: Float
): ModularLayoutState {
    fun snapClamp(v: Float): Float {
        val c = v.coerceIn(0f, 1f)
        if (!state.snapEnabled) return c
        return when {
            c < 0.06f -> 0f
            c > 0.94f -> 1f
            abs(c - 0.5f) < 0.05f -> 0.5f
            else -> ((c * 20f).roundToInt() / 20f).coerceIn(0f, 1f)
        }
    }
    return state.copy(
        padActionsPosXFrac = snapClamp(xFrac),
        padActionsPosYFrac = snapClamp(yFrac),
        activePresetId = "custom"
    )
}

fun resetTopBarFreePlacement(state: ModularLayoutState): ModularLayoutState =
    state.copy(
        topBarOrder = DEFAULT_TOP_BAR_ORDER,
        topBarOnBottom = false,
        topBarFloating = false,
        topBarPosXFrac = 0f,
        topBarPosYFrac = 0f,
        topBarWidthFrac = 1f,
        topBarScale = 1f,
        activePresetId = "custom"
    )

fun defaultModularPanels(): List<ModularPanelSpec> = listOf(
    ModularPanelSpec(id = ModularPanelId.EDITOR, order = 0, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.PADS, order = 1, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.BANK_BAR, order = 2, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.SEQ_TOOLBAR, order = 0, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.SEQ_GRID, order = 1, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.SEQ_PADS, order = 2, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.SEQ_BANK_BAR, order = 3, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.MIX_HEADER, order = 0, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.MIX_STRIPS, order = 1, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.MIX_MASTER, order = 2, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.TL_RULER, order = 0, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.TL_LANES, order = 1, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.TL_INSPECTOR, order = 2, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.BR_RECENTS, order = 0, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.BR_LIST, order = 1, heightWeight = 1.0f),
    ModularPanelSpec(id = ModularPanelId.BR_PREVIEW, order = 2, heightWeight = 1.0f)
)

/**
 * Pure magnetic snap helper: rounds raw dp delta to nearest [gridDp] increment when enabled.
 */
fun snapDpToGrid(valueDp: Float, gridDp: Float = 8f, enabled: Boolean = true): Float {
    if (!enabled || gridDp <= 0.1f) return valueDp
    return ((valueDp / gridDp).roundToInt() * gridDp)
}

/**
 * Swaps the vertical order of EDITOR and PADS panels cleanly (legacy shortcut).
 */
fun toggleModularPanelOrder(state: ModularLayoutState): ModularLayoutState {
    val editorSpec = state.panels.firstOrNull { it.id == ModularPanelId.EDITOR } ?: return state
    val padsSpec = state.panels.firstOrNull { it.id == ModularPanelId.PADS } ?: return state
    val next = state.panels.map { spec ->
        when (spec.id) {
            ModularPanelId.EDITOR -> spec.copy(order = padsSpec.order)
            ModularPanelId.PADS -> spec.copy(order = editorSpec.order)
            else -> spec
        }
    }
    return state.copy(panels = next, activePresetId = "custom")
}

/**
 * Cycles or swaps the order of modules inside ANY workspace tab (Sample, Sequence, Mix, Timeline, Browser).
 */
fun swapWorkspaceTopPanels(state: ModularLayoutState, tab: WorkspaceLayoutTab): ModularLayoutState {
    val ws = state.panelsForWorkspace(tab)
    if (ws.size < 2) return state
    val rotatedOrders = ws.map { it.order }.let { orders -> orders.drop(1) + orders.first() }
    val orderMap = ws.mapIndexed { idx, spec -> spec.id to rotatedOrders[idx] }.toMap()
    val next = state.panels.map { spec ->
        val newOrder = orderMap[spec.id]
        if (newOrder != null) spec.copy(order = newOrder) else spec
    }
    return state.copy(panels = next, activePresetId = "custom")
}

const val MAX_FREE_OFFSET_X_DP = 260f
const val MAX_FREE_OFFSET_Y_DP = 320f

/**
 * Sets a module's free-floating X/Y offset (in dp) without snapping or swapping slots.
 * Persists across pressing DONE and app restarts.
 */
fun setModularPanelFreeOffset(
    state: ModularLayoutState,
    id: ModularPanelId,
    offsetXDp: Float,
    offsetYDp: Float
): ModularLayoutState {
    val clampedX = offsetXDp.coerceIn(-MAX_FREE_OFFSET_X_DP, MAX_FREE_OFFSET_X_DP)
    val clampedY = offsetYDp.coerceIn(-MAX_FREE_OFFSET_Y_DP, MAX_FREE_OFFSET_Y_DP)
    val wsSnap = state.snapEnabledFor(id.workspace)
    val next = state.panels.map { spec ->
        if (spec.id != id) spec
        else spec.copy(
            offsetX = if (wsSnap) 0f else clampedX,
            offsetY = if (wsSnap) 0f else clampedY
        )
    }
    return if (id.workspace == WorkspaceLayoutTab.SEQUENCE) {
        state.copy(panels = next, seqActivePresetId = "custom")
    } else {
        state.copy(panels = next, activePresetId = "custom")
    }
}

/**
 * Directly sets a module's width & height scale (used by finger pinch & corner drag),
 * snapping cleanly to 5% magnetic increments when enabled and preserving free offsets
 * when FREE mode (`!state.snapEnabledFor(workspace)`) is active.
 */
fun setModularPanelSize(
    state: ModularLayoutState,
    id: ModularPanelId,
    widthScale: Float,
    heightWeight: Float
): ModularLayoutState {
    val wsSnap = state.snapEnabledFor(id.workspace)
    val next = state.panels.map { spec ->
        if (spec.id != id) spec
        else {
            val rawW = widthScale.coerceIn(MIN_PANEL_WIDTH_SCALE, MAX_PANEL_WIDTH_SCALE)
            val rawH = heightWeight.coerceIn(MIN_PANEL_HEIGHT_WEIGHT, MAX_PANEL_HEIGHT_WEIGHT)
            val snapW = if (wsSnap) ((rawW * 20f).roundToInt() / 20f) else rawW
            val snapH = if (wsSnap) ((rawH * 20f).roundToInt() / 20f) else rawH
            spec.copy(
                widthScale = snapW.coerceIn(MIN_PANEL_WIDTH_SCALE, MAX_PANEL_WIDTH_SCALE),
                heightWeight = snapH.coerceIn(MIN_PANEL_HEIGHT_WEIGHT, MAX_PANEL_HEIGHT_WEIGHT),
                offsetX = if (wsSnap) 0f else spec.offsetX,
                offsetY = if (wsSnap) 0f else spec.offsetY
            )
        }
    }
    return if (id.workspace == WorkspaceLayoutTab.SEQUENCE) {
        state.copy(panels = next, seqActivePresetId = "custom")
    } else {
        state.copy(panels = next, activePresetId = "custom")
    }
}

/**
 * Resizes a panel's height weight within safe ergonomic bounds and optional magnetic step snap.
 */
fun adjustModularPanelHeightWeight(
    state: ModularLayoutState,
    id: ModularPanelId,
    delta: Float
): ModularLayoutState {
    val cur = state.specFor(id)
    return setModularPanelSize(state, id, cur.widthScale, cur.heightWeight + delta)
}

/**
 * Resizes a panel's horizontal width scale with optional magnetic step snap.
 */
fun adjustModularPanelWidthScale(
    state: ModularLayoutState,
    id: ModularPanelId,
    delta: Float
): ModularLayoutState {
    val cur = state.specFor(id)
    return setModularPanelSize(state, id, cur.widthScale + delta, cur.heightWeight)
}

/**
 * Moves a panel offset with magnetic grid snapping, clamped to avoid losing panels off-screen.
 */
fun nudgeModularPanelOffset(
    state: ModularLayoutState,
    id: ModularPanelId,
    dxDp: Float,
    dyDp: Float
): ModularLayoutState {
    val next = state.panels.map { spec ->
        if (spec.id != id) spec
        else {
            val nx = snapDpToGrid((spec.offsetX + dxDp).coerceIn(-64f, 64f), state.snapGridDp, state.snapEnabled)
            val ny = snapDpToGrid((spec.offsetY + dyDp).coerceIn(-48f, 48f), state.snapGridDp, state.snapEnabled)
            spec.copy(offsetX = nx, offsetY = ny)
        }
    }
    return state.copy(panels = next, activePresetId = "custom")
}

fun applyModularLayoutPreset(preset: ModularLayoutPreset, snapEnabled: Boolean = true): ModularLayoutState {
    val base = defaultModularPanels().map { spec ->
        when (spec.id) {
            ModularPanelId.EDITOR -> spec.copy(
                order = if (preset.padsOnTop) 1 else 0,
                heightWeight = preset.editorScale
            )
            ModularPanelId.PADS -> spec.copy(
                order = if (preset.padsOnTop) 0 else 1,
                heightWeight = preset.padsScale
            )
            ModularPanelId.MIX_STRIPS, ModularPanelId.TL_LANES ->
                if (preset == ModularLayoutPreset.COMPACT) spec.copy(heightWeight = 0.90f) else spec
            else -> spec
        }
    }
    return ModularLayoutState(
        panels = base,
        snapEnabled = snapEnabled,
        activePresetId = preset.id
    )
}

fun resetWorkspaceLayout(state: ModularLayoutState, tab: WorkspaceLayoutTab): ModularLayoutState {
    val defaults = defaultModularPanels().associateBy { it.id }
    val next = state.panels.map { spec ->
        if (spec.id.workspace == tab) defaults[spec.id] ?: spec else spec
    }
    return when (tab) {
        WorkspaceLayoutTab.SAMPLE -> state.copy(
            panels = next,
            padSlotOrder = DEFAULT_PAD_SLOT_ORDER,
            padSizes = emptyMap(),
            sampleSideBySide = false,
            snapEnabled = true,
            activePresetId = "custom"
        )
        WorkspaceLayoutTab.SEQUENCE -> state.copy(
            panels = next,
            sequencerBlockOrder = DEFAULT_SEQ_BLOCK_ORDER,
            seqPadSlotOrder = DEFAULT_PAD_SLOT_ORDER,
            seqPadSizes = emptyMap(),
            seqSnapEnabled = true,
            seqActivePresetId = "custom"
        )
        else -> state.copy(panels = next, activePresetId = "custom")
    }
}

class ModularLayoutStore(context: Context) {
    private val prefs = context.getSharedPreferences("padforge_modular_layout", Context.MODE_PRIVATE)

    fun load(legacyPadsOnTop: Boolean = false): ModularLayoutState {
        val raw = prefs.getString("layout_json", null)
        val snap = prefs.getBoolean("snap_enabled", true)
        val presetId = prefs.getString("preset_id", ModularLayoutPreset.CLASSIC.id) ?: ModularLayoutPreset.CLASSIC.id
        val tabOrder = loadIntPermutation("tab_order_json", DEFAULT_TAB_ORDER)
        val padSlotOrder = loadIntPermutation("pad_slot_order_json", DEFAULT_PAD_SLOT_ORDER)
        val seqBlockOrder = loadIntPermutation("seq_block_order_json", DEFAULT_SEQ_BLOCK_ORDER)
        val topBarOrder = loadIntPermutation("top_bar_order_json", DEFAULT_TOP_BAR_ORDER)
        val topBarOnBottom = prefs.getBoolean("top_bar_on_bottom", false)
        val topBarFloating = prefs.getBoolean("top_bar_floating", false)
        val topBarPosXFrac = prefs.getFloat("top_bar_pos_x_frac", 0f).coerceIn(0f, 1f)
        val topBarPosYFrac = prefs.getFloat("top_bar_pos_y_frac", 0f).coerceIn(0f, 1f)
        val topBarWidthFrac = prefs.getFloat("top_bar_width_frac", 1f).coerceIn(MIN_TOP_BAR_WIDTH_FRAC, MAX_TOP_BAR_WIDTH_FRAC)
        val topBarScale = prefs.getFloat("top_bar_scale", 1f).coerceIn(MIN_TOP_BAR_SCALE, MAX_TOP_BAR_SCALE)
        val sampleSideBySide = prefs.getBoolean("sample_side_by_side", false)
        val padActionsPosXFrac = prefs.getFloat("pad_actions_pos_x_frac", 0.50f).coerceIn(0f, 1f)
        val padActionsPosYFrac = prefs.getFloat("pad_actions_pos_y_frac", 0.08f).coerceIn(0f, 1f)
        val padSizes = loadPadSizes("pad_sizes_json")
        val seqPadSlotOrder = loadIntPermutation("seq_pad_slot_order_json", DEFAULT_PAD_SLOT_ORDER)
        val seqPadSizes = loadPadSizes("seq_pad_sizes_json")
        val seqSnap = prefs.getBoolean("seq_snap_enabled", true)
        val seqPresetId = prefs.getString("seq_preset_id", ModularLayoutPreset.CLASSIC.id) ?: ModularLayoutPreset.CLASSIC.id
        val vizConfig = sanitizeVisualizerWidgetConfig(
            VisualizerWidgetConfig(
                vectorscopeEnabled = prefs.getBoolean("viz_vec_enabled", false),
                vectorscopeOpacity = prefs.getFloat("viz_vec_opacity", 0.72f),
                vectorscopePosXFrac = prefs.getFloat("viz_vec_x", 0.04f),
                vectorscopePosYFrac = prefs.getFloat("viz_vec_y", 0.18f),
                vectorscopeScale = prefs.getFloat("viz_vec_scale", 1.0f),
                vectorscopePinned = prefs.getBoolean("viz_vec_pinned", false),
                oscilloscopeEnabled = prefs.getBoolean("viz_osc_enabled", false),
                oscilloscopeSpeedX = prefs.getInt("viz_osc_speed", 2),
                oscilloscopeFps = prefs.getInt("viz_osc_fps", 60),
                oscilloscopePosXFrac = prefs.getFloat("viz_osc_x", 0.54f),
                oscilloscopePosYFrac = prefs.getFloat("viz_osc_y", 0.18f),
                oscilloscopeScale = prefs.getFloat("viz_osc_scale", 1.0f),
                oscilloscopePinned = prefs.getBoolean("viz_osc_pinned", false)
            )
        )
        if (raw.isNullOrBlank()) {
            val base = if (legacyPadsOnTop) applyModularLayoutPreset(ModularLayoutPreset.LIVE_PADS, snap)
            else ModularLayoutState(snapEnabled = snap)
            return base.copy(
                tabOrder = tabOrder,
                padSlotOrder = padSlotOrder,
                padSizes = padSizes,
                sequencerBlockOrder = seqBlockOrder,
                topBarOrder = topBarOrder,
                topBarOnBottom = topBarOnBottom,
                topBarFloating = topBarFloating,
                topBarPosXFrac = topBarPosXFrac,
                topBarPosYFrac = topBarPosYFrac,
                topBarWidthFrac = topBarWidthFrac,
                topBarScale = topBarScale,
                sampleSideBySide = sampleSideBySide,
                padActionsPosXFrac = padActionsPosXFrac,
                padActionsPosYFrac = padActionsPosYFrac,
                seqPadSlotOrder = seqPadSlotOrder,
                seqPadSizes = seqPadSizes,
                seqSnapEnabled = seqSnap,
                seqActivePresetId = seqPresetId,
                visualizerWidgets = vizConfig
            )
        }
        return runCatching {
            val arr = JSONArray(raw)
            val defaults = defaultModularPanels().associateBy { it.id }.toMutableMap()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = runCatching { ModularPanelId.valueOf(obj.optString("id")) }.getOrNull() ?: continue
                defaults[id] = ModularPanelSpec(
                    id = id,
                    order = obj.optInt("order", id.ordinal),
                    heightWeight = obj.optDouble("heightWeight", 1.0).toFloat().coerceIn(MIN_PANEL_HEIGHT_WEIGHT, MAX_PANEL_HEIGHT_WEIGHT),
                    widthScale = obj.optDouble("widthScale", 1.0).toFloat().coerceIn(MIN_PANEL_WIDTH_SCALE, MAX_PANEL_WIDTH_SCALE),
                    offsetX = obj.optDouble("offsetX", 0.0).toFloat().coerceIn(-MAX_FREE_OFFSET_X_DP, MAX_FREE_OFFSET_X_DP),
                    offsetY = obj.optDouble("offsetY", 0.0).toFloat().coerceIn(-MAX_FREE_OFFSET_Y_DP, MAX_FREE_OFFSET_Y_DP)
                )
            }
            ModularLayoutState(
                panels = defaults.values.toList(),
                snapEnabled = snap,
                activePresetId = presetId,
                tabOrder = tabOrder,
                padSlotOrder = padSlotOrder,
                padSizes = padSizes,
                sequencerBlockOrder = seqBlockOrder,
                topBarOrder = topBarOrder,
                topBarOnBottom = topBarOnBottom,
                topBarFloating = topBarFloating,
                topBarPosXFrac = topBarPosXFrac,
                topBarPosYFrac = topBarPosYFrac,
                topBarWidthFrac = topBarWidthFrac,
                topBarScale = topBarScale,
                sampleSideBySide = sampleSideBySide,
                padActionsPosXFrac = padActionsPosXFrac,
                padActionsPosYFrac = padActionsPosYFrac,
                seqPadSlotOrder = seqPadSlotOrder,
                seqPadSizes = seqPadSizes,
                seqSnapEnabled = seqSnap,
                seqActivePresetId = seqPresetId,
                visualizerWidgets = vizConfig
            )
        }.getOrDefault(
            ModularLayoutState(
                snapEnabled = snap,
                tabOrder = tabOrder,
                padSlotOrder = padSlotOrder,
                padSizes = padSizes,
                sequencerBlockOrder = seqBlockOrder,
                topBarOrder = topBarOrder,
                topBarOnBottom = topBarOnBottom,
                topBarFloating = topBarFloating,
                topBarPosXFrac = topBarPosXFrac,
                topBarPosYFrac = topBarPosYFrac,
                topBarWidthFrac = topBarWidthFrac,
                topBarScale = topBarScale,
                sampleSideBySide = sampleSideBySide,
                padActionsPosXFrac = padActionsPosXFrac,
                padActionsPosYFrac = padActionsPosYFrac,
                seqPadSlotOrder = seqPadSlotOrder,
                seqPadSizes = seqPadSizes,
                seqSnapEnabled = seqSnap,
                seqActivePresetId = seqPresetId,
                visualizerWidgets = vizConfig
            )
        )
    }

    private fun loadIntPermutation(key: String, fallback: List<Int>): List<Int> {
        val raw = prefs.getString(key, null) ?: return fallback
        return runCatching {
            val arr = JSONArray(raw)
            if (arr.length() != fallback.size) return fallback
            val out = MutableList(arr.length()) { i -> arr.optInt(i, fallback[i]) }
            if (out.toSet() == fallback.toSet()) out else fallback
        }.getOrDefault(fallback)
    }

    private fun loadPadSizes(key: String = "pad_sizes_json"): Map<Int, Float> {
        val raw = prefs.getString(key, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = LinkedHashMap<Int, Float>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val idx = k.toIntOrNull() ?: continue
                if (idx in 0 until 64) {
                    val v = obj.optDouble(k, 1.0).toFloat().coerceIn(MIN_PAD_SIZE_SCALE, MAX_PAD_SIZE_SCALE)
                    if (abs(v - 1.0f) >= 0.02f) map[idx] = v
                }
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun save(state: ModularLayoutState) {
        val arr = JSONArray()
        state.panels.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id.name)
                    put("order", p.order)
                    put("heightWeight", p.heightWeight.toDouble())
                    put("widthScale", p.widthScale.toDouble())
                    put("offsetX", p.offsetX.toDouble())
                    put("offsetY", p.offsetY.toDouble())
                }
            )
        }
        val tabArr = JSONArray().apply { state.tabOrder.forEach { put(it) } }
        val padOrderArr = JSONArray().apply { state.padSlotOrder.forEach { put(it) } }
        val seqOrderArr = JSONArray().apply { state.sequencerBlockOrder.forEach { put(it) } }
        val topBarOrderArr = JSONArray().apply { state.topBarOrder.forEach { put(it) } }
        val padSizesObj = JSONObject().apply {
            state.padSizes.forEach { (k, v) -> put(k.toString(), v.toDouble()) }
        }
        val seqPadOrderArr = JSONArray().apply { state.seqPadSlotOrder.forEach { put(it) } }
        val seqPadSizesObj = JSONObject().apply {
            state.seqPadSizes.forEach { (k, v) -> put(k.toString(), v.toDouble()) }
        }
        val viz = sanitizeVisualizerWidgetConfig(state.visualizerWidgets)
        prefs.edit()
            .putString("layout_json", arr.toString())
            .putString("tab_order_json", tabArr.toString())
            .putString("pad_slot_order_json", padOrderArr.toString())
            .putString("seq_block_order_json", seqOrderArr.toString())
            .putString("top_bar_order_json", topBarOrderArr.toString())
            .putBoolean("top_bar_on_bottom", state.topBarOnBottom)
            .putBoolean("top_bar_floating", state.topBarFloating)
            .putFloat("top_bar_pos_x_frac", state.topBarPosXFrac)
            .putFloat("top_bar_pos_y_frac", state.topBarPosYFrac)
            .putFloat("top_bar_width_frac", state.topBarWidthFrac)
            .putFloat("top_bar_scale", state.topBarScale)
            .putBoolean("sample_side_by_side", state.sampleSideBySide)
            .putFloat("pad_actions_pos_x_frac", state.padActionsPosXFrac)
            .putFloat("pad_actions_pos_y_frac", state.padActionsPosYFrac)
            .putString("pad_sizes_json", padSizesObj.toString())
            .putBoolean("snap_enabled", state.snapEnabled)
            .putString("preset_id", state.activePresetId)
            .putString("seq_pad_slot_order_json", seqPadOrderArr.toString())
            .putString("seq_pad_sizes_json", seqPadSizesObj.toString())
            .putBoolean("seq_snap_enabled", state.seqSnapEnabled)
            .putString("seq_preset_id", state.seqActivePresetId)
            .putBoolean("viz_vec_enabled", viz.vectorscopeEnabled)
            .putFloat("viz_vec_opacity", viz.vectorscopeOpacity)
            .putFloat("viz_vec_x", viz.vectorscopePosXFrac)
            .putFloat("viz_vec_y", viz.vectorscopePosYFrac)
            .putFloat("viz_vec_scale", viz.vectorscopeScale)
            .putBoolean("viz_vec_pinned", viz.vectorscopePinned)
            .putBoolean("viz_osc_enabled", viz.oscilloscopeEnabled)
            .putInt("viz_osc_speed", viz.oscilloscopeSpeedX)
            .putInt("viz_osc_fps", viz.oscilloscopeFps)
            .putFloat("viz_osc_x", viz.oscilloscopePosXFrac)
            .putFloat("viz_osc_y", viz.oscilloscopePosYFrac)
            .putFloat("viz_osc_scale", viz.oscilloscopeScale)
            .putBoolean("viz_osc_pinned", viz.oscilloscopePinned)
            .apply()
    }
}

/**
 * Minimal, non-intrusive Edit Mode top strip. All resizing & magnetic reordering happen
 * directly on the modules themselves via hold-and-drag, 2-finger pinch, and corner grips.
 */
@Composable
fun ModularLayoutToolbar(
    state: ModularLayoutState,
    onSwapOrder: () -> Unit,
    onResizePanel: (ModularPanelId, Float) -> Unit,
    onApplyPreset: (ModularLayoutPreset) -> Unit,
    onToggleSnap: () -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
    activeTab: WorkspaceLayoutTab = WorkspaceLayoutTab.SAMPLE,
    onSelectWorkspaceTab: ((WorkspaceLayoutTab) -> Unit)? = null,
    onSwapWorkspacePanels: ((WorkspaceLayoutTab) -> Unit)? = null,
    onNudgePanel: ((ModularPanelId, Float, Float) -> Unit)? = null,
    onResizeWidth: ((ModularPanelId, Float) -> Unit)? = null,
    onToggleVectorscope: (() -> Unit)? = null,
    onToggleOscilloscope: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    val corner = v.cornerRadiusDp.coerceAtLeast(3.dp)
    val tabSnap = state.snapEnabledFor(activeTab)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(corner))
            .background(v.bgPanel)
            .border(1.5.dp, v.accentPrimary, RoundedCornerShape(corner))
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("modular_layout_toolbar")
    ) {
        val compactBar = maxWidth < 360.dp || v.iconOnlyUi
        val showIcons = v.iconOnlyUi || maxWidth < 320.dp
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.padding(end = 4.dp)) {
                    Text(
                        text = if (compactBar) "EDIT" else "EDIT • ${activeTab.label}",
                        fontFamily = v.titleFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        color = v.accentPrimary,
                        maxLines = 1
                    )
                    if (!showIcons) {
                        Text(
                            text = if (compactBar) activeTab.label else "ARRASTE • PINÇA • WIDGETS",
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = v.textSecondary,
                            maxLines = 1
                        )
                    }
                }
                CompactLayoutChip(
                    label = if (tabSnap) "SNAP" else "FREE",
                    icon = if (tabSnap) Icons.Filled.GridOn else Icons.Filled.GridOff,
                    iconOnly = showIcons,
                    contentDesc = if (tabSnap) "Snap magnético ativo" else "Movimento livre",
                    active = tabSnap,
                    testTag = "layout_snap_toggle",
                    onClick = onToggleSnap
                )
                CompactLayoutChip(
                    label = "RESET",
                    icon = Icons.Filled.RestartAlt,
                    iconOnly = showIcons,
                    contentDesc = "Resetar layout",
                    active = false,
                    testTag = "layout_reset_btn",
                    onClick = onReset
                )
                CompactLayoutChip(
                    label = "DONE",
                    icon = Icons.Filled.Check,
                    iconOnly = showIcons,
                    contentDesc = "Concluir edição de layout",
                    active = true,
                    testTag = "layout_done_btn",
                    onClick = onDone
                )
            }
            if (onToggleVectorscope != null || onToggleOscilloscope != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!showIcons) {
                        Text(
                            text = "WIDGETS:",
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = v.textSecondary
                        )
                    }
                    if (onToggleVectorscope != null) {
                        CompactLayoutChip(
                            label = if (state.visualizerWidgets.vectorscopeEnabled) "VEC ON" else "+ VEC",
                            icon = Icons.Filled.Radar,
                            iconOnly = showIcons,
                            contentDesc = if (state.visualizerWidgets.vectorscopeEnabled) "Desativar Vectorscope" else "Ativar Vectorscope",
                            active = state.visualizerWidgets.vectorscopeEnabled,
                            testTag = "layout_toggle_vectorscope_btn",
                            onClick = onToggleVectorscope
                        )
                    }
                    if (onToggleOscilloscope != null) {
                        CompactLayoutChip(
                            label = if (state.visualizerWidgets.oscilloscopeEnabled) "OSC ON" else "+ OSC",
                            icon = Icons.AutoMirrored.Filled.ShowChart,
                            iconOnly = showIcons,
                            contentDesc = if (state.visualizerWidgets.oscilloscopeEnabled) "Desativar Osciloscópio" else "Ativar Osciloscópio",
                            active = state.visualizerWidgets.oscilloscopeEnabled,
                            testTag = "layout_toggle_oscilloscope_btn",
                            onClick = onToggleOscilloscope
                        )
                    }
                }
            }
        }
    }
}

/**
 * Direct-manipulation Magnetic Layout wrapper for ANY module (Sampler, Pads, Sequencer,
 * Mixer, Timeline, Browser).
 *
 * - In Play Mode (`isEditMode == false`): zero wrappers, zero overhead, zero touch interception.
 * - In Layout Edit Mode (`isEditMode == true`):
 *   1. Hold & drag the top bar vertically to magnetically swap/snap module slots (zero overlap).
 *   2. Pinch directly anywhere on the module with 2 fingers to resize width + height on the GPU.
 *   3. Drag the bottom-right L-bracket corner grip with 1 finger to resize freely with magnetic snap.
 *   4. Double-tap the corner grip to reset that module to 100% × 100%.
 */
@Composable
fun MagneticEditableModule(
    panelId: ModularPanelId,
    spec: ModularPanelSpec,
    isEditMode: Boolean,
    snapEnabled: Boolean,
    canSwapVertical: Boolean,
    onSetSize: (widthScale: Float, heightWeight: Float) -> Unit,
    onSwapOrder: () -> Unit,
    onMove2D: ((dxPx: Float, dyPx: Float, thresholdPx: Float) -> Unit)? = null,
    onSetFreeOffset: ((offsetXDp: Float, offsetYDp: Float) -> Unit)? = null,
    fillHeight: Boolean = true,
    compactSideHandle: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val hasSavedOffset = spec.offsetX != 0f || spec.offsetY != 0f
    if (!isEditMode) {
        if (hasSavedOffset) {
            Box(
                modifier = modifier.graphicsLayer {
                    translationX = with(density) { spec.offsetX.dp.toPx() }
                    translationY = with(density) { spec.offsetY.dp.toPx() }
                },
                content = content
            )
        } else {
            Box(modifier = modifier, content = content)
        }
        return
    }

    val v = LocalPadForgeVisuals.current
    val haptic = LocalHapticFeedback.current
    val swapThresholdPx = with(density) { 36.dp.toPx() }
    val savedOffsetXPx = with(density) { spec.offsetX.dp.toPx() }
    val savedOffsetYPx = with(density) { spec.offsetY.dp.toPx() }
    val maxFreePxX = with(density) { MAX_FREE_OFFSET_X_DP.dp.toPx() }
    val maxFreePxY = with(density) { MAX_FREE_OFFSET_Y_DP.dp.toPx() }
    val corner = v.cornerRadiusDp.coerceAtLeast(3.dp)

    var dragOffsetX by remember(panelId) { mutableFloatStateOf(0f) }
    var dragOffsetY by remember(panelId) { mutableFloatStateOf(0f) }
    var isDraggingOrder by remember(panelId) { mutableStateOf(false) }

    var isResizing by remember(panelId) { mutableStateOf(false) }
    var previewScaleX by remember(panelId) { mutableFloatStateOf(1f) }
    var previewScaleY by remember(panelId) { mutableFloatStateOf(1f) }
    var pendingW by remember(panelId, spec.widthScale) { mutableFloatStateOf(spec.widthScale) }
    var pendingH by remember(panelId, spec.heightWeight) { mutableFloatStateOf(spec.heightWeight) }

    val freeModeActive = !snapEnabled && onSetFreeOffset != null
    val snapDirLabel = remember(isDraggingOrder, dragOffsetX, dragOffsetY, onMove2D, swapThresholdPx, freeModeActive, spec.offsetX, spec.offsetY, density) {
        if (!isDraggingOrder) null
        else if (freeModeActive) {
            val fxDp = with(density) { (savedOffsetXPx + dragOffsetX).toDp().value }.roundToInt()
            val fyDp = with(density) { (savedOffsetYPx + dragOffsetY).toDp().value }.roundToInt()
            "LIVRE $fxDp,$fyDp"
        } else if (onMove2D != null) {
            val ax = abs(dragOffsetX)
            val ay = abs(dragOffsetY)
            when {
                maxOf(ax, ay) < swapThresholdPx -> null
                ax > ay * 1.05f && dragOffsetX < 0f -> "← ESQ"
                ax > ay * 1.05f && dragOffsetX > 0f -> "→ DIR"
                dragOffsetY < 0f -> "↑ TOPO"
                else -> "↓ BASE"
            }
        } else if (abs(dragOffsetY) >= swapThresholdPx) {
            if (dragOffsetY < 0f) "↑ TROCAR" else "↓ TROCAR"
        } else null
    }

    val dragHandleModifier = Modifier
        .pointerInput(panelId, canSwapVertical, onMove2D != null, freeModeActive, savedOffsetXPx, savedOffsetYPx) {
            detectDragGestures(
                onDragStart = {
                    isDraggingOrder = true
                    dragOffsetX = 0f
                    dragOffsetY = 0f
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDragEnd = {
                    val fx = dragOffsetX
                    val fy = dragOffsetY
                    isDraggingOrder = false
                    dragOffsetX = 0f
                    dragOffsetY = 0f
                    if (freeModeActive) {
                        val nextXDp = with(density) { (savedOffsetXPx + fx).coerceIn(-maxFreePxX, maxFreePxX).toDp().value }
                        val nextYDp = with(density) { (savedOffsetYPx + fy).coerceIn(-maxFreePxY, maxFreePxY).toDp().value }
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSetFreeOffset?.invoke(nextXDp, nextYDp)
                    } else if (onMove2D != null && maxOf(abs(fx), abs(fy)) >= swapThresholdPx) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onMove2D(fx, fy, swapThresholdPx)
                    } else if (canSwapVertical && abs(fy) >= swapThresholdPx) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSwapOrder()
                    }
                },
                onDragCancel = {
                    isDraggingOrder = false
                    dragOffsetX = 0f
                    dragOffsetY = 0f
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    if (freeModeActive) {
                        dragOffsetX = (dragOffsetX + dragAmount.x).coerceIn(-maxFreePxX - savedOffsetXPx, maxFreePxX - savedOffsetXPx)
                        dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(-maxFreePxY - savedOffsetYPx, maxFreePxY - savedOffsetYPx)
                    } else if (onMove2D != null) {
                        dragOffsetX = (dragOffsetX + dragAmount.x).coerceIn(-220f, 220f)
                        dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(-220f, 220f)
                    } else if (canSwapVertical) {
                        dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(-160f, 160f)
                    }
                }
            )
        }
        .semantics { contentDescription = "Drag to reorder ${panelId.label}" }
        .testTag("module_drag_handle_${panelId.name.lowercase()}")

    Box(
        modifier = modifier
            .zIndex(if (isDraggingOrder || isResizing) 40f else if (hasSavedOffset) 5f else 1f)
            .graphicsLayer {
                translationX = savedOffsetXPx + dragOffsetX
                translationY = savedOffsetYPx + dragOffsetY
                scaleX = previewScaleX
                scaleY = previewScaleY
                shadowElevation = if (isDraggingOrder || isResizing) 12f else 0f
            }
            .clip(RoundedCornerShape(corner))
            .border(
                width = if (isDraggingOrder || isResizing) 2.5.dp else 1.5.dp,
                color = if (isDraggingOrder || isResizing) v.accentPrimary else v.accentSecondary.copy(alpha = 0.85f),
                shape = RoundedCornerShape(corner)
            )
            // Direct 2-finger pinch-to-resize on the GPU (ignores single-finger touches so child controls stay responsive)
            .pointerInput(panelId, spec.widthScale, spec.heightWeight, snapEnabled) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var pinchActive = false
                    var nextW = spec.widthScale
                    var nextH = spec.heightWeight
                    while (true) {
                        val evt = awaitPointerEvent(PointerEventPass.Initial)
                        val pressedCount = evt.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            val zoom = evt.calculateZoom()
                            if (abs(zoom - 1f) > 0.004f) {
                                if (!pinchActive) {
                                    pinchActive = true
                                    isResizing = true
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                nextW = (nextW * zoom).coerceIn(MIN_PANEL_WIDTH_SCALE, MAX_PANEL_WIDTH_SCALE)
                                nextH = (nextH * zoom).coerceIn(MIN_PANEL_HEIGHT_WEIGHT, MAX_PANEL_HEIGHT_WEIGHT)
                                pendingW = nextW
                                pendingH = nextH
                                previewScaleX = (nextW / spec.widthScale.coerceAtLeast(0.4f)).coerceIn(0.65f, 1.45f)
                                previewScaleY = (nextH / spec.heightWeight.coerceAtLeast(0.4f)).coerceIn(0.65f, 1.45f)
                                evt.changes.forEach { it.consume() }
                            }
                        } else if (pressedCount == 0) {
                            if (pinchActive) {
                                previewScaleX = 1f
                                previewScaleY = 1f
                                isResizing = false
                                onSetSize(nextW, nextH)
                            }
                            break
                        }
                    }
                }
            }
            .testTag("editable_module_${panelId.name.lowercase()}")
    ) {
        if (compactSideHandle) {
            // Slim horizontal bar layout (e.g. □ × ○ Δ Bank Bar): keep drag grip on the left so
            // all bank buttons stay 100% visible, clickable, and unobstructed, without inflating height.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(corner))
                        .background(if (isDraggingOrder) v.accentPrimary else v.bgPanel.copy(alpha = 0.94f))
                        .border(
                            1.dp,
                            if (isDraggingOrder) v.accentPrimary else v.accentSecondary,
                            RoundedCornerShape(corner)
                        )
                        .then(dragHandleModifier),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.DragHandle,
                            contentDescription = null,
                            tint = if (isDraggingOrder) v.onAccentPrimary else v.accentPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = snapDirLabel ?: "BANK",
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Black,
                            fontSize = 6.sp,
                            color = if (isDraggingOrder) v.onAccentPrimary else v.textSecondary,
                            maxLines = 1
                        )
                    }
                }
                Box(
                    modifier = Modifier.weight(1f),
                    content = content
                )
            }
        } else {
            // Full panel layout: place the drag handle bar cleanly ABOVE content so it never
            // covers controls like 4 BARS, waveforms, or pads.
            Column(
                modifier = if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 36.dp)
                        .background(if (isDraggingOrder) v.accentPrimary else v.bgPanel.copy(alpha = 0.94f))
                        .border(
                            width = 0.5.dp,
                            color = if (isDraggingOrder) v.accentPrimary else v.accentSecondary.copy(alpha = 0.6f)
                        )
                        .then(dragHandleModifier)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.DragHandle,
                        contentDescription = null,
                        tint = if (isDraggingOrder) v.onAccentPrimary else v.accentPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = when {
                            snapDirLabel != null -> "${panelId.label} $snapDirLabel"
                            isResizing -> "${(pendingW * 100).roundToInt()}% × ${(pendingH * 100).roundToInt()}%"
                            else -> "${panelId.label} ${(spec.widthScale * 100).roundToInt()}%×${(spec.heightWeight * 100).roundToInt()}%"
                        },
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 9.sp,
                        color = if (isDraggingOrder) v.onAccentPrimary else v.textPrimary,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = if (fillHeight) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(2.dp)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .padding(2.dp)
                    },
                    content = content
                )
            }
        }

        // Bottom-right L-bracket corner drag grip (1-finger resize, double-tap to reset 100%x100%)
        if (!compactSideHandle) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(48.dp)
                    .pointerInput(panelId, spec.widthScale, spec.heightWeight) {
                        detectTapGestures(
                            onDoubleTap = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSetSize(1.0f, 1.0f)
                            }
                        )
                    }
                    .pointerInput(panelId, spec.widthScale, spec.heightWeight, snapEnabled) {
                        var startW = spec.widthScale
                        var startH = spec.heightWeight
                        var accX = 0f
                        var accY = 0f
                        detectDragGestures(
                            onDragStart = {
                                isResizing = true
                                startW = spec.widthScale
                                startH = spec.heightWeight
                                accX = 0f
                                accY = 0f
                                pendingW = startW
                                pendingH = startH
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDragEnd = {
                                isResizing = false
                                previewScaleX = 1f
                                previewScaleY = 1f
                                onSetSize(pendingW, pendingH)
                            },
                            onDragCancel = {
                                isResizing = false
                                previewScaleX = 1f
                                previewScaleY = 1f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                accX += dragAmount.x
                                accY += dragAmount.y
                                // Smooth sensitivity tuned for phone fingers
                                val nextW = (startW + accX / 420f).coerceIn(MIN_PANEL_WIDTH_SCALE, MAX_PANEL_WIDTH_SCALE)
                                val nextH = (startH + accY / 360f).coerceIn(MIN_PANEL_HEIGHT_WEIGHT, MAX_PANEL_HEIGHT_WEIGHT)
                                pendingW = nextW
                                pendingH = nextH
                                previewScaleX = (nextW / startW.coerceAtLeast(0.4f)).coerceIn(0.65f, 1.45f)
                                previewScaleY = (nextH / startH.coerceAtLeast(0.4f)).coerceIn(0.65f, 1.45f)
                            }
                        )
                    }
                    .semantics { contentDescription = "Drag corner to resize ${panelId.label}, double tap to reset" }
                    .testTag("module_corner_resize_${panelId.name.lowercase()}"),
                contentAlignment = Alignment.BottomEnd
            ) {
                Canvas(
                    modifier = Modifier
                        .size(22.dp)
                        .padding(end = 3.dp, bottom = 3.dp)
                ) {
                    val stroke = 3.dp.toPx()
                    val col = if (isResizing) v.accentPrimary else v.accentSecondary
                    drawLine(col, Offset(size.width, 0f), Offset(size.width, size.height), strokeWidth = stroke, cap = StrokeCap.Round)
                    drawLine(col, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = stroke, cap = StrokeCap.Round)
                    drawLine(col.copy(alpha = 0.7f), Offset(size.width * 0.45f, size.height), Offset(size.width, size.height * 0.45f), strokeWidth = stroke * 0.7f, cap = StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun CompactLayoutChip(
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    iconOnly: Boolean = false,
    contentDesc: String = label
) {
    val v = LocalPadForgeVisuals.current
    val corner = v.cornerRadiusDp.coerceAtLeast(3.dp)
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(corner))
            .background(if (active) v.accentPrimary else v.bgSurface)
            .border(1.dp, if (active) v.accentPrimary else v.borderColor, RoundedCornerShape(corner))
            .clickable { onClick() }
            .padding(horizontal = if (iconOnly && icon != null) 4.dp else 8.dp)
            .semantics { contentDescription = contentDesc }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (iconOnly && icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = if (active) v.onAccentPrimary else v.textPrimary,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Text(
                text = label,
                fontFamily = v.bodyFont,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (active) v.onAccentPrimary else v.textPrimary,
                maxLines = 1
            )
        }
    }
}
