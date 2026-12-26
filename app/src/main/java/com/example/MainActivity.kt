package com.example

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import com.example.audio.AudioRouteInfo
import com.example.audio.AudioRouteMonitor
import com.example.project.PadProjectConfig
import com.example.project.ProjectManager
import com.example.project.ProjectMetadata
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import android.content.Intent
import androidx.compose.material.icons.filled.Settings
import com.example.audio.AudioDecoder
import com.example.audio.CapturedAutomationEvent
import com.example.audio.CapturedPadEvent
import com.example.audio.ConsolidationMode
import com.example.audio.DropTarget
import com.example.audio.MasterExportFormat
import com.example.audio.MasterPerformanceCaptureSession
import com.example.audio.MasterRecorderConfig
import com.example.audio.MasterTimelineCommitter
import com.example.audio.MidiFileParser
import com.example.audio.PatternConsolidatePrompt
import com.example.audio.RenderDestination
import com.example.audio.SmartBpmAnalyzer
import com.example.audio.TimelineArrangementSync
import com.example.browser.BrowserEntry
import com.example.browser.BrowserFileType
import com.example.browser.MediaFolderStore
import com.example.browser.SavedMediaRoot
import com.example.project.AutomationTargetType
import com.example.project.MixerChannelConfig
import com.example.project.MixerSlotConfig
import com.example.project.PadEqConfig
import com.example.project.PatternSlotConfig
import com.example.project.SequenceNote
import com.example.project.TimelineAutomationClip
import com.example.project.TimelineLaneConfig
import com.example.project.TimelinePatternClip
import com.example.project.TimelineTrackConfig
import com.example.project.defaultTimelineLanes
import com.example.ui.components.AutomationParamKey
import com.example.ui.components.AutomationTargetSpec
import com.example.ui.components.DarkGlassActionRow
import com.example.ui.components.DarkGlassPopupDialog
import com.example.ui.components.PopupAnchorRegistry
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.ui.input.pointer.PointerEventPass
import com.example.ui.components.AutoClipDestinationDialog
import com.example.ui.components.KoalaPadDropDialog
import com.example.ui.components.KoalaPadDropPrompt
import com.example.ui.components.LocalAutomationCreator
import com.example.ui.components.LocalAutomationRecorder
import com.example.ui.components.LocalLiveAutomationValues
import com.example.ui.components.evaluateAutomationClipsMap
import com.example.ui.components.BrowserFilter
import com.example.ui.components.MediaBrowserView
import com.example.ui.components.PendingSmartBpmFit
import com.example.ui.components.SmartBpmFitDialog
import com.example.ui.components.MixerPluginId
import com.example.ui.components.MixerView
import com.example.ui.components.ModularLayoutPreset
import com.example.ui.components.ModularLayoutStore
import com.example.ui.components.ModularLayoutToolbar
import com.example.ui.components.ModularPanelId
import com.example.ui.components.WorkspaceLayoutTab
import com.example.ui.components.MusicalScale
import com.example.ui.components.PadEditView
import com.example.ui.components.PadGrid4x4
import com.example.ui.components.PadInlineEditor
import com.example.ui.components.ParamKnob
import com.example.ui.components.ParamSlider
import com.example.ui.components.PatternBankUtils
import com.example.ui.components.PianoRollDialog
import com.example.ui.components.PlayStationBankBar
import com.example.ui.components.PlayStationGlyph
import com.example.ui.components.SequencerView
import com.example.ui.components.SynfonexView
import com.example.ui.components.LocalXyzPadLauncher
import com.example.ui.components.XyzDynamicPadPopup
import com.example.ui.components.StudioMixdownTab
import com.example.ui.components.TimelineView
import com.example.ui.components.MagneticEditableModule
import com.example.ui.components.DEFAULT_TAB_ORDER
import com.example.ui.components.DEFAULT_TOP_BAR_ORDER
import com.example.ui.components.MAX_TOP_BAR_SCALE
import com.example.ui.components.MAX_TOP_BAR_WIDTH_FRAC
import com.example.ui.components.MIN_TOP_BAR_SCALE
import com.example.ui.components.MIN_TOP_BAR_WIDTH_FRAC
import com.example.ui.components.TopBarDropZone
import com.example.ui.components.TopBarItemId
import com.example.ui.components.adjustModularPanelHeightWeight
import com.example.ui.components.adjustModularPanelWidthScale
import com.example.ui.components.applyModularLayoutPreset
import com.example.ui.components.applySampleModuleDrop
import com.example.ui.components.reorderPadMagneticSlot
import com.example.ui.components.reorderSequencerBlock
import com.example.ui.components.reorderTabBar
import com.example.ui.components.reorderTopBarItem
import com.example.ui.components.resetTopBarFreePlacement
import com.example.ui.components.resizePadInLayout
import com.example.ui.components.resolveTopBarDropZone
import com.example.ui.components.nudgeModularPanelOffset
import com.example.ui.components.resetWorkspaceLayout
import com.example.ui.components.setModularPanelFreeOffset
import com.example.ui.components.setModularPanelSize
import com.example.ui.components.setPadActionsPosition
import com.example.ui.components.setTopBarFreePlacement
import com.example.ui.components.setTopBarOnBottom
import com.example.ui.components.swapWorkspaceTopPanels
import com.example.ui.components.toggleModularPanelOrder
import com.example.ui.components.createDefaultAutomationPoints
import com.example.ui.components.defaultMasterChannel
import com.example.ui.components.defaultMixerChannels
import com.example.ui.components.effectiveAudioClipBeats
import com.example.ui.components.effectiveSampleId
import com.example.ui.components.evaluateAutomationNorm
import com.example.ui.components.padBankColor
import com.example.ui.components.padSymbolLabel
import com.example.ui.dialogs.AppSettingsDialog
import com.example.ui.dialogs.RenderExportDialog
import com.example.ui.theme.AppBackgroundLayer
import com.example.ui.theme.AppThemeStyle
import com.example.ui.theme.BgScaleMode
import com.example.ui.theme.LocalPadForgeVisuals
import com.example.ui.theme.PadSamplerTheme
import com.example.ui.theme.PastelBlue
import com.example.ui.theme.PastelMint
import com.example.ui.theme.PastelPink
import com.example.ui.theme.PastelYellow
import com.example.ui.theme.ThemePreferencesStore
import com.example.ui.theme.WallpaperStorage
import com.example.core.AppDispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private var onStopSaveAction: (() -> Unit)? = null

    fun setOnStopSaveAction(action: () -> Unit) {
        onStopSaveAction = action
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PadSamplerTheme {
                PadSamplerApp(activity = this)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        onStopSaveAction?.invoke()
    }

    override fun onDestroy() {
        super.onDestroy()
        NativeEngine.stop()
    }
}

val PAD_COLORS = listOf(
    PastelPink, PastelMint, PastelBlue, PastelYellow,
    PastelPink, PastelMint, PastelBlue, PastelYellow,
    PastelPink, PastelMint, PastelBlue, PastelYellow,
    PastelPink, PastelMint, PastelBlue, PastelYellow
)

@Immutable
data class PadUiModel(
    val index: Int,
    val isLoaded: Boolean = false,
    val name: String = "",
    val durationSec: Float = 0.0f,
    val waveform: FloatArray = FloatArray(0),
    val mode: PadMode = PadMode.ONE_SHOT,
    val pitchSemitones: Float = 0.0f,
    val gain: Float = 0.9f,
    val pan: Float = 0.0f,
    val attackMs: Float = 2.0f,
    val decayMs: Float = 250.0f,
    val sustain: Float = 1.0f,
    val releaseMs: Float = 50.0f,
    val filterCutoffHz: Float = 20000.0f,
    val filterRes: Float = 0.0f,
    val chokeGroup: Int = -1,
    val mixerChannel: Int = -1,
    val stretchEnabled: Boolean = false,
    val stretchBeats: Float = 16.0f,
    val eq: PadEqConfig = PadEqConfig(),
    val midiKeyboardMode: Boolean = false,
    val rootNote: String = "C",
    val scale: MusicalScale = MusicalScale.PENTATONIC_MINOR,
    val isSynfonex: Boolean = false,
    val synfonexPresetId: Int = 0,
    val waveformVersion: Int = 0
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PadUiModel) return false
        return index == other.index &&
                isLoaded == other.isLoaded &&
                name == other.name &&
                durationSec == other.durationSec &&
                waveform.contentEquals(other.waveform) &&
                mode == other.mode &&
                pitchSemitones == other.pitchSemitones &&
                gain == other.gain &&
                pan == other.pan &&
                attackMs == other.attackMs &&
                decayMs == other.decayMs &&
                sustain == other.sustain &&
                releaseMs == other.releaseMs &&
                filterCutoffHz == other.filterCutoffHz &&
                filterRes == other.filterRes &&
                chokeGroup == other.chokeGroup &&
                mixerChannel == other.mixerChannel &&
                stretchEnabled == other.stretchEnabled &&
                stretchBeats == other.stretchBeats &&
                eq == other.eq &&
                midiKeyboardMode == other.midiKeyboardMode &&
                rootNote == other.rootNote &&
                scale == other.scale &&
                isSynfonex == other.isSynfonex &&
                synfonexPresetId == other.synfonexPresetId &&
                waveformVersion == other.waveformVersion
    }

    override fun hashCode(): Int {
        var result = index
        result = 31 * result + isLoaded.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + durationSec.hashCode()
        result = 31 * result + waveform.contentHashCode()
        result = 31 * result + mode.hashCode()
        result = 31 * result + pitchSemitones.hashCode()
        result = 31 * result + gain.hashCode()
        result = 31 * result + pan.hashCode()
        result = 31 * result + attackMs.hashCode()
        result = 31 * result + decayMs.hashCode()
        result = 31 * result + sustain.hashCode()
        result = 31 * result + releaseMs.hashCode()
        result = 31 * result + filterCutoffHz.hashCode()
        result = 31 * result + filterRes.hashCode()
        result = 31 * result + chokeGroup
        result = 31 * result + mixerChannel
        result = 31 * result + stretchEnabled.hashCode()
        result = 31 * result + stretchBeats.hashCode()
        result = 31 * result + eq.hashCode()
        result = 31 * result + midiKeyboardMode.hashCode()
        result = 31 * result + rootNote.hashCode()
        result = 31 * result + scale.hashCode()
        result = 31 * result + isSynfonex.hashCode()
        result = 31 * result + synfonexPresetId
        result = 31 * result + waveformVersion
        return result
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PadSamplerApp(
    activity: MainActivity? = null,
    overrideRouteInfo: AudioRouteInfo? = null,
    autoStartEngine: Boolean = true
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val themeStore = remember(context) { ThemePreferencesStore(context) }
    var themeStyle by remember { mutableStateOf(themeStore.loadThemeStyle()) }
    var wp8Accent by remember { mutableStateOf(themeStore.loadWp8Accent()) }
    var liveTilesEnabled by remember { mutableStateOf(themeStore.loadLiveTilesEnabled()) }
    var bgImagePath by remember { mutableStateOf(themeStore.loadBgImagePath()) }
    var bgScaleMode by remember { mutableStateOf(themeStore.loadBgScaleMode()) }
    var bgDimAlpha by remember { mutableFloatStateOf(themeStore.loadBgDimAlpha()) }
    var uiScaleDpi by remember { mutableFloatStateOf(themeStore.loadUiScaleDpi()) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showRenderDialog by remember { mutableStateOf(false) }
    var pendingExportFile by remember { mutableStateOf<File?>(null) }

    val baseDensity = androidx.compose.ui.platform.LocalDensity.current
    val scaledDensity = remember(baseDensity, uiScaleDpi) {
        androidx.compose.ui.unit.Density(
            density = (baseDensity.density * uiScaleDpi).coerceAtLeast(1.0f),
            fontScale = baseDensity.fontScale
        )
    }

    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides scaledDensity) {
    PadSamplerTheme(
        themeStyle = themeStyle,
        wp8Accent = wp8Accent,
        liveTilesEnabled = liveTilesEnabled
    ) {
    val visuals = LocalPadForgeVisuals.current

    var isEngineRunning by remember { mutableStateOf(false) }
    var liveRouteInfo by remember { mutableStateOf(overrideRouteInfo ?: AudioRouteInfo()) }
    val audioRouteInfo = overrideRouteInfo ?: liveRouteInfo

    // Live audio telemetry polled at 30 fps
    var peakLevel by remember { mutableFloatStateOf(0.0f) }
    var peakHold by remember { mutableFloatStateOf(0.0f) }
    var cpuLoad by remember { mutableFloatStateOf(0.0f) }
    var xrunCount by remember { mutableIntStateOf(0) }
    var latencyMs by remember { mutableFloatStateOf(0.0f) }
    var sampleRate by remember { mutableIntStateOf(48000) }
    var bufferSize by remember { mutableIntStateOf(384) }
    var liveOversampling by remember { mutableIntStateOf(NativeEngine.getLiveOversampling().coerceIn(1, 2)) }
    var activeVoiceCount by remember { mutableIntStateOf(0) }

    // Controls
    var masterVolume by remember { mutableFloatStateOf(0.95f) }
    var masterMuted by remember { mutableStateOf(false) }
    var globalVelocity by remember { mutableFloatStateOf(1.0f) }

    // Import status
    var isImporting by remember { mutableStateOf(false) }
    var importStatusText by remember { mutableStateOf("") }
    var targetPadForImport by remember { mutableIntStateOf(0) }

    // Project Persistence & Kit State
    var isProjectLoading by remember { mutableStateOf(false) }
    var projectLoadingProgress by remember { mutableFloatStateOf(0.0f) }
    var projectLoadingText by remember { mutableStateOf("") }
    var showProjectDialog by remember { mutableStateOf(false) }
    var activeProjectId by remember { mutableStateOf("default") }
    var projectRefreshKey by remember { mutableIntStateOf(0) }

    // Long press action sheet & Pad Gear dark glass popup
    var contextMenuPad by remember { mutableStateOf<Int?>(null) }
    var padGearMenuTarget by remember { mutableStateOf<Int?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Parameter Inspector & Koala-style Inline Editor Selection
    var inspectorPad by remember { mutableStateOf<Int?>(null) }
    var waveEditorPad by remember { mutableStateOf<Int?>(null) }
    var selectedPadIndex by remember { mutableIntStateOf(0) }
    var activePadBank by remember { mutableIntStateOf(0) } // 0=□, 1=×, 2=○, 3=△ (16 pads each)
    var activeBottomTab by remember { mutableIntStateOf(0) } // 0=SAMPLE, 1=SEQUENCE, 2=MIXER, 3=TIMELINE, 4=BROWSER, 5=MIXDOWN
    var projectBpm by remember { mutableFloatStateOf(NativeEngine.getBpm()) }
    var mixerChannels by remember { mutableStateOf(defaultMixerChannels() + defaultMasterChannel()) }
    var timelineTracks by remember { mutableStateOf<List<TimelineTrackConfig>>(emptyList()) }
    var timelineLanes by remember { mutableStateOf(defaultTimelineLanes()) }
    var timelinePatternClips by remember { mutableStateOf<List<TimelinePatternClip>>(emptyList()) }
    var timelineAutomationClips by remember { mutableStateOf<List<TimelineAutomationClip>>(emptyList()) }
    var pendingSelectedAutoClipId by remember { mutableStateOf<String?>(null) }
    var liveAutomationValues by remember { mutableStateOf<Map<AutomationParamKey, Float>>(emptyMap()) }
    var returnToSampleAfterBrowserLoad by remember { mutableStateOf(false) }
    var timelineLoopEnabled by remember { mutableStateOf(false) }
    var timelinePlayheadBeat by remember { mutableFloatStateOf(0f) }
    var pendingTimelineInsert by remember { mutableStateOf<Pair<Float, Int>?>(null) }
    val bankTabBounds = remember { mutableStateMapOf<Int, Rect>() }
    var dragHighlightedBank by remember { mutableStateOf<Int?>(null) }
    var padDropPrompt by remember { mutableStateOf<KoalaPadDropPrompt?>(null) }
    var showPadActionBar by remember { mutableStateOf(false) }
    var copyPadMode by remember { mutableStateOf(false) }
    var copyHoldActive by remember { mutableStateOf(false) }
    var deletePadMode by remember { mutableStateOf(false) }
    var deleteSelectedPads by remember { mutableStateOf<Set<Int>>(emptySet()) }
    val effectiveCopyMode = copyPadMode || copyHoldActive

    // Koala Media Browser State (restores last opened user folder / Recents first + ALL filter)
    val initialBrowserPersisted = remember(context) { MediaFolderStore.loadLastBrowserState(context) }
    var browserRoots by remember { mutableStateOf(MediaFolderStore.loadAllRoots(context)) }
    var selectedRootId by remember {
        mutableStateOf(MediaFolderStore.resolveInitialRootId(context, browserRoots))
    }
    var browserFilter by remember {
        mutableStateOf(
            BrowserFilter.values().firstOrNull { it.name == initialBrowserPersisted.filterName }
                ?: BrowserFilter.ALL
        )
    }
    var browserLocalStack by remember {
        mutableStateOf(
            initialBrowserPersisted.localStackPaths
                .map { File(it) }
                .filter { it.exists() && it.isDirectory }
        )
    }
    var browserSafDocStack by remember {
        mutableStateOf(initialBrowserPersisted.safStack)
    }
    var pendingSmartBpmFit by remember { mutableStateOf<PendingSmartBpmFit?>(null) }
    var browserEntries by remember { mutableStateOf<List<BrowserEntry>>(emptyList()) }
    var isBrowserLoading by remember { mutableStateOf(false) }
    var activePreviewName by remember { mutableStateOf<String?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var previewLoop by remember { mutableStateOf(false) }
    var autoPreviewOnTap by remember { mutableStateOf(true) }
    var previewProgressNorm by remember { mutableFloatStateOf(0f) }

    // Layout Edit Mode & Portrait SAMPLE order persistence [5]
    val layoutPrefs = remember(context) {
        context.getSharedPreferences("padforge_layout", Context.MODE_PRIVATE)
    }
    var layoutEditMode by remember { mutableStateOf(false) }
    val modularLayoutStore = remember(context) { ModularLayoutStore(context) }
    var modularLayoutState by remember {
        mutableStateOf(modularLayoutStore.load(legacyPadsOnTop = layoutPrefs.getBoolean("pads_on_top", false)))
    }
    var layoutPadsOnTop by remember {
        mutableStateOf(modularLayoutState.padsOnTop)
    }

    // Koala Sequencer ("Casinha" 24 Pattern Bank + Piano Roll + Live Telemetry)
    var patternBank by remember { mutableStateOf(PatternBankUtils.emptyPatternBank()) }
    var activePatternIndex by remember { mutableIntStateOf(0) }
    var showPianoRoll by remember { mutableStateOf(false) }
    var patternInputMode by remember { mutableIntStateOf(0) } // 0 = PAD, 1 = ROLL
    var playbackSongMode by remember { mutableStateOf(false) } // false = PAT, true = SONG
    var showTopTransportPopup by remember { mutableStateOf(false) }
    var showMrecConfigPopup by remember { mutableStateOf(false) }
    var pendingAutoClipSpec by remember { mutableStateOf<AutomationTargetSpec?>(null) }
    var activeXyzSpec by remember { mutableStateOf<AutomationTargetSpec?>(null) }
    var seqIsPlaying by remember { mutableStateOf(NativeEngine.isPlaying()) }
    var seqIsRecording by remember { mutableStateOf(NativeEngine.isRecording()) }
    var seqMetronome by remember { mutableStateOf(NativeEngine.isMetronomeEnabled()) }
    var seqPlayheadFloat by remember { mutableFloatStateOf(0f) }
    var lastPatternVersion by remember { mutableIntStateOf(NativeEngine.getPatternVersion()) }
    val seqUndoStack = remember { mutableStateListOf<Pair<Int, List<PatternSlotConfig>>>() }
    val seqRedoStack = remember { mutableStateListOf<Pair<Int, List<PatternSlotConfig>>>() }

    // Master Live Performance Recorder + Live Timeline Event Preview State
    var masterRecorderConfig by remember { mutableStateOf(MasterRecorderConfig()) }
    var masterExportFormat by remember { mutableStateOf(MasterExportFormat.WAV_16) }
    var isMasterRecording by remember { mutableStateOf(false) }
    val masterCaptureSession = remember { MasterPerformanceCaptureSession() }
    var liveRecStartBeat by remember { mutableFloatStateOf(0f) }
    var liveRecordedNotes by remember { mutableStateOf<List<CapturedPadEvent>>(emptyList()) }
    var liveRecordedAutomations by remember { mutableStateOf<List<CapturedAutomationEvent>>(emptyList()) }
    var lastLiveRecVersion by remember { mutableIntStateOf(-1) }
    val masterTempRawFile = remember(context) { File(context.cacheDir, "zampler_master_rec_tmp.f32") }
    var draggingPatternIndex by remember { mutableStateOf<Int?>(null) }
    var patternDragRootOffset by remember { mutableStateOf(Offset.Zero) }
    var dragHighlightedPatternIndex by remember { mutableStateOf<Int?>(null) }
    var dragHighlightedPadIndex by remember { mutableStateOf<Int?>(null) }
    var patternDragHoverTab by remember { mutableStateOf<Int?>(null) }
    var showPatternTimelineDock by remember { mutableStateOf(false) }
    var patternDragTargetLane by remember { mutableStateOf<Int?>(null) }
    val patternTimelineDropBounds = remember { mutableStateMapOf<Int, Rect>() }
    val patternSlotBounds = remember { mutableStateMapOf<Int, Rect>() }
    val padCellBounds = remember { mutableStateMapOf<Int, Rect>() }
    val tabBounds = remember { mutableStateMapOf<Int, Rect>() }
    val browserPadDropBounds = remember { mutableStateMapOf<Int, Rect>() }
    val browserTimelineDropBounds = remember { mutableStateMapOf<Int, Rect>() }
    var draggingBrowserEntry by remember { mutableStateOf<BrowserEntry?>(null) }
    var browserDragRootOffset by remember { mutableStateOf(Offset.Zero) }
    var browserDragHoverTab by remember { mutableStateOf<Int?>(null) }
    var browserDragTargetPad by remember { mutableStateOf<Int?>(null) }
    var browserDragTargetLane by remember { mutableStateOf<Int?>(null) }
    var showBrowserPadDock by remember { mutableStateOf(false) }
    var showBrowserTimelineDock by remember { mutableStateOf(false) }
    var patternConsolidatePrompt by remember { mutableStateOf<PatternConsolidatePrompt?>(null) }

    // 64 Pads across 4 PlayStation banks (starts completely empty [4])
    val pads = remember {
        mutableStateMapOf<Int, PadUiModel>().apply {
            for (i in 0 until NativeEngine.NUM_PADS) {
                put(i, PadUiModel(i, isLoaded = false, name = "EMPTY"))
            }
        }
    }

    fun mergeLoadedMixerChannels(loaded: List<MixerChannelConfig>): List<MixerChannelConfig> {
        val byIdx = loaded.associateBy { it.channelIndex }
        return (defaultMixerChannels() + defaultMasterChannel()).map { defCh ->
            val loadedCh = byIdx[defCh.channelIndex] ?: return@map defCh
            val slotMap = loadedCh.slots.associateBy { it.slotIndex }
            loadedCh.copy(
                slots = defCh.slots.map { defSlot ->
                    slotMap[defSlot.slotIndex] ?: defSlot
                }
            )
        }
    }

    suspend fun saveCurrentProjectSync(
        targetDir: File = ProjectManager.getDefaultProjectDir(context),
        projectName: String = "PadForge Session"
    ) {
        val padConfigs = (0 until NativeEngine.NUM_PADS).map { i ->
            val p = pads[i] ?: PadUiModel(i)
            PadProjectConfig(
                padIndex = i,
                name = p.name,
                isLoaded = p.isLoaded,
                isBuiltin = false,
                sampleFileName = if (p.isLoaded) "pad_$i.wav" else "",
                mode = p.mode,
                pitchSemitones = p.pitchSemitones,
                gain = p.gain,
                pan = p.pan,
                attackMs = p.attackMs,
                releaseMs = p.releaseMs,
                chokeGroup = p.chokeGroup,
                startFrame = 0,
                endFrame = 0,
                durationSec = p.durationSec,
                mixerChannel = p.mixerChannel,
                stretchEnabled = p.stretchEnabled,
                stretchBeats = p.stretchBeats,
                eq = p.eq,
                midiKeyboardMode = p.midiKeyboardMode,
                rootNote = p.rootNote,
                scale = p.scale.name,
                isSynfonex = p.isSynfonex,
                synfonexPresetId = p.synfonexPresetId
            )
        }

        val fxParams = mutableMapOf<Int, Float>()
        val fxParamIds = listOf(
            NativeEngine.PARAM_FILTER_CUTOFF, NativeEngine.PARAM_FILTER_RES, NativeEngine.PARAM_FILTER_TYPE,
            NativeEngine.PARAM_FILTER_WET, NativeEngine.PARAM_FILTER_BYPASS,
            NativeEngine.PARAM_CRUSH_RATE, NativeEngine.PARAM_BITCRUSH, NativeEngine.PARAM_CRUSH_WET,
            NativeEngine.PARAM_CRUSH_BYPASS,
            NativeEngine.PARAM_DELAY, NativeEngine.PARAM_DELAY_FEEDBACK, NativeEngine.PARAM_DELAY_WET,
            NativeEngine.PARAM_DELAY_BYPASS,
            NativeEngine.PARAM_REVERB, NativeEngine.PARAM_REVERB_DAMP, NativeEngine.PARAM_REVERB_WET,
            NativeEngine.PARAM_REVERB_BYPASS,
            NativeEngine.PARAM_COMP_THRESH, NativeEngine.PARAM_COMP_RATIO, NativeEngine.PARAM_COMP_ATTACK,
            NativeEngine.PARAM_COMP_RELEASE, NativeEngine.PARAM_COMP_MAKEUP, NativeEngine.PARAM_COMP_WET,
            NativeEngine.PARAM_COMP_BYPASS
        )
        fxParamIds.forEach { id ->
            fxParams[id] = NativeEngine.getParam(id)
        }

        val activeSlot = patternBank.getOrElse(activePatternIndex) { PatternSlotConfig(activePatternIndex) }
        val patterns = activeSlot.notes.groupBy { it.padIndex }.mapValues { (_, list) ->
            list.map { (it.tick / 2) to it.velocity }
        }

        val metadata = ProjectMetadata(
            name = projectName,
            bpm = NativeEngine.getBpm(),
            swing = NativeEngine.getSwing(),
            patternLength = activeSlot.lengthSteps.coerceIn(8, PatternBankUtils.MAX_STEPS),
            masterVolume = masterVolume
        )

        ProjectManager.saveProject(
            context = context,
            projectDir = targetDir,
            metadata = metadata,
            pads = padConfigs,
            fxParams = fxParams,
            patterns = patterns,
            mixerChannels = mixerChannels,
            patternBank = patternBank,
            activePatternIndex = activePatternIndex,
            timelineTracks = timelineTracks,
            timelineLanes = timelineLanes,
            timelinePatternClips = timelinePatternClips,
            timelineAutomationClips = timelineAutomationClips
        )
    }

    fun triggerAutoSave() {
        ProjectManager.scheduleAutoSave(coroutineScope) {
            saveCurrentProjectSync()
        }
    }

    fun commitPatternSlot(slotIdx: Int, newSlot: PatternSlotConfig, pushUndo: Boolean) {
        if (pushUndo) {
            if (seqUndoStack.size >= 40) seqUndoStack.removeAt(0)
            seqUndoStack.add(activePatternIndex to patternBank)
            seqRedoStack.clear()
        }
        val normalized = newSlot.copy(index = slotIdx)
        patternBank = patternBank.mapIndexed { i, it -> if (i == slotIdx) normalized else it.copy(index = i) }
        if (slotIdx == activePatternIndex) {
            PatternBankUtils.pushPatternToEngine(normalized)
            lastPatternVersion = NativeEngine.getPatternVersion()
        }
        triggerAutoSave()
    }

    fun selectPatternSlot(slotIdx: Int) {
        val clamped = slotIdx.coerceIn(0, PatternBankUtils.PATTERN_BANK_SIZE - 1)
        activePatternIndex = clamped
        NativeEngine.setActivePatternIndex(clamped)
        val slot = patternBank.getOrElse(clamped) { PatternSlotConfig(clamped) }
        PatternBankUtils.pushPatternToEngine(slot)
        lastPatternVersion = NativeEngine.getPatternVersion()
        triggerAutoSave()
    }

    fun undoSequenceEdit() {
        if (seqUndoStack.isEmpty()) return
        seqRedoStack.add(activePatternIndex to patternBank)
        val (prevActive, prevBank) = seqUndoStack.removeAt(seqUndoStack.lastIndex)
        activePatternIndex = prevActive.coerceIn(0, PatternBankUtils.PATTERN_BANK_SIZE - 1)
        patternBank = prevBank
        val activeSlot = prevBank.getOrElse(activePatternIndex) { PatternSlotConfig(activePatternIndex) }
        PatternBankUtils.pushPatternToEngine(activeSlot)
        lastPatternVersion = NativeEngine.getPatternVersion()
        triggerAutoSave()
    }

    fun redoSequenceEdit() {
        if (seqRedoStack.isEmpty()) return
        seqUndoStack.add(activePatternIndex to patternBank)
        val (nextActive, nextBank) = seqRedoStack.removeAt(seqRedoStack.lastIndex)
        activePatternIndex = nextActive.coerceIn(0, PatternBankUtils.PATTERN_BANK_SIZE - 1)
        patternBank = nextBank
        val activeSlot = nextBank.getOrElse(activePatternIndex) { PatternSlotConfig(activePatternIndex) }
        PatternBankUtils.pushPatternToEngine(activeSlot)
        lastPatternVersion = NativeEngine.getPatternVersion()
        triggerAutoSave()
    }

    fun restorePatternBankFromData(data: com.example.project.ProjectData) {
        if (data.patternBank.isNotEmpty()) {
            val byIdx = data.patternBank.associateBy { it.index }
            patternBank = (0 until PatternBankUtils.PATTERN_BANK_SIZE).map { idx ->
                byIdx[idx] ?: PatternSlotConfig(idx, 16, emptyList())
            }
            activePatternIndex = data.activePatternIndex.coerceIn(0, PatternBankUtils.PATTERN_BANK_SIZE - 1)
        } else if (data.patterns.isNotEmpty()) {
            val notes = data.patterns.flatMap { (padIdx, steps) ->
                steps.map { (step, vel) ->
                    SequenceNote(
                        padIndex = padIdx,
                        tick = (step * 2).coerceIn(0, PatternBankUtils.MAX_TICKS - 1),
                        velocity = vel,
                        shift = 0f,
                        durationTicks = 2
                    )
                }
            }
            patternBank = (0 until PatternBankUtils.PATTERN_BANK_SIZE).map { idx ->
                if (idx == 0) PatternSlotConfig(0, data.metadata.patternLength.coerceIn(8, PatternBankUtils.MAX_STEPS), notes)
                else PatternSlotConfig(idx, 16, emptyList())
            }
            activePatternIndex = 0
        }
        val activeSlot = patternBank.getOrElse(activePatternIndex) { PatternSlotConfig(activePatternIndex) }
        NativeEngine.setActivePatternIndex(activePatternIndex)
        PatternBankUtils.pushPatternToEngine(activeSlot)
        lastPatternVersion = NativeEngine.getPatternVersion()
        seqUndoStack.clear()
        seqRedoStack.clear()
    }

    fun applyLoadedProjectData(data: com.example.project.ProjectData) {
        masterVolume = data.metadata.masterVolume
        projectBpm = data.metadata.bpm
        val padMap = data.pads.associateBy { it.padIndex }
        for (i in 0 until NativeEngine.NUM_PADS) {
            val p = padMap[i]
            if (p != null) {
                val wf = if (p.isLoaded && NativeEngine.isAvailable) {
                    NativeEngine.getWaveformPeaks(i, 48)?.takeIf { it.isNotEmpty() } ?: FloatArray(0)
                } else {
                    FloatArray(0)
                }
                pads[i] = PadUiModel(
                    index = i,
                    isLoaded = p.isLoaded,
                    name = p.name,
                    mode = p.mode,
                    pitchSemitones = p.pitchSemitones,
                    gain = p.gain,
                    pan = p.pan,
                    attackMs = p.attackMs,
                    releaseMs = p.releaseMs,
                    chokeGroup = p.chokeGroup,
                    durationSec = p.durationSec,
                    waveform = wf,
                    mixerChannel = p.mixerChannel,
                    stretchEnabled = p.stretchEnabled,
                    stretchBeats = p.stretchBeats,
                    eq = p.eq,
                    midiKeyboardMode = p.midiKeyboardMode,
                    rootNote = p.rootNote,
                    scale = MusicalScale.fromName(p.scale),
                    isSynfonex = p.isSynfonex,
                    synfonexPresetId = p.synfonexPresetId
                )
            } else {
                pads[i] = PadUiModel(i, isLoaded = false, name = "EMPTY")
            }
        }
        mixerChannels = mergeLoadedMixerChannels(data.mixerChannels)
        timelineTracks = data.timelineTracks
        timelineLanes = data.timelineLanes.ifEmpty { defaultTimelineLanes() }
        timelinePatternClips = data.timelinePatternClips
        timelineAutomationClips = data.timelineAutomationClips
        restorePatternBankFromData(data)
        val patBankSnap = patternBank
        val patClipsSnap = timelinePatternClips
        val lanesSnap = timelineLanes
        val tracksSnap = timelineTracks
        val autoClipsSnap = timelineAutomationClips
        val activeIdxSnap = activePatternIndex
        coroutineScope.launch(AppDispatchers.EngineSync) {
            NativeEngine.setActivePatternIndex(activeIdxSnap)
            TimelineArrangementSync.syncToNative(
                patternBank = patBankSnap,
                patternClips = patClipsSnap,
                lanes = lanesSnap,
                audioTracks = tracksSnap,
                automationClips = autoClipsSnap
            )
        }
    }

    val handleSaveNamedProject: (String) -> Unit = { rawName ->
        val cleanName = rawName.trim().ifBlank { "Session_${System.currentTimeMillis() / 1000}" }
        val slotId = cleanName.replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifBlank { "project_slot" }
        coroutineScope.launch {
            val dir = ProjectManager.getNamedProjectDir(context, slotId)
            saveCurrentProjectSync(targetDir = dir, projectName = cleanName)
            saveCurrentProjectSync()
            withContext(Dispatchers.Main) {
                activeProjectId = slotId
                projectRefreshKey++
                Toast.makeText(context, "Saved project: $cleanName", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val handleLoadNamedProject: (ProjectManager.ProjectEntryInfo) -> Unit = { entry ->
        coroutineScope.launch {
            isProjectLoading = true
            projectLoadingProgress = 0.2f
            projectLoadingText = "Loading ${entry.name}..."
            val res = ProjectManager.loadProject(
                context = context,
                projectDir = entry.dir,
                targetSampleRate = if (sampleRate > 0) sampleRate else 48000,
                onProgress = { p, s ->
                    projectLoadingProgress = p
                    projectLoadingText = s
                }
            )
            res.onSuccess { data ->
                applyLoadedProjectData(data)
                activeProjectId = entry.id
                saveCurrentProjectSync()
                withContext(Dispatchers.Main) {
                    projectRefreshKey++
                    Toast.makeText(context, "Loaded: ${entry.name}", Toast.LENGTH_SHORT).show()
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Load failed: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
            isProjectLoading = false
        }
    }

    val handleDeleteNamedProject: (ProjectManager.ProjectEntryInfo) -> Unit = { entry ->
        ProjectManager.deleteNamedProject(context, entry.id)
        if (activeProjectId == entry.id) {
            activeProjectId = "default"
        }
        projectRefreshKey++
        Toast.makeText(context, "Deleted: ${entry.name}", Toast.LENGTH_SHORT).show()
    }

    val handlePadGearTap: (Int) -> Unit = { padIdx ->
        PopupAnchorRegistry.activateKey("pad_gear_$padIdx")
        selectedPadIndex = padIdx
        padGearMenuTarget = padIdx
    }

    val handlePadPianoTap: (Int) -> Unit = { padIdx ->
        val cur = pads[padIdx] ?: PadUiModel(padIdx)
        val enabling = !cur.midiKeyboardMode
        if (enabling) {
            pads.keys.toList().forEach { k ->
                val existing = pads[k]
                if (k != padIdx && existing?.midiKeyboardMode == true) {
                    pads[k] = existing.copy(midiKeyboardMode = false)
                }
            }
        }
        pads[padIdx] = cur.copy(midiKeyboardMode = enabling)
        selectedPadIndex = padIdx
        triggerAutoSave()
    }

    val handleUpdatePadMidiConfig: (Int, String, MusicalScale, Boolean) -> Unit = { padIdx, root, sc, enabled ->
        val cur = pads[padIdx] ?: PadUiModel(padIdx)
        if (enabled) {
            pads.keys.toList().forEach { k ->
                val existing = pads[k]
                if (k != padIdx && existing?.midiKeyboardMode == true) {
                    pads[k] = existing.copy(midiKeyboardMode = false)
                }
            }
        }
        pads[padIdx] = cur.copy(rootNote = root, scale = sc, midiKeyboardMode = enabled)
        triggerAutoSave()
    }

    // Auto-save on onStop (non-blocking IO flush to prevent ANR on background transitions)
    val onStopScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.IO) }
    LaunchedEffect(activity) {
        activity?.setOnStopSaveAction {
            onStopScope.launch {
                ProjectManager.flushAutoSave {
                    saveCurrentProjectSync()
                }
            }
        }
    }

    // Audio file picker
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val padIndex = targetPadForImport
            isImporting = true
            importStatusText = "DECODING AUDIO PCM..."

            coroutineScope.launch {
                val targetRate = if (sampleRate > 0) sampleRate else 48000
                val decodeResult = AudioDecoder.decodeAudioUri(context, uri, targetRate)

                decodeResult.onSuccess { decoded ->
                    importStatusText = "SWAPPING POINTER LOCK-FREE..."
                    val loaded = NativeEngine.loadSample(
                        padIndex = padIndex,
                        byteBuffer = decoded.directBuffer,
                        frames = decoded.frames,
                        sampleRate = decoded.sampleRate
                    )

                    if (loaded) {
                        pads[padIndex] = (pads[padIndex] ?: PadUiModel(padIndex)).copy(
                            isLoaded = true,
                            name = decoded.name,
                            durationSec = decoded.durationSec,
                            waveform = decoded.waveform
                        )
                        triggerAutoSave()
                        Toast.makeText(context, "Loaded into ${padSymbolLabel(padIndex)}".format(), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Failed to swap sample", Toast.LENGTH_LONG).show()
                    }
                }.onFailure { err ->
                    Toast.makeText(context, "Decode error: ${err.message}", Toast.LENGTH_LONG).show()
                }

                isImporting = false
                importStatusText = ""
            }
        }
    }

    // Custom Wallpaper (PNG / JPG / GIF) Picker
    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                val copied = WallpaperStorage.copyFromUri(context, uri)
                withContext(Dispatchers.Main) {
                    if (copied != null) {
                        bgImagePath = copied
                        themeStore.saveBgImagePath(copied)
                        Toast.makeText(context, "Imagem de fundo aplicada!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Falha ao carregar imagem", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    // SAF Audio picker for Timeline Beta tracks + Smart BPM Analysis
    val timelinePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val targetInsert = pendingTimelineInsert
            pendingTimelineInsert = null
            val usedIndices = timelineTracks.filter { it.isLoaded }.map { it.trackIndex }.toSet()
            val slotIdx = (0 until NativeEngine.MAX_TIMELINE_TRACKS).firstOrNull { it !in usedIndices }
            if (slotIdx == null) {
                Toast.makeText(context, "Timeline limit reached (${NativeEngine.MAX_TIMELINE_TRACKS} tracks)", Toast.LENGTH_SHORT).show()
                return@rememberLauncherForActivityResult
            }
            val startBeat = targetInsert?.first ?: 0f
            val laneIdx = targetInsert?.second ?: slotIdx
            isImporting = true
            importStatusText = "DECODING & ANALYZING BPM..."
            coroutineScope.launch {
                val targetRate = if (sampleRate > 0) sampleRate else 48000
                val decodeRes = AudioDecoder.decodeAudioUri(context, uri, targetRate)
                decodeRes.onSuccess { decoded ->
                    val bpmRes = SmartBpmAnalyzer.analyze(
                        stereoFloatBuffer = decoded.directBuffer,
                        frames = decoded.frames,
                        sampleRate = decoded.sampleRate,
                        hintIsVocal = SmartBpmAnalyzer.isVocalFileName(decoded.name),
                        context = context
                    )
                    val loaded = NativeEngine.loadTimelineClip(
                        trackIdx = slotIdx,
                        byteBuffer = decoded.directBuffer,
                        frames = decoded.frames,
                        sampleRate = decoded.sampleRate
                    )
                    if (loaded) {
                        val fitBpm = if (bpmRes.isVocalLike) {
                            SmartBpmAnalyzer.bestOctaveMatch(bpmRes.bpm, projectBpm)
                        } else {
                            bpmRes.bpm
                        }
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_START_BEAT, startBeat)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, fitBpm)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_GAIN, 0.90f)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_MUTE, 0f)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                        val trackCfg = TimelineTrackConfig(
                            trackIndex = slotIdx,
                            name = decoded.name,
                            fileName = "timeline_$slotIdx.wav",
                            detectedBpm = bpmRes.bpm,
                            bpmConfidence = bpmRes.confidence,
                            sourceBpm = fitBpm,
                            startBeat = startBeat,
                            gain = 0.90f,
                            mute = false,
                            stretchEnabled = true,
                            isLoaded = true,
                            durationSec = decoded.durationSec,
                            laneIndex = laneIdx.coerceIn(0, 7),
                            waveformPeaks = decoded.waveform.toList(),
                            sampleId = decoded.sampleId
                        )
                        timelineTracks = (timelineTracks.filterNot { it.trackIndex == slotIdx } + trackCfg)
                            .sortedBy { it.trackIndex }
                        triggerAutoSave()
                        pendingSmartBpmFit = PendingSmartBpmFit(
                            trackIndex = slotIdx,
                            clipName = decoded.name,
                            analysis = bpmRes
                        )
                        Toast.makeText(
                            context,
                            "T${slotIdx + 1} • ${bpmRes.modeLabel} %.1f BPM".format(bpmRes.bpm),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(context, "Failed to load timeline clip", Toast.LENGTH_LONG).show()
                    }
                }.onFailure { err ->
                    Toast.makeText(context, "Decode error: ${err.message}", Toast.LENGTH_LONG).show()
                }
                isImporting = false
                importStatusText = ""
            }
        } else {
            pendingTimelineInsert = null
        }
    }

    // SAF Folder Tree Picker for Koala Media Browser
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val added = MediaFolderStore.addUserFolderRoot(context, treeUri)
            browserRoots = MediaFolderStore.loadAllRoots(context)
            selectedRootId = added.id
            browserFilter = BrowserFilter.ALL
            browserLocalStack = emptyList()
            browserSafDocStack = emptyList()
            Toast.makeText(context, "Folder added (Recents #1): ${added.label}", Toast.LENGTH_SHORT).show()
        }
    }

    // SAF Audio Render Export Copy Launcher
    val safRenderCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri: Uri? ->
        val src = pendingExportFile
        if (destUri != null && src != null && src.exists()) {
            coroutineScope.launch(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        src.inputStream().use { input -> input.copyTo(out) }
                    }
                }.onSuccess {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Saved ${src.name} to selected Android folder!", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure { err ->
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Save error: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    // SAF Kit ZIP Exporter
    val zipExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                try {
                    saveCurrentProjectSync()
                    context.contentResolver.openOutputStream(uri)?.use { outStream ->
                        val res = ProjectManager.exportKitZip(ProjectManager.getDefaultProjectDir(context), outStream)
                        if (res.isSuccess) {
                            Toast.makeText(context, "Kit exported as ZIP successfully!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Export error: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // SAF Kit ZIP Importer
    val zipImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                isProjectLoading = true
                projectLoadingText = "Unzipping kit archive..."
                projectLoadingProgress = 0.1f
                try {
                    context.contentResolver.openInputStream(uri)?.use { inStream ->
                        val impRes = ProjectManager.importKitZip(inStream, ProjectManager.getDefaultProjectDir(context))
                        if (impRes.isSuccess) {
                            val loadRes = ProjectManager.loadProject(
                                context = context,
                                projectDir = ProjectManager.getDefaultProjectDir(context),
                                targetSampleRate = if (sampleRate > 0) sampleRate else 48000,
                                onProgress = { p, s ->
                                    projectLoadingProgress = p
                                    projectLoadingText = s
                                }
                            )
                            loadRes.onSuccess { data ->
                                applyLoadedProjectData(data)
                                Toast.makeText(context, "Kit restored from ZIP!", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, "Reload error: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                        } else {
                            Toast.makeText(context, "Import failed: ${impRes.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Import failed: ${e.message}", Toast.LENGTH_LONG).show()
                } finally {
                    isProjectLoading = false
                }
            }
        }
    }

    // Monitor headphone plug/unplug and Bluetooth transitions; reopen Oboe stream on background thread
    val routeMonitor = remember(context) {
        AudioRouteMonitor(context) { newInfo, shouldReopenStream ->
            liveRouteInfo = newInfo
            NativeEngine.setAudioDefaults(newInfo.sampleRate, newInfo.framesPerBurst)
            if (shouldReopenStream && isEngineRunning && NativeEngine.isAvailable) {
                coroutineScope.launch(Dispatchers.IO) {
                    val reopened = NativeEngine.restartStream(newInfo.sampleRate, newInfo.framesPerBurst)
                    if (reopened) {
                        sampleRate = NativeEngine.getSampleRate()
                        bufferSize = NativeEngine.getBufferSize()
                    }
                    isEngineRunning = NativeEngine.isRunning()
                }
            }
        }
    }

    DisposableEffect(routeMonitor, overrideRouteInfo) {
        if (overrideRouteInfo == null) {
            liveRouteInfo = routeMonitor.start()
            NativeEngine.setAudioDefaults(liveRouteInfo.sampleRate, liveRouteInfo.framesPerBurst)
        }
        onDispose {
            routeMonitor.stop()
        }
    }

    // Koala-style fast startup: start engine & load saved project in parallel, defer loading flash
    LaunchedEffect(autoStartEngine) {
        val hasSaved = autoStartEngine && ProjectManager.hasSavedProject(context)
        val initialRate = if (sampleRate > 0) sampleRate else 48000

        if (autoStartEngine && hasSaved) {
            // Defer spinner so fast launches show zero flash
            val spinnerJob = launch {
                delay(180L)
                isProjectLoading = true
            }
            val (started, loadRes) = kotlinx.coroutines.coroutineScope {
                val startDef = async(Dispatchers.IO) {
                    if (NativeEngine.isAvailable) {
                        val (hwRate, hwBurst) = routeMonitor.queryHardwareConfig()
                        NativeEngine.setAudioDefaults(hwRate, hwBurst)
                        NativeEngine.start()
                    } else false
                }
                val loadDef = async(Dispatchers.IO) {
                    ProjectManager.loadProject(
                        context = context,
                        projectDir = ProjectManager.getDefaultProjectDir(context),
                        targetSampleRate = initialRate,
                        onProgress = { prog, text ->
                            projectLoadingProgress = prog
                            projectLoadingText = text
                        }
                    )
                }
                Pair(startDef.await(), loadDef.await())
            }
            spinnerJob.cancel()
            isEngineRunning = started
            if (started) {
                sampleRate = NativeEngine.getSampleRate()
                bufferSize = NativeEngine.getBufferSize()
            }
            loadRes.onSuccess { data ->
                applyLoadedProjectData(data)
            }
            isProjectLoading = false
        } else {
            // Empty launch: reset UI immediately on frame 0, start engine & clear native state off Main thread
            for (i in 0 until NativeEngine.NUM_PADS) {
                pads[i] = PadUiModel(i, isLoaded = false, name = "EMPTY")
            }
            timelineTracks = emptyList()
            timelineLanes = defaultTimelineLanes()
            timelinePatternClips = emptyList()
            timelineAutomationClips = emptyList()
            mixerChannels = defaultMixerChannels() + defaultMasterChannel()
            patternBank = PatternBankUtils.emptyPatternBank()
            activePatternIndex = 0
            val lanesSnap = timelineLanes

            val started = withContext(Dispatchers.IO) {
                if (autoStartEngine && NativeEngine.isAvailable) {
                    val (hwRate, hwBurst) = routeMonitor.queryHardwareConfig()
                    NativeEngine.setAudioDefaults(hwRate, hwBurst)
                    NativeEngine.start()
                } else false
            }
            isEngineRunning = started
            if (started) {
                sampleRate = NativeEngine.getSampleRate()
                bufferSize = NativeEngine.getBufferSize()
            }
            val newPatVer = withContext(AppDispatchers.EngineSync) {
                NativeEngine.clearPattern()
                for (i in 0 until NativeEngine.NUM_PADS) {
                    NativeEngine.clearPad(i)
                }
                for (t in 0 until NativeEngine.MAX_TIMELINE_TRACKS) {
                    NativeEngine.clearTimelineClip(t)
                }
                NativeEngine.setActivePatternIndex(0)
                TimelineArrangementSync.syncAutomationToNative(emptyList(), lanesSnap)
                NativeEngine.getPatternVersion()
            }
            lastPatternVersion = newPatVer
        }
    }

    // Sync FL Timeline Arrangement, Automation Clips & Active Pattern Index on dedicated EngineSync thread
    LaunchedEffect(patternBank, activePatternIndex, timelinePatternClips, timelineAutomationClips, timelineLanes, timelineTracks) {
        val patSnap = patternBank
        val activePatIdxSnap = activePatternIndex
        val patClipsSnap = timelinePatternClips
        val autoClipsSnap = timelineAutomationClips
        val lanesSnap = timelineLanes
        val tracksSnap = timelineTracks
        val loopOn = timelineLoopEnabled
        val bpmSnap = projectBpm
        withContext(AppDispatchers.EngineSync) {
            NativeEngine.setActivePatternIndex(activePatIdxSnap)
            TimelineArrangementSync.syncToNative(
                patternBank = patSnap,
                patternClips = patClipsSnap,
                lanes = lanesSnap,
                audioTracks = tracksSnap,
                automationClips = autoClipsSnap
            )
            if (loopOn) {
                val endAudio = tracksSnap.filter { it.isLoaded }.maxOfOrNull { it.startBeat + effectiveAudioClipBeats(it, bpmSnap) } ?: 0f
                val endPat = patClipsSnap.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f
                val endAuto = autoClipsSnap.filter { it.patternIndex == null }.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f
                val endLoop = max(4f, ceil(max(max(endAudio, endPat), endAuto) / 4f) * 4f)
                NativeEngine.setTimelineLoop(true, endLoop)
            }
        }
    }

    fun syncTrackToNative(t: TimelineTrackConfig) {
        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_START_BEAT, t.startBeat)
        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, t.sourceBpm)
        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_GAIN, t.gain)
        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_MUTE, if (t.mute) 1f else 0f)
        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_SOLO, if (t.solo) 1f else 0f)
        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_STRETCH, if (t.stretchEnabled) 1f else 0f)
        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_TRIM_START, t.trimStartNorm)
        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_TRIM_END, t.trimEndNorm)
        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_LENGTH_BEATS, t.lengthBeats)
        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_LOOP, if (t.loopClip) 1f else 0f)
        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_PITCH, t.pitchSemitones)
        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_PAN, t.pan)
    }

    val handleMakePatternClipUnique: (TimelinePatternClip) -> Unit = { clip ->
        val usedPatIndices = timelinePatternClips.map { it.patternIndex }.toSet()
        val freeSlot = patternBank.firstOrNull {
            it.index != clip.patternIndex && it.notes.isEmpty() && it.index !in usedPatIndices
        } ?: patternBank.firstOrNull { it.index != clip.patternIndex && it.notes.isEmpty() }
        if (freeSlot == null) {
            Toast.makeText(context, "Sem slots de pattern vazios para clonar", Toast.LENGTH_SHORT).show()
        } else {
            val srcSlot = patternBank.getOrNull(clip.patternIndex) ?: PatternSlotConfig(clip.patternIndex)
            val clonedSlot = srcSlot.copy(index = freeSlot.index, notes = srcSlot.notes.map { it.copy() })
            commitPatternSlot(freeSlot.index, clonedSlot, true)
            timelinePatternClips = timelinePatternClips.map {
                if (it.clipId == clip.clipId) it.copy(patternIndex = freeSlot.index) else it
            }
            triggerAutoSave()
            Toast.makeText(context, "Pattern clonado como P${freeSlot.index + 1}", Toast.LENGTH_SHORT).show()
        }
    }

    val handleSlicePatternClip: (TimelinePatternClip, Float) -> Unit = { clip, splitBeat ->
        val localSplit = splitBeat - clip.startBeat
        if (localSplit > 0.25f && localSplit < clip.lengthBeats - 0.25f) {
            val rightLen = (clip.lengthBeats - localSplit).coerceAtLeast(0.25f)
            val left = clip.copy(lengthBeats = localSplit)
            val right = clip.copy(
                clipId = UUID.randomUUID().toString(),
                startBeat = clip.startBeat + localSplit,
                lengthBeats = rightLen
            )
            timelinePatternClips = timelinePatternClips.map { if (it.clipId == clip.clipId) left else it } + right
            triggerAutoSave()
        }
    }

    val handleCloneAudioTrack: (TimelineTrackConfig) -> Unit = { track ->
        val used = timelineTracks.filter { it.isLoaded }.map { it.trackIndex }.toSet()
        val dstSlot = (0 until NativeEngine.MAX_TIMELINE_TRACKS).firstOrNull { it !in used }
        if (dstSlot == null) {
            Toast.makeText(context, "Limite de ${NativeEngine.MAX_TIMELINE_TRACKS} audio clips atingido", Toast.LENGTH_SHORT).show()
        } else if (NativeEngine.cloneTimelineClip(track.trackIndex, dstSlot)) {
            val effBeats = effectiveAudioClipBeats(track, projectBpm)
            val cloneTrack = track.copy(
                trackIndex = dstSlot,
                name = "${track.name}_2",
                fileName = "timeline_$dstSlot.wav",
                startBeat = track.startBeat + effBeats,
                laneIndex = track.laneIndex,
                sampleId = effectiveSampleId(track)
            )
            syncTrackToNative(cloneTrack)
            timelineTracks = (timelineTracks.filterNot { it.trackIndex == dstSlot } + cloneTrack).sortedBy { it.trackIndex }
            triggerAutoSave()
            Toast.makeText(context, "Audio clonado para slot T${dstSlot + 1}", Toast.LENGTH_SHORT).show()
        }
    }

    val handleMakeUniqueAudioTrack: (TimelineTrackConfig) -> Unit = { track ->
        val newSampleId = UUID.randomUUID().toString()
        val srcId = effectiveSampleId(track)
        // Detach this clip instance with a fresh sampleId and cloned mipmap pyramid (independent cache & edits)
        com.example.audio.WaveformMipmapEngine.cloneMipmapForUnique(srcId, newSampleId)
        val uniqueTrack = track.copy(
            name = if (track.name.endsWith("_U")) track.name else "${track.name}_U",
            sampleId = newSampleId
        )
        syncTrackToNative(uniqueTrack)
        timelineTracks = timelineTracks.map { if (it.trackIndex == track.trackIndex) uniqueTrack else it }
        triggerAutoSave()
        Toast.makeText(context, "Make Unique: ${uniqueTrack.name} isolado", Toast.LENGTH_SHORT).show()
    }

    val handleSliceAudioTrack: (TimelineTrackConfig, Float) -> Unit = { track, splitBeat ->
        val clipBeats = effectiveAudioClipBeats(track, projectBpm)
        val localSplit = splitBeat - track.startBeat
        if (localSplit > 0.25f && localSplit < clipBeats - 0.25f) {
            val used = timelineTracks.filter { it.isLoaded }.map { it.trackIndex }.toSet()
            val dstSlot = (0 until NativeEngine.MAX_TIMELINE_TRACKS).firstOrNull { it !in used }
            if (dstSlot == null) {
                Toast.makeText(context, "Limite de ${NativeEngine.MAX_TIMELINE_TRACKS} audio clips atingido para slice", Toast.LENGTH_SHORT).show()
            } else if (NativeEngine.cloneTimelineClip(track.trackIndex, dstSlot)) {
                val frac = (localSplit / clipBeats).coerceIn(0.05f, 0.95f)
                val splitTrim = track.trimStartNorm + (track.trimEndNorm - track.trimStartNorm) * frac
                val leftTrack = track.copy(
                    trimEndNorm = splitTrim,
                    lengthBeats = localSplit
                )
                val rightLen = (clipBeats - localSplit).coerceAtLeast(0.25f)
                val rightTrack = track.copy(
                    trackIndex = dstSlot,
                    name = "${track.name}_B",
                    fileName = "timeline_$dstSlot.wav",
                    startBeat = track.startBeat + localSplit,
                    trimStartNorm = splitTrim,
                    lengthBeats = rightLen
                )
                syncTrackToNative(leftTrack)
                syncTrackToNative(rightTrack)
                timelineTracks = (timelineTracks.map {
                    if (it.trackIndex == track.trackIndex) leftTrack else it
                }.filterNot { it.trackIndex == dstSlot } + rightTrack).sortedBy { it.trackIndex }
                triggerAutoSave()
            }
        }
    }

    val handleSliceAutomationClip: (TimelineAutomationClip, Float) -> Unit = { clip, splitBeat ->
        val localSplit = splitBeat - clip.startBeat
        if (localSplit > 0.25f && localSplit < clip.lengthBeats - 0.25f) {
            val splitVal = evaluateAutomationNorm(clip.points, localSplit)
            val leftPts = (clip.points.filter { it.beatOffset < localSplit } +
                com.example.project.AutomationPoint(localSplit, splitVal))
                .sortedBy { it.beatOffset }
            val rightLen = (clip.lengthBeats - localSplit).coerceAtLeast(0.25f)
            val rightPts = (listOf(com.example.project.AutomationPoint(0f, splitVal)) +
                clip.points.filter { it.beatOffset > localSplit }
                    .map { it.copy(beatOffset = (it.beatOffset - localSplit).coerceIn(0f, rightLen)) })
                .sortedBy { it.beatOffset }
            val left = clip.copy(lengthBeats = localSplit, points = leftPts)
            val right = clip.copy(
                clipId = UUID.randomUUID().toString(),
                startBeat = clip.startBeat + localSplit,
                lengthBeats = rightLen,
                points = rightPts
            )
            timelineAutomationClips = timelineAutomationClips.map { if (it.clipId == clip.clipId) left else it } + right
            triggerAutoSave()
        }
    }

    val handlePadDragDrop: (Int, Int) -> Unit = { srcIdx, dstIdx ->
        if (srcIdx != dstIdx) {
            val srcModel = pads[srcIdx] ?: PadUiModel(srcIdx)
            val dstModel = pads[dstIdx] ?: PadUiModel(dstIdx)
            if (srcModel.isLoaded) {
                if (!dstModel.isLoaded) {
                    if (NativeEngine.swapPads(srcIdx, dstIdx)) {
                        pads[dstIdx] = srcModel.copy(index = dstIdx)
                        pads[srcIdx] = PadUiModel(srcIdx, isLoaded = false, name = "EMPTY")
                        selectedPadIndex = dstIdx
                        triggerAutoSave()
                        Toast.makeText(
                            context,
                            "${padSymbolLabel(srcIdx)} -> ${padSymbolLabel(dstIdx)}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } else {
                    padDropPrompt = KoalaPadDropPrompt(srcIdx, dstIdx)
                }
            }
        }
    }
    val handleCopyPadDragDrop: (Int, Int) -> Unit = { srcIdx, dstIdx ->
        if (srcIdx != dstIdx) {
            val srcModel = pads[srcIdx] ?: PadUiModel(srcIdx)
            val dstModel = pads[dstIdx] ?: PadUiModel(dstIdx)
            if (srcModel.isLoaded) {
                if (!dstModel.isLoaded) {
                    if (NativeEngine.copyPad(srcIdx, dstIdx)) {
                        pads[dstIdx] = srcModel.copy(index = dstIdx, midiKeyboardMode = false)
                        selectedPadIndex = dstIdx
                        triggerAutoSave()
                        Toast.makeText(
                            context,
                            "Copiado ${padSymbolLabel(srcIdx)} -> ${padSymbolLabel(dstIdx)}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } else {
                    padDropPrompt = KoalaPadDropPrompt(srcIdx, dstIdx)
                }
            }
        }
    }
    val handleBatchDeleteSelectedPads: () -> Unit = {
        val toDelete = deleteSelectedPads.filter { (pads[it]?.isLoaded == true) }.sorted()
        if (toDelete.isNotEmpty()) {
            toDelete.forEach { idx ->
                NativeEngine.clearPad(idx)
                pads[idx] = PadUiModel(idx, isLoaded = false, name = "EMPTY")
            }
            if (selectedPadIndex in toDelete) {
                selectedPadIndex = toDelete.first()
            }
            triggerAutoSave()
            Toast.makeText(
                context,
                if (toDelete.size == 1) "1 pad apagado" else "${toDelete.size} pads apagados",
                Toast.LENGTH_SHORT
            ).show()
        }
        deleteSelectedPads = emptySet()
        deletePadMode = false
        showPadActionBar = false
    }
    val handleToggleDeletePad: (Int) -> Unit = { idx ->
        if (pads[idx]?.isLoaded == true) {
            deleteSelectedPads = if (idx in deleteSelectedPads) {
                deleteSelectedPads - idx
            } else {
                deleteSelectedPads + idx
            }
        }
    }
    LaunchedEffect(playbackSongMode) {
        NativeEngine.setTimelineSongMode(playbackSongMode)
    }

    DisposableEffect(masterCaptureSession) {
        NativeEngine.onPadTriggerListener = { padIdx, vel, pitchOffset ->
            masterCaptureSession.recordTrigger(
                padIndex = padIdx,
                velocity = vel,
                pitchOffset = pitchOffset
            )
        }
        onDispose {
            NativeEngine.onPadTriggerListener = null
            masterCaptureSession.cancel()
            NativeEngine.cancelMasterRecording()
        }
    }

    val renderPatternAction: (Int, ConsolidationMode, RenderDestination) -> Unit = { slotIdx, mode, dest ->
        val opts = MasterTimelineCommitter.resolveConsolidationOptions(mode)
        TimelineArrangementSync.syncToNative(
            patternBank = patternBank,
            patternClips = timelinePatternClips,
            lanes = timelineLanes,
            audioTracks = timelineTracks,
            automationClips = timelineAutomationClips
        )
        val sr = sampleRate.coerceAtLeast(48000)
        when (dest) {
            is RenderDestination.ExternalExport -> {
                coroutineScope.launch {
                    val exportsDir = MediaFolderStore.getExportsDir(context)
                    val base = MasterTimelineCommitter.patternExportBaseName("P${slotIdx + 1}", mode)
                    val outFile = File(exportsDir, "$base.wav")
                    val ok = withContext(Dispatchers.IO) {
                        NativeEngine.renderPatternToFile(
                            slotIdx = slotIdx,
                            filePath = outFile.absolutePath,
                            format = NativeEngine.RENDER_FMT_WAV16,
                            includeInsertsAndSends = opts.includeInserts || opts.includeSends,
                            includeMasterFx = opts.includeMasterFx,
                            targetSampleRate = sr
                        )
                    }
                    val toastMsg = if (ok && outFile.exists()) {
                        "Exportado: Exports/${outFile.name}"
                    } else {
                        "Pattern P${slotIdx + 1} vazia ou sem notas"
                    }
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            is RenderDestination.Pad -> {
                val targetPadIdx = dest.padIndex.coerceIn(0, NativeEngine.NUM_PADS - 1)
                coroutineScope.launch {
                    val existingBefore = pads[targetPadIdx] ?: PadUiModel(targetPadIdx)
                    val preserveLoop = existingBefore.mode == PadMode.LOOP
                    val bounceResult = withContext(Dispatchers.IO) {
                        NativeEngine.consolidatePatternToPadWithMipmap(
                            slotIdx = slotIdx,
                            targetPadIdx = targetPadIdx,
                            includeInsertsAndSends = opts.includeInserts || opts.includeSends,
                            includeMasterFx = opts.includeMasterFx,
                            targetSampleRate = sr,
                            tailMs = 250f,
                            maxTailFlushMs = 2000f,
                            preserveLoopMode = preserveLoop
                        )
                    }
                    if (bounceResult != null && bounceResult.frames > 0) {
                        // Synchronously store [64, 256, 1024] mipmap pyramid BEFORE unlocking UI redraw
                        com.example.audio.WaveformMipmapEngine.storeMipmapFromFlatBuckets(
                            sampleId = "pad_$targetPadIdx",
                            totalFrames = bounceResult.frames,
                            peaks64 = bounceResult.peaks64,
                            peaks256 = bounceResult.peaks256,
                            peaks1024 = bounceResult.peaks1024
                        )
                        val durSec = (bounceResult.frames.toFloat() / sr.toFloat()).coerceAtLeast(0.1f)
                        val existing = pads[targetPadIdx] ?: PadUiModel(targetPadIdx)
                        pads[targetPadIdx] = existing.copy(
                            isLoaded = true,
                            name = "P${slotIdx + 1} (${mode.name})",
                            durationSec = durSec,
                            waveform = bounceResult.peaks256,
                            mode = if (preserveLoop) PadMode.LOOP else existing.mode,
                            waveformVersion = existing.waveformVersion + 1
                        )
                        selectedPadIndex = targetPadIdx
                        triggerAutoSave()
                        val msg = "P${slotIdx + 1} (${mode.name}) -> ${padSymbolLabel(targetPadIdx)}"
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            Toast.makeText(context, "Pattern P${slotIdx + 1} vazia para consolidar", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    val commitCapturedPerformance: (com.example.audio.MasterEventLog) -> Unit = { capturedLog ->
        if (capturedLog.noteEvents.isNotEmpty() || capturedLog.automationEvents.isNotEmpty()) {
            val commitRes = MasterTimelineCommitter.commitEventsToTimeline(
                patternBank = patternBank,
                preferredPatternIndex = activePatternIndex,
                timelinePatternClips = timelinePatternClips,
                timelineAutomationClips = timelineAutomationClips,
                timelineLanes = timelineLanes,
                log = capturedLog,
                autoQuantize = masterRecorderConfig.autoQuantizeEvents,
                originBeat = liveRecStartBeat
            )
            patternBank = commitRes.updatedPatternBank
            commitRes.committedPatternIndex?.let { committedIdx ->
                activePatternIndex = committedIdx
                PatternBankUtils.pushPatternToEngine(commitRes.updatedPatternBank[committedIdx])
                lastPatternVersion = NativeEngine.getPatternVersion()
            }
            timelinePatternClips = commitRes.updatedPatternClips
            timelineAutomationClips = commitRes.updatedAutomationClips
            TimelineArrangementSync.syncToNative(
                patternBank = commitRes.updatedPatternBank,
                patternClips = commitRes.updatedPatternClips,
                lanes = timelineLanes,
                audioTracks = timelineTracks,
                automationClips = commitRes.updatedAutomationClips
            )
            triggerAutoSave()
            Toast.makeText(
                context,
                "Gravado na Timeline: ${capturedLog.noteEvents.size} MIDI • ${capturedLog.automationEvents.size} Auto",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val handleToggleLiveRecord: () -> Unit = {
        val next = !seqIsRecording
        NativeEngine.setRecording(next)
        seqIsRecording = next
        if (next) {
            liveRecStartBeat = timelinePlayheadBeat.coerceAtLeast(0f)
            liveRecordedNotes = emptyList()
            liveRecordedAutomations = emptyList()
            lastLiveRecVersion = -1
            if (!masterCaptureSession.isRecording) {
                masterCaptureSession.start(
                    cfg = masterRecorderConfig,
                    projectBpm = projectBpm,
                    startBeat = liveRecStartBeat,
                    playheadBeatSupplier = { timelinePlayheadBeat }
                )
            }
        } else if (masterCaptureSession.isRecording && !isMasterRecording) {
            val log = masterCaptureSession.stop()
            liveRecordedNotes = emptyList()
            liveRecordedAutomations = emptyList()
            commitCapturedPerformance(log)
        }
    }

    val handleStartMasterRec: (MasterRecorderConfig) -> Unit = { cfg ->
        masterRecorderConfig = cfg
        liveRecStartBeat = timelinePlayheadBeat.coerceAtLeast(0f)
        liveRecordedNotes = emptyList()
        liveRecordedAutomations = emptyList()
        lastLiveRecVersion = -1
        masterCaptureSession.start(
            cfg = cfg,
            projectBpm = projectBpm,
            startBeat = liveRecStartBeat,
            playheadBeatSupplier = { timelinePlayheadBeat }
        )
        isMasterRecording = true
        seqIsRecording = true
        NativeEngine.setRecording(true)
        NativeEngine.startMasterRecording(masterTempRawFile.absolutePath, cfg.recordMasterBus)
        Toast.makeText(context, "M-REC ativo: gravando Master, MIDI & Automações ao vivo", Toast.LENGTH_SHORT).show()
    }

    val handleStopMasterRecAndExport: (MasterExportFormat) -> Unit = { fmt ->
        masterExportFormat = fmt
        isMasterRecording = false
        seqIsRecording = false
        NativeEngine.setRecording(false)
        val capturedLog = masterCaptureSession.stop()
        val commitRes = MasterTimelineCommitter.commitEventsToTimeline(
            patternBank = patternBank,
            preferredPatternIndex = activePatternIndex,
            timelinePatternClips = timelinePatternClips,
            timelineAutomationClips = timelineAutomationClips,
            timelineLanes = timelineLanes,
            log = capturedLog,
            autoQuantize = masterRecorderConfig.autoQuantizeEvents
        )
        patternBank = commitRes.updatedPatternBank
        commitRes.committedPatternIndex?.let { committedIdx ->
            activePatternIndex = committedIdx
            PatternBankUtils.pushPatternToEngine(commitRes.updatedPatternBank[committedIdx])
            lastPatternVersion = NativeEngine.getPatternVersion()
        }
        timelinePatternClips = commitRes.updatedPatternClips
        timelineAutomationClips = commitRes.updatedAutomationClips
        TimelineArrangementSync.syncToNative(
            patternBank = commitRes.updatedPatternBank,
            patternClips = commitRes.updatedPatternClips,
            lanes = timelineLanes,
            audioTracks = timelineTracks,
            automationClips = commitRes.updatedAutomationClips
        )
        triggerAutoSave()

        coroutineScope.launch {
            val exportsDir = MediaFolderStore.getExportsDir(context)
            val outFile = File(exportsDir, MasterTimelineCommitter.masterExportFileName(fmt.ext))
            val sr = sampleRate.coerceAtLeast(48000)
            val exported = withContext(Dispatchers.IO) {
                var ok = NativeEngine.stopMasterRecordingAndExport(
                    outFilePath = outFile.absolutePath,
                    format = fmt.nativeFmt,
                    targetSampleRate = sr,
                    normalize = true
                )
                if (!ok && (commitRes.updatedPatternClips.isNotEmpty() || commitRes.committedPatternIndex != null)) {
                    ok = NativeEngine.renderOfflineToFileEx(
                        filePath = outFile.absolutePath,
                        mode = if (commitRes.updatedPatternClips.isNotEmpty()) NativeEngine.RENDER_MODE_TIMELINE else NativeEngine.RENDER_MODE_PATTERN,
                        format = fmt.nativeFmt,
                        targetSampleRate = sr,
                        interpolationMode = NativeEngine.INTERP_SINC512,
                        oversampleFactor = 1,
                        tailMode = NativeEngine.TAIL_LEAVE,
                        tailSeconds = 1.0f,
                        ditherEnabled = true,
                        normalize = true,
                        includeMasterFx = true,
                        repeatCount = 1
                    )
                }
                ok
            }
            val msg = if (exported && outFile.exists()) {
                "Master exportado: Exports/${outFile.name}"
            } else {
                "Eventos & automações gravados na Timeline!"
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val handlePanicStopAll: () -> Unit = {
        NativeEngine.stopAll()
        seqIsPlaying = false
        seqIsRecording = false
        seqPlayheadFloat = 0f
        timelinePlayheadBeat = 0f
    }

    val handlePatternDragStart: (Int, Offset) -> Unit = { srcIdx, rootOffset ->
        draggingPatternIndex = srcIdx
        patternDragRootOffset = rootOffset
        dragHighlightedPatternIndex = null
        dragHighlightedPadIndex = null
        patternDragHoverTab = null
        showPatternTimelineDock = false
        patternDragTargetLane = null
        patternTimelineDropBounds.clear()
    }

    val handlePatternDragMove: (Int, Offset) -> Unit = { srcIdx, rootOffset ->
        patternDragRootOffset = rootOffset
        if (layoutEditMode) {
            patternDragHoverTab = null
            showPatternTimelineDock = false
            patternDragTargetLane = null
            dragHighlightedPadIndex = null
            dragHighlightedPatternIndex = patternSlotBounds.entries
                .firstOrNull { (idx, r) -> idx != srcIdx && r.contains(rootOffset) }?.key
        } else {
            val hitTab = tabBounds.entries.firstOrNull { (_, r) -> r.contains(rootOffset) }?.key
            patternDragHoverTab = hitTab
            if (hitTab == 3) {
                showPatternTimelineDock = true
            }
            val hitDockLane = if (showPatternTimelineDock) {
                patternTimelineDropBounds.entries.firstOrNull { (_, r) -> r.contains(rootOffset) }?.key
            } else null
            patternDragTargetLane = hitDockLane
            val hitPad = if (hitDockLane == null) {
                padCellBounds.entries.firstOrNull { (_, r) -> r.contains(rootOffset) }?.key
            } else null
            val hitSlot = if (hitDockLane == null && hitPad == null && !showPatternTimelineDock) {
                patternSlotBounds.entries.firstOrNull { (idx, r) -> idx != srcIdx && r.contains(rootOffset) }?.key
            } else null
            dragHighlightedPadIndex = hitPad
            dragHighlightedPatternIndex = hitSlot
        }
    }

    val handlePatternDragEnd: (Int) -> Unit = { srcIdx ->
        val dstPad = dragHighlightedPadIndex
        val dstSlot = dragHighlightedPatternIndex
        val dstLane = patternDragTargetLane
        val hoverTab = patternDragHoverTab
        draggingPatternIndex = null
        dragHighlightedPadIndex = null
        dragHighlightedPatternIndex = null
        patternDragHoverTab = null
        showPatternTimelineDock = false
        patternDragTargetLane = null
        patternTimelineDropBounds.clear()

        if (!layoutEditMode) {
            if (dstLane != null || hoverTab == 3) {
                val laneIdx = (dstLane ?: 0).coerceIn(0, 7)
                val srcSlot = patternBank.getOrElse(srcIdx) { PatternSlotConfig(srcIdx) }
                val lenBeats = (srcSlot.lengthSteps / 4f).coerceAtLeast(1f)
                val existingEnd = timelinePatternClips
                    .filter { it.laneIndex == laneIdx }
                    .maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f
                val insertBeat = if (timelinePlayheadBeat > 0.05f) {
                    (kotlin.math.round(timelinePlayheadBeat * 4f) / 4f).coerceAtLeast(0f)
                } else {
                    existingEnd
                }
                val newClip = TimelinePatternClip(
                    clipId = UUID.randomUUID().toString(),
                    laneIndex = laneIdx,
                    patternIndex = srcIdx,
                    startBeat = insertBeat,
                    lengthBeats = lenBeats,
                    customName = "P${srcIdx + 1}"
                )
                val nextPatClips = timelinePatternClips + newClip
                timelinePatternClips = nextPatClips
                TimelineArrangementSync.syncToNative(patternBank, nextPatClips, timelineLanes, timelineTracks, timelineAutomationClips)
                activeBottomTab = 3
                triggerAutoSave()
                Toast.makeText(context, "P${srcIdx + 1} -> Timeline T${laneIdx + 1} (${insertBeat.toInt()}b)", Toast.LENGTH_SHORT).show()
            } else {
                val target: DropTarget? = when {
                    dstPad != null -> DropTarget.Pad(dstPad)
                    dstSlot != null && dstSlot != srcIdx -> DropTarget.PatternSlot(dstSlot)
                    else -> null
                }
                when (target) {
                    is DropTarget.PatternSlot -> {
                        val srcSlot = patternBank.getOrElse(srcIdx) { null }
                        if (srcSlot != null) {
                            val cloned = srcSlot.copy(
                                index = target.index,
                                notes = srcSlot.notes.map { it.copy() }
                            )
                            commitPatternSlot(target.index, cloned, true)
                            selectPatternSlot(target.index)
                            Toast.makeText(context, "P${srcIdx + 1} -> P${target.index + 1}", Toast.LENGTH_SHORT).show()
                        }
                    }
                    is DropTarget.Pad -> {
                        patternConsolidatePrompt = PatternConsolidatePrompt(srcIdx, target.padIndex)
                    }
                    null -> Unit
                }
            }
        }
    }

    // Refresh Browser Folder Contents when BROWSER tab is opened or folder changes
    suspend fun refreshCurrentBrowserFolder() {
        val root = browserRoots.firstOrNull { it.id == selectedRootId } ?: browserRoots.firstOrNull() ?: return
        isBrowserLoading = true
        val list = if (root.treeUriString != null) {
            val treeUri = Uri.parse(root.treeUriString)
            val docId = browserSafDocStack.lastOrNull()?.first
            MediaFolderStore.listSafTreeFolder(context, treeUri, docId)
        } else {
            val dir = browserLocalStack.lastOrNull() ?: File(root.localPath ?: MediaFolderStore.getKitsDir(context).absolutePath)
            MediaFolderStore.listLocalFolder(dir)
        }
        browserEntries = list
        isBrowserLoading = false
    }

    LaunchedEffect(activeBottomTab, selectedRootId, browserLocalStack, browserSafDocStack, browserRoots) {
        if (activeBottomTab == 4) {
            refreshCurrentBrowserFolder()
        }
    }

    fun applyFxPresetParams(paramsObj: JSONObject) {
        val mapping = mapOf(
            "master_gain" to NativeEngine.PARAM_MASTER_GAIN,
            "filter_cutoff" to NativeEngine.PARAM_FILTER_CUTOFF,
            "filter_res" to NativeEngine.PARAM_FILTER_RES,
            "master_pitch" to NativeEngine.PARAM_MASTER_PITCH,
            "crush_depth" to NativeEngine.PARAM_BITCRUSH,
            "bitcrush" to NativeEngine.PARAM_BITCRUSH,
            "drive" to NativeEngine.PARAM_DRIVE,
            "reverb_size" to NativeEngine.PARAM_REVERB,
            "reverb" to NativeEngine.PARAM_REVERB,
            "delay_time" to NativeEngine.PARAM_DELAY,
            "delay" to NativeEngine.PARAM_DELAY,
            "swing" to NativeEngine.PARAM_SWING,
            "filter_bypass" to NativeEngine.PARAM_FILTER_BYPASS,
            "filter_type" to NativeEngine.PARAM_FILTER_TYPE,
            "filter_wet" to NativeEngine.PARAM_FILTER_WET,
            "crush_bypass" to NativeEngine.PARAM_CRUSH_BYPASS,
            "crush_rate" to NativeEngine.PARAM_CRUSH_RATE,
            "crush_wet" to NativeEngine.PARAM_CRUSH_WET,
            "delay_bypass" to NativeEngine.PARAM_DELAY_BYPASS,
            "delay_feedback" to NativeEngine.PARAM_DELAY_FEEDBACK,
            "delay_wet" to NativeEngine.PARAM_DELAY_WET,
            "reverb_bypass" to NativeEngine.PARAM_REVERB_BYPASS,
            "reverb_damp" to NativeEngine.PARAM_REVERB_DAMP,
            "reverb_wet" to NativeEngine.PARAM_REVERB_WET,
            "comp_bypass" to NativeEngine.PARAM_COMP_BYPASS,
            "comp_thresh" to NativeEngine.PARAM_COMP_THRESH,
            "comp_ratio" to NativeEngine.PARAM_COMP_RATIO,
            "comp_attack" to NativeEngine.PARAM_COMP_ATTACK,
            "comp_release" to NativeEngine.PARAM_COMP_RELEASE,
            "comp_makeup" to NativeEngine.PARAM_COMP_MAKEUP,
            "comp_wet" to NativeEngine.PARAM_COMP_WET
        )
        val keys = paramsObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val paramId = mapping[k] ?: continue
            NativeEngine.setParam(paramId, paramsObj.optDouble(k, 0.0).toFloat())
        }
    }

    val applyAudioHardwareConfig: (Int, Int) -> Unit = { sr, burst ->
        sampleRate = sr
        bufferSize = burst
        NativeEngine.setAudioDefaults(sr, burst)
        coroutineScope.launch(Dispatchers.IO) {
            if (isEngineRunning) {
                NativeEngine.restartStream(sr, burst)
                sampleRate = NativeEngine.getSampleRate()
                bufferSize = NativeEngine.getBufferSize()
            }
        }
    }

    val handleBrowserPreviewToggle: (BrowserEntry) -> Unit = { entry ->
        if (activePreviewName == entry.name && isPreviewPlaying) {
            NativeEngine.stopPreview()
            isPreviewPlaying = false
        } else {
            coroutineScope.launch {
                val targetRate = if (sampleRate > 0) sampleRate else 48000
                if (entry.fileType == BrowserFileType.AUDIO) {
                    val res = if (entry.localFile != null) AudioDecoder.decodeAudioFile(entry.localFile, targetRate)
                    else if (entry.uri != null) AudioDecoder.decodeAudioUri(context, entry.uri, targetRate)
                    else Result.failure(Exception("Missing file URI"))
                    res.onSuccess { dec ->
                        activePreviewName = entry.name
                        previewProgressNorm = 0f
                        NativeEngine.loadAndPlayPreview(dec.directBuffer, dec.frames, dec.sampleRate, previewLoop)
                        isPreviewPlaying = true
                    }.onFailure { err ->
                        Toast.makeText(context, "Preview failed: ${err.message}", Toast.LENGTH_SHORT).show()
                    }
                } else if (entry.fileType == BrowserFileType.MIDI) {
                    val parsed = withContext(Dispatchers.IO) {
                        val stream = entry.localFile?.inputStream() ?: entry.uri?.let { context.contentResolver.openInputStream(it) }
                        stream?.use { MidiFileParser.parseStream(it, entry.name).getOrNull() }
                    }
                    if (parsed != null && parsed.notes.isNotEmpty()) {
                        val dec = withContext(Dispatchers.Default) {
                            MidiFileParser.synthesizeMidiPreview(parsed, targetRate)
                        }
                        activePreviewName = "${entry.name} (${"%.0f".format(parsed.detectedBpm)} BPM)"
                        previewProgressNorm = 0f
                        NativeEngine.loadAndPlayPreview(dec.directBuffer, dec.frames, dec.sampleRate, previewLoop)
                        isPreviewPlaying = true
                    } else {
                        Toast.makeText(context, "MIDI has no playable notes", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val loadBrowserEntryToPad: (BrowserEntry, Int, Boolean) -> Unit = { entry, padIndex, switchToSample ->
        // Instant zero-popup injection when dropping/loading SYNFONEX synth onto any pad
        if (entry.fileType == BrowserFileType.PLUGIN_SYNTH) {
            NativeEngine.setSynfonexEnabled(padIndex, true)
            NativeEngine.loadSynfonexPreset(padIndex, 0)
            pads[padIndex] = (pads[padIndex] ?: PadUiModel(padIndex)).copy(
                isLoaded = true,
                name = "SYNFONEX",
                durationSec = 0f,
                waveform = FloatArray(0),
                isSynfonex = true,
                synfonexPresetId = 0
            )
            selectedPadIndex = padIndex
            activePadBank = padIndex / 16
            returnToSampleAfterBrowserLoad = false
            activeBottomTab = 0
            triggerAutoSave()
            Toast.makeText(context, "SYNFONEX -> ${padSymbolLabel(padIndex)}", Toast.LENGTH_SHORT).show()
        } else {
            coroutineScope.launch {
                val targetRate = if (sampleRate > 0) sampleRate else 48000
                val res = if (entry.localFile != null) AudioDecoder.decodeAudioFile(entry.localFile, targetRate)
                else if (entry.uri != null) AudioDecoder.decodeAudioUri(context, entry.uri, targetRate)
                else Result.failure(Exception("Missing URI"))
                res.onSuccess { dec ->
                    if (NativeEngine.loadSample(padIndex, dec.directBuffer, dec.frames, dec.sampleRate)) {
                        NativeEngine.setSynfonexEnabled(padIndex, false)
                        pads[padIndex] = (pads[padIndex] ?: PadUiModel(padIndex)).copy(
                            isLoaded = true,
                            name = dec.name,
                            durationSec = dec.durationSec,
                            waveform = dec.waveform,
                            isSynfonex = false
                        )
                    selectedPadIndex = padIndex
                    activePadBank = padIndex / 16
                    triggerAutoSave()
                    if (switchToSample || returnToSampleAfterBrowserLoad) {
                        returnToSampleAfterBrowserLoad = false
                        activeBottomTab = 0
                    }
                    Toast.makeText(context, "Loaded into ${padSymbolLabel(padIndex)}", Toast.LENGTH_SHORT).show()
                }
                }.onFailure { err ->
                    Toast.makeText(context, "Load error: ${err.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val handleBrowserLoadToPad: (BrowserEntry) -> Unit = { entry ->
        val padIndex = if (returnToSampleAfterBrowserLoad) targetPadForImport else selectedPadIndex
        loadBrowserEntryToPad(entry, padIndex, false)
    }

    val handleBrowserLoadToTimeline: (BrowserEntry) -> Unit = { entry ->
        val usedIndices = timelineTracks.filter { it.isLoaded }.map { it.trackIndex }.toSet()
        val slotIdx = (0 until NativeEngine.MAX_TIMELINE_TRACKS).firstOrNull { it !in usedIndices }
        if (slotIdx == null) {
            Toast.makeText(context, "Timeline limit reached (${NativeEngine.MAX_TIMELINE_TRACKS} tracks)", Toast.LENGTH_SHORT).show()
        } else {
            coroutineScope.launch {
                val targetRate = if (sampleRate > 0) sampleRate else 48000
                val res = if (entry.localFile != null) AudioDecoder.decodeAudioFile(entry.localFile, targetRate)
                else if (entry.uri != null) AudioDecoder.decodeAudioUri(context, entry.uri, targetRate)
                else Result.failure(Exception("Missing URI"))
                res.onSuccess { dec ->
                    val targetInsert = pendingTimelineInsert
                    pendingTimelineInsert = null
                    val startBeat = targetInsert?.first ?: 0f
                    val laneIdx = (targetInsert?.second ?: slotIdx).coerceIn(0, 7)
                    val bpmRes = SmartBpmAnalyzer.analyze(
                        stereoFloatBuffer = dec.directBuffer,
                        frames = dec.frames,
                        sampleRate = dec.sampleRate,
                        hintIsVocal = SmartBpmAnalyzer.isVocalFileName(dec.name),
                        context = context
                    )
                    if (NativeEngine.loadTimelineClip(slotIdx, dec.directBuffer, dec.frames, dec.sampleRate)) {
                        val fitBpm = if (bpmRes.isVocalLike) {
                            SmartBpmAnalyzer.bestOctaveMatch(bpmRes.bpm, projectBpm)
                        } else {
                            bpmRes.bpm
                        }
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_START_BEAT, startBeat)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, fitBpm)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_GAIN, 0.90f)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_MUTE, 0f)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                        val trackCfg = TimelineTrackConfig(
                            trackIndex = slotIdx,
                            name = dec.name,
                            fileName = "timeline_$slotIdx.wav",
                            detectedBpm = bpmRes.bpm,
                            bpmConfidence = bpmRes.confidence,
                            sourceBpm = fitBpm,
                            startBeat = startBeat,
                            gain = 0.90f,
                            mute = false,
                            stretchEnabled = true,
                            isLoaded = true,
                            durationSec = dec.durationSec,
                            laneIndex = laneIdx,
                            waveformPeaks = dec.waveform.toList(),
                            sampleId = dec.sampleId
                        )
                        timelineTracks = (timelineTracks.filterNot { it.trackIndex == slotIdx } + trackCfg).sortedBy { it.trackIndex }
                        triggerAutoSave()
                        activeBottomTab = 3
                        pendingSmartBpmFit = PendingSmartBpmFit(
                            trackIndex = slotIdx,
                            clipName = dec.name,
                            analysis = bpmRes
                        )
                        Toast.makeText(
                            context,
                            "T${slotIdx + 1} • ${bpmRes.modeLabel} %.1f BPM".format(bpmRes.bpm),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    val handleBrowserAudioDragStart: (BrowserEntry, Offset) -> Unit = { entry, rootOffset ->
        draggingBrowserEntry = entry
        browserDragRootOffset = rootOffset
        browserDragHoverTab = null
        browserDragTargetPad = null
        browserDragTargetLane = null
        showBrowserPadDock = false
        showBrowserTimelineDock = false
    }

    val handleBrowserAudioDragMove: (Offset) -> Unit = { rootOffset ->
        browserDragRootOffset = rootOffset
        val hitTab = tabBounds.entries.firstOrNull { (_, r) -> r.contains(rootOffset) }?.key
        browserDragHoverTab = hitTab
        when (hitTab) {
            0 -> {
                showBrowserPadDock = true
                showBrowserTimelineDock = false
            }
            3 -> {
                showBrowserTimelineDock = true
                showBrowserPadDock = false
            }
        }
        val hitDockPad = if (showBrowserPadDock) {
            browserPadDropBounds.entries.firstOrNull { (_, r) -> r.contains(rootOffset) }?.key
        } else null
        browserDragTargetPad = hitDockPad
        val hitDockLane = if (showBrowserTimelineDock) {
            browserTimelineDropBounds.entries.firstOrNull { (_, r) -> r.contains(rootOffset) }?.key
        } else null
        browserDragTargetLane = hitDockLane
    }

    val clearBrowserAudioDrag: () -> Unit = {
        draggingBrowserEntry = null
        browserDragHoverTab = null
        browserDragTargetPad = null
        browserDragTargetLane = null
        showBrowserPadDock = false
        showBrowserTimelineDock = false
        browserPadDropBounds.clear()
        browserTimelineDropBounds.clear()
    }

    val handleBrowserAudioDragEnd: () -> Unit = {
        val entry = draggingBrowserEntry
        val hoverTab = browserDragHoverTab
        val targetPad = browserDragTargetPad
        val targetLane = browserDragTargetLane
        clearBrowserAudioDrag()
        if (entry != null) {
            when {
                targetPad != null -> {
                    val absolutePadIdx = activePadBank * 16 + targetPad
                    loadBrowserEntryToPad(entry, absolutePadIdx, true)
                }
                targetLane != null -> {
                    pendingTimelineInsert = Pair(0f, targetLane)
                    handleBrowserLoadToTimeline(entry)
                }
                hoverTab == 0 -> {
                    loadBrowserEntryToPad(entry, selectedPadIndex, true)
                }
                hoverTab == 3 -> {
                    handleBrowserLoadToTimeline(entry)
                }
            }
        }
    }

    val handleBrowserImportMidi: (BrowserEntry) -> Unit = { entry ->
        coroutineScope.launch {
            val parsed = withContext(Dispatchers.IO) {
                val stream = entry.localFile?.inputStream() ?: entry.uri?.let { context.contentResolver.openInputStream(it) }
                stream?.use { MidiFileParser.parseStream(it, entry.name).getOrNull() }
            }
            if (parsed != null && parsed.notes.isNotEmpty()) {
                val newSlot = PatternSlotConfig(
                    index = activePatternIndex,
                    lengthSteps = parsed.suggestedLengthSteps.coerceIn(8, NativeEngine.MAX_STEPS),
                    notes = parsed.notes
                )
                commitPatternSlot(activePatternIndex, newSlot, true)
                NativeEngine.setBpm(parsed.detectedBpm)
                projectBpm = parsed.detectedBpm
                activeBottomTab = 1
                Toast.makeText(
                    context,
                    "Imported ${parsed.notes.size} MIDI notes into P${activePatternIndex + 1}",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                Toast.makeText(context, "No MIDI notes found in ${entry.name}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val handleBrowserImportKitZip: (BrowserEntry) -> Unit = { entry ->
        coroutineScope.launch {
            isProjectLoading = true
            projectLoadingText = "Importing kit ${entry.name}..."
            projectLoadingProgress = 0.2f
            runCatching {
                val stream = entry.localFile?.inputStream() ?: entry.uri?.let { context.contentResolver.openInputStream(it) }
                stream?.use { inStream ->
                    val impRes = ProjectManager.importKitZip(inStream, ProjectManager.getDefaultProjectDir(context))
                    if (impRes.isSuccess) {
                        val loadRes = ProjectManager.loadProject(
                            context = context,
                            projectDir = ProjectManager.getDefaultProjectDir(context),
                            targetSampleRate = if (sampleRate > 0) sampleRate else 48000,
                            onProgress = { p, s -> projectLoadingProgress = p; projectLoadingText = s }
                        )
                        loadRes.onSuccess { data ->
                            applyLoadedProjectData(data)
                            Toast.makeText(context, "Kit restored from ${entry.name}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            isProjectLoading = false
        }
    }

    val handleBrowserLoadPatchJson: (BrowserEntry) -> Unit = { entry ->
        coroutineScope.launch {
            val jsonText = withContext(Dispatchers.IO) {
                runCatching {
                    entry.localFile?.readText()
                        ?: entry.uri?.let { context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() } }
                }.getOrNull()
            }
            if (jsonText.isNullOrBlank()) {
                Toast.makeText(context, "Unable to read ${entry.name}", Toast.LENGTH_SHORT).show()
            } else {
                runCatching {
                    val root = JSONObject(jsonText)
                    when {
                        root.has("tracks") -> {
                            if (NativeEngine.importPatternJson(jsonText)) {
                                val captured = PatternBankUtils.captureEngineNotes()
                                val len = root.optInt("lengthSteps", 16).coerceIn(8, NativeEngine.MAX_STEPS)
                                val newSlot = PatternSlotConfig(index = activePatternIndex, lengthSteps = len, notes = captured)
                                commitPatternSlot(activePatternIndex, newSlot, true)
                                activeBottomTab = 1
                                Toast.makeText(context, "Pattern patch applied to P${activePatternIndex + 1}", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Invalid pattern JSON", Toast.LENGTH_SHORT).show()
                            }
                        }
                        root.has("params") -> {
                            applyFxPresetParams(root.getJSONObject("params"))
                            triggerAutoSave()
                            val presetName = root.optString("name", entry.name)
                            Toast.makeText(context, "FX Patch applied: $presetName", Toast.LENGTH_SHORT).show()
                        }
                        root.has("pads") && entry.localFile?.parentFile != null -> {
                            isProjectLoading = true
                            projectLoadingText = "Loading project ${entry.name}..."
                            projectLoadingProgress = 0.2f
                            val loadRes = ProjectManager.loadProject(
                                context = context,
                                projectDir = entry.localFile.parentFile!!,
                                targetSampleRate = if (sampleRate > 0) sampleRate else 48000,
                                onProgress = { p, s -> projectLoadingProgress = p; projectLoadingText = s }
                            )
                            loadRes.onSuccess { data ->
                                applyLoadedProjectData(data)
                                Toast.makeText(context, "Project patch loaded!", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, "Patch load failed: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                            isProjectLoading = false
                        }
                        else -> {
                            Toast.makeText(context, "Use a .zip kit to restore project WAVs across folders", Toast.LENGTH_SHORT).show()
                        }
                    }
                }.onFailure { err ->
                    isProjectLoading = false
                    Toast.makeText(context, "Patch error: ${err.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Dynamic CPU & rendering throttling scheduler synced with active workspace & theme
    val activeWorkspace = when {
        showPianoRoll -> com.example.core.ActiveWorkspace.PIANO_ROLL
        activeBottomTab == 1 -> com.example.core.ActiveWorkspace.SEQUENCER
        activeBottomTab == 2 -> com.example.core.ActiveWorkspace.MIXER
        activeBottomTab == 3 -> com.example.core.ActiveWorkspace.TIMELINE
        activeBottomTab == 4 -> com.example.core.ActiveWorkspace.BROWSER
        activeBottomTab == 5 -> com.example.core.ActiveWorkspace.MIXDOWN
        else -> com.example.core.ActiveWorkspace.PADS
    }
    LaunchedEffect(activeWorkspace, themeStyle) {
        com.example.core.PerformanceScheduler.setWorkspace(activeWorkspace)
        com.example.core.PerformanceScheduler.setLowPowerTheme(themeStyle.isLowPower)
    }

    // Telemetry polled off the UI thread on AppDispatchers.Telemetry (throttled per workspace)
    LaunchedEffect(isEngineRunning) {
        var slowTick = 0
        var lastPeakHold = peakHold
        while (isActive) {
            if (isEngineRunning) {
                val heavyGestureNow = com.example.core.PerformanceScheduler.isHeavyGestureActive()
                val autoClipsSnap = timelineAutomationClips
                val prevPatVer = lastPatternVersion
                val activePatIdxSnap = activePatternIndex
                val activeTabSnap = activeBottomTab
                val pianoRollOpenSnap = showPianoRoll
                val settingsOpenSnap = showSettingsDialog
                val needPeakMeter = activeTabSnap == 2 || (seqIsPlaying && activeTabSnap != 4)
                val needSeqPlayhead = activeTabSnap == 1 || pianoRollOpenSnap || (activeTabSnap == 0 && autoClipsSnap.isNotEmpty())
                val needTimelineBeat = activeTabSnap == 3 || activeTabSnap == 1 || playbackSongMode
                val doSlowPoll = !heavyGestureNow && (slowTick % 8 == 0)
                slowTick++

                val snap = withContext(AppDispatchers.Telemetry) {
                    val curPeak = if (needPeakMeter) NativeEngine.getPeakLevel() else 0f
                    val nextHold = if (needPeakMeter) {
                        if (curPeak > lastPeakHold) curPeak else (lastPeakHold * 0.94f).coerceAtLeast(0f)
                    } else 0f
                    lastPeakHold = nextHold

                    val engPlay = NativeEngine.isPlaying()
                    val engRec = NativeEngine.isRecording()
                    val engMetro = NativeEngine.isMetronomeEnabled()
                    val stepF = if (engPlay && needSeqPlayhead) NativeEngine.getPlayheadStepFloat() else -1f
                    val beatNow = if ((engPlay && needTimelineBeat) || (!engPlay && timelinePlayheadBeat != 0f)) NativeEngine.getTimelinePlayheadBeat() else timelinePlayheadBeat
                    val activePatLenBeatsSnap = (patternBank.getOrElse(activePatIdxSnap) { PatternSlotConfig(activePatIdxSnap) }.lengthSteps / 4f).coerceAtLeast(1f)
                    val autoMap = if (!heavyGestureNow && engPlay && autoClipsSnap.isNotEmpty()) {
                        val evalBeat = if (playbackSongMode) beatNow else (stepF.coerceAtLeast(0f) * 0.25f)
                        evaluateAutomationClipsMap(
                            clips = autoClipsSnap,
                            beat = evalBeat,
                            activePatternIndex = activePatIdxSnap,
                            isSongMode = playbackSongMode,
                            patternLengthBeats = activePatLenBeatsSnap
                        )
                    } else null

                    val patVer = if (!heavyGestureNow) NativeEngine.getPatternVersion() else prevPatVer
                    val capturedNotes = if (!heavyGestureNow && patVer != prevPatVer) PatternBankUtils.captureEngineNotes() else null

                    val prevPlayNow = NativeEngine.isPreviewPlaying()
                    val prevNorm = if (prevPlayNow) NativeEngine.getPreviewPositionNorm() else -1f

                    val cpu = if (doSlowPoll && settingsOpenSnap) (NativeEngine.getCpuLoad() * 100f).coerceIn(0f, 100f) else -1f
                    val xr = if (doSlowPoll && settingsOpenSnap) NativeEngine.getXRunCount() else -1
                    val lat = if (doSlowPoll && settingsOpenSnap) NativeEngine.getLatencyMillis() else -1f
                    val sr = if (doSlowPoll && settingsOpenSnap) NativeEngine.getSampleRate() else -1
                    val buf = if (doSlowPoll && settingsOpenSnap) NativeEngine.getBufferSize() else -1
                    val voices = if (doSlowPoll && settingsOpenSnap) NativeEngine.getActiveVoiceCount() else -1
                    val bpm = if (doSlowPoll) NativeEngine.getBpm() else -1f

                    com.example.core.EngineTelemetrySnapshot(
                        peak = curPeak,
                        hold = nextHold,
                        playing = engPlay,
                        recording = engRec,
                        metro = engMetro,
                        stepFloat = stepF,
                        beat = beatNow,
                        autos = autoMap,
                        patVersion = patVer,
                        notes = capturedNotes,
                        prevPlaying = prevPlayNow,
                        prevPos = prevNorm,
                        cpuVal = cpu,
                        xruns = xr,
                        latency = lat,
                        rate = sr,
                        buffer = buf,
                        voiceCount = voices,
                        bpmVal = bpm
                    )
                }

                // Coarser deadband avoids redundant root recompositions from sub-percent noise
                if (needPeakMeter && (abs(peakLevel - snap.peak) > 0.025f || (snap.peak == 0f && peakLevel != 0f))) {
                    peakLevel = snap.peak
                }
                if (needPeakMeter && (abs(peakHold - snap.hold) > 0.025f || (snap.hold == 0f && peakHold != 0f))) {
                    peakHold = snap.hold
                }
                if (settingsOpenSnap) {
                    if (snap.cpuVal >= 0f && abs(cpuLoad - snap.cpuVal) > 0.25f) cpuLoad = snap.cpuVal
                    if (snap.xruns >= 0 && xrunCount != snap.xruns) xrunCount = snap.xruns
                    if (snap.latency >= 0f && abs(latencyMs - snap.latency) > 0.1f) latencyMs = snap.latency
                    if (snap.rate > 0 && sampleRate != snap.rate) sampleRate = snap.rate
                    if (snap.buffer > 0 && bufferSize != snap.buffer) bufferSize = snap.buffer
                    if (snap.voiceCount >= 0 && activeVoiceCount != snap.voiceCount) activeVoiceCount = snap.voiceCount
                }
                if (snap.bpmVal > 0f && abs(projectBpm - snap.bpmVal) > 0.05f) projectBpm = snap.bpmVal

                if (seqIsPlaying != snap.playing) seqIsPlaying = snap.playing
                if (seqIsRecording != snap.recording) seqIsRecording = snap.recording
                if (seqMetronome != snap.metro) seqMetronome = snap.metro

                if (snap.playing) {
                    // Deadband ~1/25 step: sub-step jitter no longer invalidates the root composable every tick.
                    if (snap.stepFloat >= 0f && abs(seqPlayheadFloat - snap.stepFloat) > 0.04f) {
                        seqPlayheadFloat = snap.stepFloat
                    }
                    if (needTimelineBeat && abs(timelinePlayheadBeat - snap.beat) > 0.02f) {
                        timelinePlayheadBeat = snap.beat
                    }
                    if (snap.autos != null) {
                        val cur = liveAutomationValues
                        val changed = cur.size != snap.autos.size || snap.autos.any { (k, v) ->
                            val prevV = cur[k]
                            prevV == null || abs(prevV - v) > 0.005f
                        }
                        if (changed) {
                            liveAutomationValues = snap.autos
                        }
                    } else if (!heavyGestureNow && liveAutomationValues.isNotEmpty()) {
                        liveAutomationValues = emptyMap()
                    }
                } else {
                    if (abs(timelinePlayheadBeat - snap.beat) > 0.002f) timelinePlayheadBeat = snap.beat
                    if (liveAutomationValues.isNotEmpty()) liveAutomationValues = emptyMap()
                }

                if (snap.notes != null && snap.patVersion != lastPatternVersion) {
                    lastPatternVersion = snap.patVersion
                    val curSlot = patternBank.getOrElse(activePatIdxSnap) { PatternSlotConfig(activePatIdxSnap) }
                    patternBank = patternBank.mapIndexed { i, it ->
                        if (i == activePatIdxSnap) curSlot.copy(index = activePatIdxSnap, notes = snap.notes) else it.copy(index = i)
                    }
                }

                if (isPreviewPlaying != snap.prevPlaying) isPreviewPlaying = snap.prevPlaying
                if (snap.prevPos >= 0f && abs(previewProgressNorm - snap.prevPos) > 0.005f) {
                    previewProgressNorm = snap.prevPos
                }

                // Update live recorded MIDI & automation curves on Timeline while recording (zero idle overhead)
                if (masterCaptureSession.isRecording) {
                    val curVer = masterCaptureSession.liveVersion
                    if (curVer != lastLiveRecVersion) {
                        lastLiveRecVersion = curVer
                        val live = masterCaptureSession.liveSnapshot()
                        liveRecordedNotes = live.noteEvents
                        liveRecordedAutomations = live.automationEvents
                    }
                } else if (liveRecordedNotes.isNotEmpty() || liveRecordedAutomations.isNotEmpty()) {
                    liveRecordedNotes = emptyList()
                    liveRecordedAutomations = emptyList()
                }
            }
            val nextDelay = com.example.core.PerformanceScheduler.telemetryIntervalMs(
                workspace = com.example.core.PerformanceScheduler.workspace.value,
                isPlaying = seqIsPlaying,
                lowPower = com.example.core.PerformanceScheduler.lowPowerTheme.value
            )
            delay(nextDelay)
        }
    }

    CompositionLocalProvider(
        LocalAutomationCreator provides { spec: AutomationTargetSpec ->
            // Show dual-destination selector: Global Timeline OR Pattern-Exclusive
            pendingAutoClipSpec = spec
        },
        LocalAutomationRecorder provides { spec: AutomationTargetSpec ->
            masterCaptureSession.recordAutomation(spec)
        },
        LocalXyzPadLauncher provides { spec: AutomationTargetSpec ->
            activeXyzSpec = spec
        },
        LocalLiveAutomationValues provides liveAutomationValues
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(visuals.bgPrimary)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                        if (down != null) {
                            PopupAnchorRegistry.recordTap(down.position.x, down.position.y)
                        }
                    }
                }
            }
    ) {
        if (!bgImagePath.isNullOrBlank()) {
            AppBackgroundLayer(
                imagePath = bgImagePath,
                scaleMode = bgScaleMode,
                paused = com.example.core.PerformanceScheduler.shouldPauseAnimatedBackground(
                    workspace = activeWorkspace,
                    lowPower = themeStyle.isLowPower
                )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = bgDimAlpha))
            )
        }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val isLandscape = maxWidth > maxHeight
            val isCompactHeight = maxHeight < 650.dp
            val viewportWidthDp = maxWidth
            val viewportHeightDp = maxHeight
            val viewportWidthPx = constraints.maxWidth.toFloat()
            val viewportHeightPx = constraints.maxHeight.toFloat()
            val barDensity = androidx.compose.ui.platform.LocalDensity.current

            var topBarLiveDragX by remember { mutableFloatStateOf(0f) }
            var topBarLiveDragY by remember { mutableFloatStateOf(0f) }
            var topBarLiveScale by remember(modularLayoutState.topBarScale) { mutableFloatStateOf(modularLayoutState.topBarScale) }
            var topBarLiveWidthFrac by remember(modularLayoutState.topBarWidthFrac) { mutableFloatStateOf(modularLayoutState.topBarWidthFrac) }
            var topBarIsFreeActive by remember { mutableStateOf(false) }
            var topBarDockDragActive by remember { mutableStateOf(false) }
            var topBarDockDragDyPx by remember { mutableFloatStateOf(0f) }

            val commitTopBarFreePlacement: (Boolean, Float, Float, Float, Float) -> Unit = { floating, xFrac, yFrac, wFrac, scale ->
                val next = setTopBarFreePlacement(
                    state = modularLayoutState,
                    floating = floating,
                    xFrac = xFrac,
                    yFrac = yFrac,
                    widthFrac = wFrac,
                    scale = scale
                )
                modularLayoutState = next
                modularLayoutStore.save(next)
            }
            val resetTopBarAction: () -> Unit = {
                showTopTransportPopup = false
                showMrecConfigPopup = false
                topBarLiveDragX = 0f
                topBarLiveDragY = 0f
                topBarLiveScale = 1f
                topBarLiveWidthFrac = 1f
                topBarIsFreeActive = false
                topBarDockDragActive = false
                topBarDockDragDyPx = 0f
                val next = resetTopBarFreePlacement(modularLayoutState)
                modularLayoutState = next
                modularLayoutStore.save(next)
            }
            val detachTopBarToFloating: (dxPx: Float, dyPx: Float, nextScale: Float?, nextWidthFrac: Float?) -> Unit = { dxPx, dyPx, nextScale, nextWidthFrac ->
                showTopTransportPopup = false
                showMrecConfigPopup = false
                topBarDockDragActive = false
                topBarDockDragDyPx = 0f
                val startY = if (modularLayoutState.topBarOnBottom) 1f else 0f
                val verticalDockThresholdPx = with(barDensity) { 42.dp.toPx() }
                // Normal vertical drag while docked magnetically snaps cleanly to TOP or BOTTOM rail (zero overlap!)
                if (nextScale == null && nextWidthFrac == null &&
                    abs(dyPx) >= verticalDockThresholdPx &&
                    abs(dyPx) >= abs(dxPx) * 0.85f
                ) {
                    val targetBottom = dyPx > 0f
                    val next = setTopBarOnBottom(modularLayoutState, targetBottom)
                    modularLayoutState = next
                    modularLayoutStore.save(next)
                } else {
                    val wFrac = (nextWidthFrac ?: if (nextScale != null) (0.72f * nextScale) else 0.78f).coerceIn(MIN_TOP_BAR_WIDTH_FRAC, MAX_TOP_BAR_WIDTH_FRAC)
                    val sc = (nextScale ?: 0.90f).coerceIn(MIN_TOP_BAR_SCALE, MAX_TOP_BAR_SCALE)
                    val renderedWPx = with(barDensity) { (viewportWidthDp * wFrac).coerceIn(136.dp, viewportWidthDp).toPx() } * sc
                    val renderedHPx = with(barDensity) { 48.dp.toPx() } * sc
                    val slackX = (viewportWidthPx - renderedWPx).coerceAtLeast(1f)
                    val slackY = (viewportHeightPx - renderedHPx).coerceAtLeast(1f)
                    val xFrac = (dxPx / slackX).coerceIn(0f, 1f)
                    val yFrac = (startY + dyPx / slackY).coerceIn(0f, 1f)
                    when (resolveTopBarDropZone(xFrac, yFrac, wFrac, sc, modularLayoutState.snapEnabled)) {
                        TopBarDropZone.DOCK_TOP -> {
                            val next = setTopBarOnBottom(modularLayoutState, false)
                            modularLayoutState = next
                            modularLayoutStore.save(next)
                        }
                        TopBarDropZone.DOCK_BOTTOM -> {
                            val next = setTopBarOnBottom(modularLayoutState, true)
                            modularLayoutState = next
                            modularLayoutStore.save(next)
                        }
                        TopBarDropZone.FLOATING -> {
                            commitTopBarFreePlacement(true, xFrac, yFrac, wFrac, sc)
                        }
                    }
                }
            }

            if (activeBottomTab != 0 && waveEditorPad == null) {
                BackHandler { activeBottomTab = 0 }
            }

            if (!isLandscape) {
                // PORTRAIT LAYOUT: TopBar (48dp) -> Koala Mode Tabs (48dp) -> Active Workspace
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                val renderPortraitTopBar: @Composable () -> Unit = {
                    TopBar(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        isEngineRunning = isEngineRunning,
                        isProjectPlaying = seqIsPlaying,
                        isRecording = seqIsRecording,
                        isMasterRecording = isMasterRecording,
                        metronomeEnabled = seqMetronome,
                        playbackSongMode = playbackSongMode,
                        showTopTransportPopup = showTopTransportPopup,
                        showMrecConfigPopup = showMrecConfigPopup,
                        masterRecorderConfig = masterRecorderConfig,
                        masterExportFormat = masterExportFormat,
                        bpm = projectBpm,
                        onSetBpm = { next ->
                            val clamped = next.coerceIn(40f, 240f)
                            projectBpm = clamped
                            NativeEngine.setBpm(clamped)
                        },
                        onAdjustBpm = { delta ->
                            val next = (projectBpm + delta).coerceIn(40f, 240f)
                            projectBpm = next
                            NativeEngine.setBpm(next)
                        },
                        onToggleMetronome = {
                            val next = !seqMetronome
                            NativeEngine.setMetronome(next)
                            seqMetronome = next
                        },
                        onTogglePlayMode = {
                            playbackSongMode = !playbackSongMode
                        },
                        onShowTopTransportPopup = { showTopTransportPopup = it },
                        onShowMrecConfigPopup = { showMrecConfigPopup = it },
                        onUpdateMasterRecorderConfig = { masterRecorderConfig = it },
                        onSelectMasterExportFormat = { masterExportFormat = it },
                        onStartMasterRecWithConfig = { cfg, fmt ->
                            masterRecorderConfig = cfg
                            masterExportFormat = fmt
                            showMrecConfigPopup = false
                            handleStartMasterRec(cfg)
                        },
                        onToggleMasterRec = {
                            if (isMasterRecording) {
                                handleStopMasterRecAndExport(masterExportFormat)
                            } else {
                                handleStartMasterRec(masterRecorderConfig)
                            }
                        },
                        activeVoices = activeVoiceCount,
                        latencyMs = latencyMs,
                        xrunCount = xrunCount,
                        peakLevel = { peakLevel },
                        routeInfo = audioRouteInfo,
                        layoutEditMode = layoutEditMode,
                        topBarOrder = modularLayoutState.topBarOrder,
                        topBarOnBottom = modularLayoutState.topBarOnBottom,
                        onReorderTopBarItem = { itemId, targetVisualIdx ->
                            val next = reorderTopBarItem(modularLayoutState, itemId, targetVisualIdx)
                            modularLayoutState = next
                            modularLayoutStore.save(next)
                        },
                        onSetTopBarOnBottom = { onBottom ->
                            val next = setTopBarOnBottom(modularLayoutState, onBottom)
                            modularLayoutState = next
                            modularLayoutStore.save(next)
                        },
                        onResetTopBar = resetTopBarAction,
                        onDetachToFloating = detachTopBarToFloating,
                        onDockDragPreview = { active, dyPx ->
                            topBarDockDragActive = active
                            topBarDockDragDyPx = dyPx
                        },
                        onToggleLayoutEditMode = { layoutEditMode = !layoutEditMode },
                        onToggleProjectPlay = {
                            val next = !seqIsPlaying
                            NativeEngine.setTimelineSongMode(playbackSongMode)
                            NativeEngine.setPlaying(next)
                            seqIsPlaying = next
                        },
                        onPanicStop = handlePanicStopAll,
                        onToggleRecord = { handleToggleLiveRecord() },
                        onOpenSettings = { showSettingsDialog = true },
                        onOpenRender = { showRenderDialog = true },
                        canUndo = seqUndoStack.isNotEmpty(),
                        canRedo = seqRedoStack.isNotEmpty(),
                        onUndo = { undoSequenceEdit() },
                        onRedo = { redoSequenceEdit() }
                    )
                }

                if (!modularLayoutState.topBarFloating && !modularLayoutState.topBarOnBottom) {
                    renderPortraitTopBar()
                }

                    KoalaModeTabBar(
                        activeTab = activeBottomTab,
                        tabOrder = modularLayoutState.tabOrder,
                        isEditMode = layoutEditMode,
                        highlightedTab = browserDragHoverTab ?: patternDragHoverTab,
                        onTabBoundsChanged = { idx, rect -> tabBounds[idx] = rect },
                        onReorderTab = { tabId, targetVisualIdx ->
                            val next = reorderTabBar(modularLayoutState, tabId, targetVisualIdx)
                            modularLayoutState = next
                            modularLayoutStore.save(next)
                        },
                        onSelectTab = { activeBottomTab = it }
                    )

                    if (audioRouteInfo.isBluetooth) {
                        BluetoothLatencyWarningBanner(deviceName = audioRouteInfo.deviceName)
                    }

                    if (isImporting) {
                        ImportProgressBanner(statusText = importStatusText)
                    }

                    // Full-app Modular Magnetic Layout Editor toolbar accessible across ALL 5 tabs
                    if (layoutEditMode && activeBottomTab in 0..4) {
                        val activeLayoutTab = WorkspaceLayoutTab.fromTabIndex(activeBottomTab)
                        ModularLayoutToolbar(
                            state = modularLayoutState,
                            activeTab = activeLayoutTab,
                            onSelectWorkspaceTab = { tab -> activeBottomTab = tab.id },
                            onSwapOrder = {
                                val next = swapWorkspaceTopPanels(modularLayoutState, activeLayoutTab)
                                modularLayoutState = next
                                layoutPadsOnTop = next.padsOnTop
                                layoutPrefs.edit().putBoolean("pads_on_top", next.padsOnTop).apply()
                                modularLayoutStore.save(next)
                            },
                            onSwapWorkspacePanels = { tab ->
                                val next = swapWorkspaceTopPanels(modularLayoutState, tab)
                                modularLayoutState = next
                                layoutPadsOnTop = next.padsOnTop
                                layoutPrefs.edit().putBoolean("pads_on_top", next.padsOnTop).apply()
                                modularLayoutStore.save(next)
                            },
                            onResizePanel = { panelId, delta ->
                                val next = adjustModularPanelHeightWeight(modularLayoutState, panelId, delta)
                                modularLayoutState = next
                                modularLayoutStore.save(next)
                            },
                            onResizeWidth = { panelId, deltaW ->
                                val next = adjustModularPanelWidthScale(modularLayoutState, panelId, deltaW)
                                modularLayoutState = next
                                modularLayoutStore.save(next)
                            },
                            onNudgePanel = { panelId, dx, dy ->
                                val next = nudgeModularPanelOffset(modularLayoutState, panelId, dx, dy)
                                modularLayoutState = next
                                modularLayoutStore.save(next)
                            },
                            onApplyPreset = { preset ->
                                val next = applyModularLayoutPreset(preset, modularLayoutState.snapEnabled)
                                modularLayoutState = next
                                layoutPadsOnTop = next.padsOnTop
                                layoutPrefs.edit().putBoolean("pads_on_top", next.padsOnTop).apply()
                                modularLayoutStore.save(next)
                            },
                            onToggleSnap = {
                                val next = modularLayoutState.copy(snapEnabled = !modularLayoutState.snapEnabled)
                                modularLayoutState = next
                                modularLayoutStore.save(next)
                            },
                            onReset = {
                                val next = resetWorkspaceLayout(modularLayoutState, activeLayoutTab)
                                modularLayoutState = next
                                if (activeLayoutTab == WorkspaceLayoutTab.SAMPLE) {
                                    layoutPadsOnTop = next.padsOnTop
                                    layoutPrefs.edit().putBoolean("pads_on_top", next.padsOnTop).apply()
                                }
                                modularLayoutStore.save(next)
                            },
                            onDone = { layoutEditMode = false }
                        )
                    }

                    when (activeBottomTab) {
                        0 -> {

                            val loadedCountsPerBank = IntArray(4) { b ->
                                (b * 16 until (b + 1) * 16).count { pads[it]?.isLoaded == true }
                            }
                            val currentPad = pads[selectedPadIndex] ?: PadUiModel(selectedPadIndex)
                            val editorSlot: @Composable () -> Unit = {
                                if (currentPad.isSynfonex) {
                                    SynfonexView(
                                        padIndex = currentPad.index,
                                        presetId = currentPad.synfonexPresetId,
                                        isRecording = seqIsRecording,
                                        isSongMode = playbackSongMode,
                                        playheadTick = { seqPlayheadFloat.toDouble() * 2.0 },
                                        onPresetChanged = { nextPreset ->
                                            val old = pads[currentPad.index] ?: currentPad
                                            pads[currentPad.index] = old.copy(synfonexPresetId = nextPreset)
                                            triggerAutoSave()
                                        },
                                        onOpenPianoMode = { idx -> handlePadPianoTap(idx) },
                                        onRemoveSynfonex = { idx ->
                                            NativeEngine.setSynfonexEnabled(idx, false)
                                            pads[idx] = PadUiModel(idx, isLoaded = false, name = "EMPTY", isSynfonex = false)
                                            triggerAutoSave()
                                            Toast.makeText(context, "SYNFONEX removed from ${padSymbolLabel(idx)}", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                } else {
                                PadInlineEditor(
                                    pad = currentPad,
                                    bpm = projectBpm,
                                    isEngineRunning = isEngineRunning,
                                    isCompactHeight = isCompactHeight,
                                    onUpdatePad = { updated ->
                                        pads[updated.index] = updated
                                        triggerAutoSave()
                                    },
                                    onRequestFullWaveEdit = { idx ->
                                        waveEditorPad = idx
                                    },
                                    onRequestImportAudio = { idx ->
                                        targetPadForImport = idx
                                        selectedPadIndex = idx
                                        returnToSampleAfterBrowserLoad = true
                                        activeBottomTab = 4
                                    },
                                    onDeletePad = { idx ->
                                        NativeEngine.clearPad(idx)
                                        NativeEngine.resetPadEq(idx)
                                        pads[idx] = PadUiModel(idx, isLoaded = false, name = "EMPTY")
                                        triggerAutoSave()
                                        Toast.makeText(context, "${padSymbolLabel(idx)} cleared", Toast.LENGTH_SHORT).show()
                                    },
                                    onTogglePianoMode = { idx -> handlePadPianoTap(idx) },
                                    onClonePad = { idx ->
                                        val src = pads[idx] ?: PadUiModel(idx)
                                        val dstIdx = (0 until NativeEngine.NUM_PADS).firstOrNull { pads[it]?.isLoaded != true }
                                        if (dstIdx == null) {
                                            Toast.makeText(context, "No empty pad slots available to clone", Toast.LENGTH_SHORT).show()
                                        } else {
                                            if (src.isLoaded) NativeEngine.copyPad(idx, dstIdx)
                                            pads[dstIdx] = src.copy(index = dstIdx, midiKeyboardMode = false)
                                            selectedPadIndex = dstIdx
                                            triggerAutoSave()
                                            Toast.makeText(context, "Cloned ${padSymbolLabel(idx)} -> ${padSymbolLabel(dstIdx)}", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onRemoveAudio = { idx ->
                                        val src = pads[idx] ?: PadUiModel(idx)
                                        NativeEngine.clearPad(idx)
                                        pads[idx] = src.copy(
                                            isLoaded = false,
                                            name = "EMPTY",
                                            durationSec = 0.0f,
                                            waveform = FloatArray(0)
                                        )
                                        triggerAutoSave()
                                        Toast.makeText(context, "${padSymbolLabel(idx)} audio removed", Toast.LENGTH_SHORT).show()
                                    }
                                )
                                }
                            }
                            val gridSlot: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    PlayStationBankBar(
                                        activeBank = activePadBank,
                                        loadedCounts = loadedCountsPerBank,
                                        highlightedBank = dragHighlightedBank,
                                        onBankBoundsChanged = { b, rect -> bankTabBounds[b] = rect },
                                        onSelectBank = { b ->
                                            activePadBank = b
                                            if (selectedPadIndex / 16 != b) {
                                                selectedPadIndex = b * 16
                                            }
                                        }
                                    )
                                    BoxWithConstraints(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val gridSize = minOf(maxWidth, maxHeight)
                                        PadGrid4x4(
                                            modifier = Modifier.size(gridSize),
                                            pads = pads,
                                            bankOffset = activePadBank * 16,
                                            selectedPadIndex = selectedPadIndex,
                                            isEnabled = !isProjectLoading,
                                            bankBounds = bankTabBounds,
                                            onBankHoverChanged = { dragHighlightedBank = it },
                                            onSelectBank = { b ->
                                                activePadBank = b
                                                if (selectedPadIndex / 16 != b) {
                                                    selectedPadIndex = b * 16
                                                }
                                            },
                                            onSelectPad = { index ->
                                                selectedPadIndex = index
                                            },
                                            onEmptyPadTap = { index ->
                                                selectedPadIndex = index
                                                targetPadForImport = index
                                                returnToSampleAfterBrowserLoad = true
                                                activeBottomTab = 4
                                            },
                                            onLongPress = { index ->
                                                selectedPadIndex = index
                                                showPadActionBar = true
                                            },
                                            onPadDragDrop = handlePadDragDrop,
                                            isCopyMode = effectiveCopyMode,
                                            isDeleteMode = deletePadMode,
                                            deleteSelectedPads = deleteSelectedPads,
                                            onToggleDeletePad = handleToggleDeletePad,
                                            onCopyPadDragDrop = handleCopyPadDragDrop,
                                            onPadGearTap = handlePadGearTap,
                                            onPadPianoTap = handlePadPianoTap,
                                            onUpdatePadMidiConfig = handleUpdatePadMidiConfig,
                                            isEditMode = layoutEditMode,
                                            padSlotOrder = modularLayoutState.padSlotOrder,
                                            padSizes = modularLayoutState.padSizes,
                                            onPadEditReorder = { srcPad, dstSlot ->
                                                val next = reorderPadMagneticSlot(modularLayoutState, activePadBank * 16, srcPad, dstSlot)
                                                modularLayoutState = next
                                                modularLayoutStore.save(next)
                                            },
                                            onPadEditResize = { pIdx, newScale ->
                                                val next = resizePadInLayout(modularLayoutState, pIdx, newScale)
                                                modularLayoutState = next
                                                modularLayoutStore.save(next)
                                            }
                                        )
                                    }
                                }
                            }

                            val padsSpec = modularLayoutState.specFor(ModularPanelId.PADS)
                            val editorSpec = modularLayoutState.specFor(ModularPanelId.EDITOR)
                            val padsWeight = padsSpec.heightWeight.coerceIn(0.50f, 1.80f)
                            val editorWeight = editorSpec.heightWeight.coerceIn(0.50f, 1.80f)
                            val swapSampleOrder: () -> Unit = {
                                val next = swapWorkspaceTopPanels(modularLayoutState, WorkspaceLayoutTab.SAMPLE)
                                modularLayoutState = next
                                layoutPadsOnTop = next.padsOnTop
                                layoutPrefs.edit().putBoolean("pads_on_top", next.padsOnTop).apply()
                                modularLayoutStore.save(next)
                            }
                            val moveSampleModule2D: (ModularPanelId, Float, Float, Float) -> Unit = { pId, dx, dy, thr ->
                                val next = applySampleModuleDrop(modularLayoutState, pId, dx, dy, thr)
                                modularLayoutState = next
                                layoutPadsOnTop = next.padsOnTop
                                layoutPrefs.edit().putBoolean("pads_on_top", next.padsOnTop).apply()
                                modularLayoutStore.save(next)
                            }
                            if (modularLayoutState.sampleSideBySide) {
                                // Harmonized 2-column side-by-side magnetic layout (persists cleanly after DONE!)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    val editorRowMod = Modifier
                                        .weight(editorSpec.widthScale.coerceIn(0.55f, 1.0f))
                                        .fillMaxHeight((editorWeight / 1.0f).coerceIn(0.55f, 1.0f))
                                        .align(Alignment.CenterVertically)
                                    val padsRowMod = Modifier
                                        .weight(padsSpec.widthScale.coerceIn(0.55f, 1.0f))
                                        .fillMaxHeight((padsWeight / 1.0f).coerceIn(0.55f, 1.0f))
                                        .align(Alignment.CenterVertically)
                                    val orderedIdsSample = modularLayoutState.panelsForWorkspace(WorkspaceLayoutTab.SAMPLE).map { it.id }
                                    orderedIdsSample.forEach { pid ->
                                        if (pid == ModularPanelId.PADS) {
                                            MagneticEditableModule(
                                                panelId = ModularPanelId.PADS,
                                                spec = padsSpec,
                                                isEditMode = layoutEditMode,
                                                snapEnabled = modularLayoutState.snapEnabled,
                                                canSwapVertical = true,
                                                onSetSize = { w, h ->
                                                    val next = setModularPanelSize(modularLayoutState, ModularPanelId.PADS, w, h)
                                                    modularLayoutState = next
                                                    modularLayoutStore.save(next)
                                                },
                                                onSwapOrder = swapSampleOrder,
                                                onMove2D = { dx, dy, thr -> moveSampleModule2D(ModularPanelId.PADS, dx, dy, thr) },
                                                onSetFreeOffset = { ox, oy ->
                                                    val next = setModularPanelFreeOffset(modularLayoutState, ModularPanelId.PADS, ox, oy)
                                                    modularLayoutState = next
                                                    modularLayoutStore.save(next)
                                                },
                                                modifier = padsRowMod
                                            ) { Column(modifier = Modifier.fillMaxSize()) { gridSlot() } }
                                        } else {
                                            MagneticEditableModule(
                                                panelId = ModularPanelId.EDITOR,
                                                spec = editorSpec,
                                                isEditMode = layoutEditMode,
                                                snapEnabled = modularLayoutState.snapEnabled,
                                                canSwapVertical = true,
                                                onSetSize = { w, h ->
                                                    val next = setModularPanelSize(modularLayoutState, ModularPanelId.EDITOR, w, h)
                                                    modularLayoutState = next
                                                    modularLayoutStore.save(next)
                                                },
                                                onSwapOrder = swapSampleOrder,
                                                onMove2D = { dx, dy, thr -> moveSampleModule2D(ModularPanelId.EDITOR, dx, dy, thr) },
                                                onSetFreeOffset = { ox, oy ->
                                                    val next = setModularPanelFreeOffset(modularLayoutState, ModularPanelId.EDITOR, ox, oy)
                                                    modularLayoutState = next
                                                    modularLayoutStore.save(next)
                                                },
                                                modifier = editorRowMod
                                            ) { editorSlot() }
                                        }
                                    }
                                }
                            } else {
                                val editorModifier = Modifier
                                    .fillMaxWidth(editorSpec.widthScale.coerceIn(0.55f, 1.0f))
                                    .align(Alignment.CenterHorizontally)
                                    .weight(editorWeight * 0.44f)
                                val padsModifier = Modifier
                                    .fillMaxWidth(padsSpec.widthScale.coerceIn(0.55f, 1.0f))
                                    .align(Alignment.CenterHorizontally)
                                    .weight(padsWeight * 0.56f)
                                if (modularLayoutState.padsOnTop) {
                                    MagneticEditableModule(
                                        panelId = ModularPanelId.PADS,
                                        spec = padsSpec,
                                        isEditMode = layoutEditMode,
                                        snapEnabled = modularLayoutState.snapEnabled,
                                        canSwapVertical = true,
                                        onSetSize = { w, h ->
                                            val next = setModularPanelSize(modularLayoutState, ModularPanelId.PADS, w, h)
                                            modularLayoutState = next
                                            modularLayoutStore.save(next)
                                        },
                                        onSwapOrder = swapSampleOrder,
                                        onMove2D = { dx, dy, thr -> moveSampleModule2D(ModularPanelId.PADS, dx, dy, thr) },
                                        onSetFreeOffset = { ox, oy ->
                                            val next = setModularPanelFreeOffset(modularLayoutState, ModularPanelId.PADS, ox, oy)
                                            modularLayoutState = next
                                            modularLayoutStore.save(next)
                                        },
                                        modifier = padsModifier
                                    ) { Column(modifier = Modifier.fillMaxSize()) { gridSlot() } }
                                    MagneticEditableModule(
                                        panelId = ModularPanelId.EDITOR,
                                        spec = editorSpec,
                                        isEditMode = layoutEditMode,
                                        snapEnabled = modularLayoutState.snapEnabled,
                                        canSwapVertical = true,
                                        onSetSize = { w, h ->
                                            val next = setModularPanelSize(modularLayoutState, ModularPanelId.EDITOR, w, h)
                                            modularLayoutState = next
                                            modularLayoutStore.save(next)
                                        },
                                        onSwapOrder = swapSampleOrder,
                                        onMove2D = { dx, dy, thr -> moveSampleModule2D(ModularPanelId.EDITOR, dx, dy, thr) },
                                        onSetFreeOffset = { ox, oy ->
                                            val next = setModularPanelFreeOffset(modularLayoutState, ModularPanelId.EDITOR, ox, oy)
                                            modularLayoutState = next
                                            modularLayoutStore.save(next)
                                        },
                                        modifier = editorModifier
                                    ) { editorSlot() }
                                } else {
                                    MagneticEditableModule(
                                        panelId = ModularPanelId.EDITOR,
                                        spec = editorSpec,
                                        isEditMode = layoutEditMode,
                                        snapEnabled = modularLayoutState.snapEnabled,
                                        canSwapVertical = true,
                                        onSetSize = { w, h ->
                                            val next = setModularPanelSize(modularLayoutState, ModularPanelId.EDITOR, w, h)
                                            modularLayoutState = next
                                            modularLayoutStore.save(next)
                                        },
                                        onSwapOrder = swapSampleOrder,
                                        onMove2D = { dx, dy, thr -> moveSampleModule2D(ModularPanelId.EDITOR, dx, dy, thr) },
                                        onSetFreeOffset = { ox, oy ->
                                            val next = setModularPanelFreeOffset(modularLayoutState, ModularPanelId.EDITOR, ox, oy)
                                            modularLayoutState = next
                                            modularLayoutStore.save(next)
                                        },
                                        modifier = editorModifier
                                    ) { editorSlot() }
                                    MagneticEditableModule(
                                        panelId = ModularPanelId.PADS,
                                        spec = padsSpec,
                                        isEditMode = layoutEditMode,
                                        snapEnabled = modularLayoutState.snapEnabled,
                                        canSwapVertical = true,
                                        onSetSize = { w, h ->
                                            val next = setModularPanelSize(modularLayoutState, ModularPanelId.PADS, w, h)
                                            modularLayoutState = next
                                            modularLayoutStore.save(next)
                                        },
                                        onSwapOrder = swapSampleOrder,
                                        onMove2D = { dx, dy, thr -> moveSampleModule2D(ModularPanelId.PADS, dx, dy, thr) },
                                        onSetFreeOffset = { ox, oy ->
                                            val next = setModularPanelFreeOffset(modularLayoutState, ModularPanelId.PADS, ox, oy)
                                            modularLayoutState = next
                                            modularLayoutStore.save(next)
                                        },
                                        modifier = padsModifier
                                    ) { Column(modifier = Modifier.fillMaxSize()) { gridSlot() } }
                                }
                            }
                        }
                        1 -> {
                            // SEQUENCE: Koala Transport + "Casinha" Pattern Blocks + PlayStation Bank + 4x4 Pad Grid
                            val loadedCountsPerBank = IntArray(4) { b ->
                                (b * 16 until (b + 1) * 16).count { pads[it]?.isLoaded == true }
                            }
                            val activeSlot = patternBank.getOrElse(activePatternIndex) { PatternSlotConfig(activePatternIndex) }
                            val seqSpec = modularLayoutState.specFor(ModularPanelId.SEQ_GRID)
                            val seqPadsSpec = modularLayoutState.specFor(ModularPanelId.PADS)
                            val seqModuleModifier = if (layoutEditMode) {
                                Modifier
                                    .fillMaxWidth(seqSpec.widthScale.coerceIn(0.55f, 1.0f))
                                    .align(Alignment.CenterHorizontally)
                                    .weight(seqSpec.heightWeight.coerceIn(0.50f, 1.80f) * 0.48f)
                            } else {
                                Modifier.fillMaxWidth()
                            }
                            val seqPadsModifier = Modifier
                                .fillMaxWidth(seqPadsSpec.widthScale.coerceIn(0.55f, 1.0f))
                                .align(Alignment.CenterHorizontally)
                                .weight(if (layoutEditMode) seqPadsSpec.heightWeight.coerceIn(0.50f, 1.80f) * 0.52f else 1f)
                            val seqContent: @Composable () -> Unit = {
                                SequencerView(
                                    patternBank = patternBank,
                                    activePatternIndex = activePatternIndex,
                                    bpm = projectBpm,
                                    isPlaying = seqIsPlaying,
                                    isRecording = seqIsRecording,
                                    metronomeEnabled = seqMetronome,
                                    playheadStepFloat = { seqPlayheadFloat },
                                    canUndo = seqUndoStack.isNotEmpty(),
                                    isCompactHeight = isCompactHeight,
                                    onSelectPattern = { slotIdx -> selectPatternSlot(slotIdx) },
                                    onUpdatePatternSlot = { idx, slot, pushUndo -> commitPatternSlot(idx, slot, pushUndo) },
                                    onOpenPianoRoll = { showPianoRoll = true },
                                    onUndo = { undoSequenceEdit() },
                                    onClearActivePattern = {
                                        commitPatternSlot(
                                            activePatternIndex,
                                            activeSlot.copy(notes = emptyList()),
                                            true
                                        )
                                    },
                                    onChangeLength = { newLen ->
                                        commitPatternSlot(
                                            activePatternIndex,
                                            activeSlot.copy(
                                                lengthSteps = newLen,
                                                notes = activeSlot.notes.filter { it.tick < newLen * 2 }
                                            ),
                                            true
                                        )
                                    },
                                    onTogglePlay = {
                                        val next = !seqIsPlaying
                                        if (next) {
                                            NativeEngine.setTimelineSongMode(false)
                                            playbackSongMode = false
                                        }
                                        NativeEngine.setPlaying(next)
                                        seqIsPlaying = next
                                    },
                                    onToggleRecord = { handleToggleLiveRecord() },
                                    onToggleMetronome = {
                                        val next = !seqMetronome
                                        NativeEngine.setMetronome(next)
                                        seqMetronome = next
                                    },
                                    onBpmChanged = { newBpm ->
                                        projectBpm = newBpm
                                        triggerAutoSave()
                                    },
                                    isMasterRecording = isMasterRecording,
                                    masterRecorderConfig = masterRecorderConfig,
                                    masterExportFormat = masterExportFormat,
                                    onUpdateMasterRecorderConfig = { masterRecorderConfig = it },
                                    onSelectMasterExportFormat = { masterExportFormat = it },
                                    onStartMasterRec = handleStartMasterRec,
                                    onStopMasterRecAndExport = handleStopMasterRecAndExport,
                                    onRenderPattern = renderPatternAction,
                                    onRequestConsolidateToPad = { slotIdx ->
                                        patternConsolidatePrompt = PatternConsolidatePrompt(slotIdx, selectedPadIndex)
                                    },
                                    isPatternDragActive = draggingPatternIndex != null,
                                    draggingPatternIndex = draggingPatternIndex,
                                    highlightedPatternIndex = dragHighlightedPatternIndex,
                                    onPatternSlotBoundsChanged = { idx, rect -> patternSlotBounds[idx] = rect },
                                    onPatternDragStart = handlePatternDragStart,
                                    onPatternDragMove = handlePatternDragMove,
                                    onPatternDragEnd = handlePatternDragEnd,
                                    patternAutoClips = timelineAutomationClips,
                                    playheadBeat = { if (playbackSongMode) timelinePlayheadBeat else (seqPlayheadFloat * 0.25f) },
                                    patternInputMode = patternInputMode,
                                    onSetPatternInputMode = { patternInputMode = it },
                                    onUpdateAutoClip = { updated ->
                                        val nextClips = timelineAutomationClips.map { if (it.clipId == updated.clipId) updated else it }
                                        timelineAutomationClips = nextClips
                                        TimelineArrangementSync.syncToNative(patternBank, timelinePatternClips, timelineLanes, timelineTracks, nextClips)
                                        triggerAutoSave()
                                    },
                                    onDeleteAutoClip = { clipId ->
                                        val nextClips = timelineAutomationClips.filterNot { it.clipId == clipId }
                                        timelineAutomationClips = nextClips
                                        TimelineArrangementSync.syncToNative(patternBank, timelinePatternClips, timelineLanes, timelineTracks, nextClips)
                                        triggerAutoSave()
                                    },
                                    isEditMode = layoutEditMode,
                                    blockOrder = modularLayoutState.sequencerBlockOrder,
                                    onReorderBlock = { srcBlock, targetPos ->
                                        val next = reorderSequencerBlock(modularLayoutState, srcBlock, targetPos)
                                        modularLayoutState = next
                                        modularLayoutStore.save(next)
                                    },
                                    modifier = if (layoutEditMode) Modifier.verticalScroll(rememberScrollState()) else Modifier
                                )
                            }
                            if (layoutEditMode) {
                                MagneticEditableModule(
                                    panelId = ModularPanelId.SEQ_GRID,
                                    spec = seqSpec,
                                    isEditMode = true,
                                    snapEnabled = modularLayoutState.snapEnabled,
                                    canSwapVertical = false,
                                    onSetSize = { w, h ->
                                        val next = setModularPanelSize(modularLayoutState, ModularPanelId.SEQ_GRID, w, h)
                                        modularLayoutState = next
                                        modularLayoutStore.save(next)
                                    },
                                    onSwapOrder = {},
                                    onSetFreeOffset = { ox, oy ->
                                        val next = setModularPanelFreeOffset(modularLayoutState, ModularPanelId.SEQ_GRID, ox, oy)
                                        modularLayoutState = next
                                        modularLayoutStore.save(next)
                                    },
                                    modifier = seqModuleModifier
                                ) { seqContent() }
                            } else {
                                seqContent()
                            }

                            MagneticEditableModule(
                                panelId = ModularPanelId.PADS,
                                spec = seqPadsSpec,
                                isEditMode = layoutEditMode,
                                snapEnabled = modularLayoutState.snapEnabled,
                                canSwapVertical = false,
                                onSetSize = { w, h ->
                                    val next = setModularPanelSize(modularLayoutState, ModularPanelId.PADS, w, h)
                                    modularLayoutState = next
                                    modularLayoutStore.save(next)
                                },
                                onSwapOrder = {},
                                onSetFreeOffset = { ox, oy ->
                                    val next = setModularPanelFreeOffset(modularLayoutState, ModularPanelId.PADS, ox, oy)
                                    modularLayoutState = next
                                    modularLayoutStore.save(next)
                                },
                                modifier = seqPadsModifier
                            ) {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    PlayStationBankBar(
                                        activeBank = activePadBank,
                                        loadedCounts = loadedCountsPerBank,
                                        highlightedBank = dragHighlightedBank,
                                        onBankBoundsChanged = { b, rect -> bankTabBounds[b] = rect },
                                        onSelectBank = { b ->
                                            activePadBank = b
                                            if (selectedPadIndex / 16 != b) {
                                                selectedPadIndex = b * 16
                                            }
                                        }
                                    )

                                    BoxWithConstraints(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val gridSize = minOf(maxWidth, maxHeight)
                                        PadGrid4x4(
                                            modifier = Modifier.size(gridSize),
                                            pads = pads,
                                            bankOffset = activePadBank * 16,
                                            selectedPadIndex = selectedPadIndex,
                                            isEnabled = !isProjectLoading,
                                            bankBounds = bankTabBounds,
                                            onBankHoverChanged = { dragHighlightedBank = it },
                                            onSelectBank = { b ->
                                                activePadBank = b
                                                if (selectedPadIndex / 16 != b) {
                                                    selectedPadIndex = b * 16
                                                }
                                            },
                                            onSelectPad = { index ->
                                                selectedPadIndex = index
                                            },
                                            onEmptyPadTap = { index ->
                                                selectedPadIndex = index
                                                targetPadForImport = index
                                                returnToSampleAfterBrowserLoad = true
                                                activeBottomTab = 4
                                            },
                                            onLongPress = { index ->
                                                selectedPadIndex = index
                                                showPadActionBar = true
                                            },
                                            onPadDragDrop = handlePadDragDrop,
                                            isCopyMode = effectiveCopyMode,
                                            isDeleteMode = deletePadMode,
                                            deleteSelectedPads = deleteSelectedPads,
                                            onToggleDeletePad = handleToggleDeletePad,
                                            onCopyPadDragDrop = handleCopyPadDragDrop,
                                            onPadGearTap = handlePadGearTap,
                                            onPadPianoTap = handlePadPianoTap,
                                            onUpdatePadMidiConfig = handleUpdatePadMidiConfig,
                                            externalHighlightedPad = dragHighlightedPadIndex,
                                            isPatternDragActive = draggingPatternIndex != null,
                                            onPadBoundsChanged = { idx, rect -> padCellBounds[idx] = rect },
                                            isEditMode = layoutEditMode,
                                            padSlotOrder = modularLayoutState.padSlotOrder,
                                            padSizes = modularLayoutState.padSizes,
                                            onPadEditReorder = { srcPad, dstSlot ->
                                                val next = reorderPadMagneticSlot(modularLayoutState, activePadBank * 16, srcPad, dstSlot)
                                                modularLayoutState = next
                                                modularLayoutStore.save(next)
                                            },
                                            onPadEditResize = { pIdx, newScale ->
                                                val next = resizePadInLayout(modularLayoutState, pIdx, newScale)
                                                modularLayoutState = next
                                                modularLayoutStore.save(next)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        2 -> {
                            val mixSpec = modularLayoutState.specFor(ModularPanelId.MIX_STRIPS)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                MagneticEditableModule(
                                    panelId = ModularPanelId.MIX_STRIPS,
                                    spec = mixSpec,
                                    isEditMode = layoutEditMode,
                                    snapEnabled = modularLayoutState.snapEnabled,
                                    canSwapVertical = false,
                                    onSetSize = { w, h ->
                                        val next = setModularPanelSize(modularLayoutState, ModularPanelId.MIX_STRIPS, w, h)
                                        modularLayoutState = next
                                        modularLayoutStore.save(next)
                                    },
                                    onSwapOrder = {},
                                    onSetFreeOffset = { ox, oy ->
                                        val next = setModularPanelFreeOffset(modularLayoutState, ModularPanelId.MIX_STRIPS, ox, oy)
                                        modularLayoutState = next
                                        modularLayoutStore.save(next)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth(mixSpec.widthScale.coerceIn(0.55f, 1.0f))
                                        .fillMaxHeight(if (layoutEditMode) mixSpec.heightWeight.coerceIn(0.50f, 1.0f) else 1f)
                                ) {
                                    MixerView(
                                channels = mixerChannels,
                                pads = pads,
                                isEngineRunning = isEngineRunning,
                                cpuLoad = cpuLoad,
                                masterVolume = masterVolume,
                                masterMuted = masterMuted,
                                onMasterVolumeDrag = { vol ->
                                    if (!masterMuted) NativeEngine.setMasterGain(vol)
                                },
                                onMasterVolumeCommit = { vol ->
                                    masterVolume = vol
                                    if (!masterMuted) NativeEngine.setMasterGain(vol)
                                    triggerAutoSave()
                                },
                                onToggleMasterMute = {
                                    val nextMute = !masterMuted
                                    masterMuted = nextMute
                                    NativeEngine.setMasterGain(if (nextMute) 0f else masterVolume)
                                },
                                onUpdateChannel = { chIdx, transform ->
                                    mixerChannels = mixerChannels.map { ch ->
                                        if (ch.channelIndex == chIdx) transform(ch) else ch
                                    }
                                    triggerAutoSave()
                                },
                                onAssignPadToChannel = { padIdx, chIdx ->
                                    NativeEngine.setPadMixerChannel(padIdx, chIdx)
                                    val old = pads[padIdx] ?: PadUiModel(padIdx)
                                    pads[padIdx] = old.copy(mixerChannel = chIdx)
                                    triggerAutoSave()
                                },
                                modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                        3 -> {
                            val tlSpec = modularLayoutState.specFor(ModularPanelId.TL_LANES)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                MagneticEditableModule(
                                    panelId = ModularPanelId.TL_LANES,
                                    spec = tlSpec,
                                    isEditMode = layoutEditMode,
                                    snapEnabled = modularLayoutState.snapEnabled,
                                    canSwapVertical = false,
                                    onSetSize = { w, h ->
                                        val next = setModularPanelSize(modularLayoutState, ModularPanelId.TL_LANES, w, h)
                                        modularLayoutState = next
                                        modularLayoutStore.save(next)
                                    },
                                    onSwapOrder = {},
                                    onSetFreeOffset = { ox, oy ->
                                        val next = setModularPanelFreeOffset(modularLayoutState, ModularPanelId.TL_LANES, ox, oy)
                                        modularLayoutState = next
                                        modularLayoutStore.save(next)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth(tlSpec.widthScale.coerceIn(0.55f, 1.0f))
                                        .fillMaxHeight(if (layoutEditMode) tlSpec.heightWeight.coerceIn(0.50f, 1.0f) else 1f)
                                ) {
                                    TimelineView(
                                tracks = timelineTracks,
                                lanes = timelineLanes,
                                patternClips = timelinePatternClips,
                                automationClips = timelineAutomationClips,
                                patternBank = patternBank,
                                activePatternIndex = activePatternIndex,
                                projectBpm = projectBpm,
                                isPlaying = seqIsPlaying,
                                playheadBeat = { timelinePlayheadBeat },
                                loopEnabled = timelineLoopEnabled,
                                onTogglePlay = {
                                    val next = !seqIsPlaying
                                    NativeEngine.setTimelineSongMode(true)
                                    NativeEngine.setPlaying(next)
                                    seqIsPlaying = next
                                },
                                onStopAll = handlePanicStopAll,
                                onToggleLoop = {
                                    val next = !timelineLoopEnabled
                                    timelineLoopEnabled = next
                                    val endAudio = timelineTracks.filter { it.isLoaded }.maxOfOrNull { it.startBeat + effectiveAudioClipBeats(it, projectBpm) } ?: 0f
                                    val endPat = timelinePatternClips.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f
                                    val endAuto = timelineAutomationClips.filter { it.patternIndex == null }.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f
                                    val endLoop = max(4f, ceil(max(max(endAudio, endPat), endAuto) / 4f) * 4f)
                                    NativeEngine.setTimelineLoop(next, endLoop)
                                },
                                onRequestAddAudio = {
                                    pendingTimelineInsert = null
                                    returnToSampleAfterBrowserLoad = false
                                    activeBottomTab = 4
                                },
                                onRequestAddAudioAt = { startBeat, laneIdx ->
                                    pendingTimelineInsert = startBeat to laneIdx
                                    returnToSampleAfterBrowserLoad = false
                                    activeBottomTab = 4
                                },
                                onUpdateTrack = { updated ->
                                    timelineTracks = timelineTracks.map {
                                        if (it.trackIndex == updated.trackIndex) updated else it
                                    }
                                    triggerAutoSave()
                                },
                                onRemoveTrack = { trackIdx ->
                                    NativeEngine.clearTimelineClip(trackIdx)
                                    timelineTracks = timelineTracks.filterNot { it.trackIndex == trackIdx }
                                    triggerAutoSave()
                                },
                                onSliceAudioTrack = handleSliceAudioTrack,
                                onCloneAudioTrack = handleCloneAudioTrack,
                                onMakeAudioTrackUnique = handleMakeUniqueAudioTrack,
                                onUpdateLane = { updatedLane ->
                                    timelineLanes = timelineLanes.map {
                                        if (it.laneIndex == updatedLane.laneIndex) updatedLane else it
                                    }
                                    triggerAutoSave()
                                },
                                onAddPatternClip = { newClip ->
                                    timelinePatternClips = timelinePatternClips + newClip
                                    triggerAutoSave()
                                },
                                onUpdatePatternClip = { updatedClip ->
                                    timelinePatternClips = timelinePatternClips.map {
                                        if (it.clipId == updatedClip.clipId) updatedClip else it
                                    }
                                    triggerAutoSave()
                                },
                                onRemovePatternClip = { clipId ->
                                    timelinePatternClips = timelinePatternClips.filterNot { it.clipId == clipId }
                                    triggerAutoSave()
                                },
                                onMakePatternClipUnique = handleMakePatternClipUnique,
                                onConsolidatePatternClip = { clip ->
                                    renderPatternAction(clip.patternIndex, ConsolidationMode.WITH_FX, RenderDestination.Pad(selectedPadIndex))
                                },
                                onSlicePatternClip = handleSlicePatternClip,
                                onAddAutomationClip = { autoClip ->
                                    val nextClips = timelineAutomationClips + autoClip
                                    timelineAutomationClips = nextClips
                                    val lanesSnap = timelineLanes
                                    coroutineScope.launch(AppDispatchers.EngineSync) {
                                        TimelineArrangementSync.syncAutomationToNative(nextClips, lanesSnap)
                                    }
                                    triggerAutoSave()
                                },
                                onUpdateAutomationClip = { updatedAuto ->
                                    val nextClips = timelineAutomationClips.map {
                                        if (it.clipId == updatedAuto.clipId) updatedAuto else it
                                    }
                                    timelineAutomationClips = nextClips
                                    val lanesSnap = timelineLanes
                                    coroutineScope.launch(AppDispatchers.EngineSync) {
                                        TimelineArrangementSync.syncAutomationToNative(nextClips, lanesSnap)
                                    }
                                    triggerAutoSave()
                                },
                                onRemoveAutomationClip = { clipId ->
                                    val nextClips = timelineAutomationClips.filterNot { it.clipId == clipId }
                                    timelineAutomationClips = nextClips
                                    val lanesSnap = timelineLanes
                                    coroutineScope.launch(AppDispatchers.EngineSync) {
                                        TimelineArrangementSync.syncAutomationToNative(nextClips, lanesSnap)
                                    }
                                    triggerAutoSave()
                                },
                                onSliceAutomationClip = handleSliceAutomationClip,
                                onEditPatternInSequencer = { patIdx ->
                                    selectPatternSlot(patIdx)
                                    activeBottomTab = 1
                                },
                                onOpenPatternPianoRoll = { patIdx ->
                                    selectPatternSlot(patIdx)
                                    showPianoRoll = true
                                },
                                onOpenRenderDialog = { showRenderDialog = true },
                                requestedSelectedAutoClipId = pendingSelectedAutoClipId,
                                onConsumeRequestedAutoClipId = { pendingSelectedAutoClipId = null },
                                isRecording = seqIsRecording || isMasterRecording,
                                liveRecStartBeat = liveRecStartBeat,
                                liveRecordedNotes = liveRecordedNotes,
                                liveRecordedAutomations = liveRecordedAutomations,
                                modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                        4 -> {
                            val brSpec = modularLayoutState.specFor(ModularPanelId.BR_LIST)
                            val currentRoot = browserRoots.firstOrNull { it.id == selectedRootId } ?: browserRoots.firstOrNull()
                            val breadcrumb = buildString {
                                append(currentRoot?.label ?: "Kits")
                                browserLocalStack.forEach { append(" / ${it.name}") }
                                browserSafDocStack.forEach { append(" / ${it.second}") }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                MagneticEditableModule(
                                    panelId = ModularPanelId.BR_LIST,
                                    spec = brSpec,
                                    isEditMode = layoutEditMode,
                                    snapEnabled = modularLayoutState.snapEnabled,
                                    canSwapVertical = false,
                                    onSetSize = { w, h ->
                                        val next = setModularPanelSize(modularLayoutState, ModularPanelId.BR_LIST, w, h)
                                        modularLayoutState = next
                                        modularLayoutStore.save(next)
                                    },
                                    onSwapOrder = {},
                                    onSetFreeOffset = { ox, oy ->
                                        val next = setModularPanelFreeOffset(modularLayoutState, ModularPanelId.BR_LIST, ox, oy)
                                        modularLayoutState = next
                                        modularLayoutStore.save(next)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth(brSpec.widthScale.coerceIn(0.55f, 1.0f))
                                        .fillMaxHeight(if (layoutEditMode) brSpec.heightWeight.coerceIn(0.50f, 1.0f) else 1f)
                                ) {
                                    MediaBrowserView(
                                roots = browserRoots,
                                selectedRootId = selectedRootId,
                                breadcrumbLabel = breadcrumb,
                                canNavigateUp = browserLocalStack.isNotEmpty() || browserSafDocStack.isNotEmpty(),
                                entries = browserEntries,
                                isLoading = isBrowserLoading,
                                activePreviewName = activePreviewName,
                                isPreviewPlaying = isPreviewPlaying,
                                previewLoop = previewLoop,
                                autoPreviewOnTap = autoPreviewOnTap,
                                previewProgressNorm = previewProgressNorm,
                                selectedPadNumber = selectedPadIndex + 1,
                                activeFilter = browserFilter,
                                onFilterChange = { nextFilter ->
                                    browserFilter = nextFilter
                                    MediaFolderStore.saveLastBrowserState(
                                        context,
                                        selectedRootId,
                                        nextFilter.name,
                                        browserLocalStack.map { it.absolutePath },
                                        browserSafDocStack
                                    )
                                },
                                onSelectRoot = { r ->
                                    selectedRootId = r.id
                                    browserLocalStack = emptyList()
                                    browserSafDocStack = emptyList()
                                    if (r.treeUriString != null) {
                                        MediaFolderStore.touchUserFolderRoot(context, r.id)
                                        browserRoots = MediaFolderStore.loadAllRoots(context)
                                    }
                                    MediaFolderStore.saveLastBrowserState(context, r.id, browserFilter.name, emptyList(), emptyList())
                                },
                                onRemoveRoot = { r ->
                                    MediaFolderStore.removeUserFolderRoot(context, r.id)
                                    browserRoots = MediaFolderStore.loadAllRoots(context)
                                    if (selectedRootId == r.id) {
                                        val nextId = MediaFolderStore.resolveInitialRootId(context, browserRoots)
                                        selectedRootId = nextId
                                        browserLocalStack = emptyList()
                                        browserSafDocStack = emptyList()
                                    }
                                },
                                onAddFolderClick = { folderPickerLauncher.launch(null) },
                                onRefreshClick = { coroutineScope.launch { refreshCurrentBrowserFolder() } },
                                onNavigateUp = {
                                    val nextLocal = if (browserLocalStack.isNotEmpty()) browserLocalStack.dropLast(1) else browserLocalStack
                                    val nextSaf = if (browserLocalStack.isEmpty() && browserSafDocStack.isNotEmpty()) browserSafDocStack.dropLast(1) else browserSafDocStack
                                    browserLocalStack = nextLocal
                                    browserSafDocStack = nextSaf
                                    MediaFolderStore.saveLastBrowserState(context, selectedRootId, browserFilter.name, nextLocal.map { it.absolutePath }, nextSaf)
                                },
                                onOpenFolder = { entry ->
                                    if (entry.localFile != null && entry.localFile.isDirectory) {
                                        val nextLocal = browserLocalStack + entry.localFile
                                        browserLocalStack = nextLocal
                                        MediaFolderStore.saveLastBrowserState(context, selectedRootId, browserFilter.name, nextLocal.map { it.absolutePath }, browserSafDocStack)
                                    } else if (entry.documentId != null) {
                                        val nextSaf = browserSafDocStack + (entry.documentId to entry.name)
                                        browserSafDocStack = nextSaf
                                        MediaFolderStore.saveLastBrowserState(context, selectedRootId, browserFilter.name, browserLocalStack.map { it.absolutePath }, nextSaf)
                                    }
                                },
                                onPreviewToggle = handleBrowserPreviewToggle,
                                onSeekPreview = { norm ->
                                    previewProgressNorm = norm
                                    NativeEngine.seekPreview(norm)
                                },
                                onTogglePreviewLoop = { loop ->
                                    previewLoop = loop
                                    NativeEngine.setPreviewLoop(loop)
                                },
                                onToggleAutoPreview = { autoPreviewOnTap = it },
                                onStopPreview = {
                                    NativeEngine.stopPreview()
                                    isPreviewPlaying = false
                                    previewProgressNorm = 0f
                                },
                                onLoadToPad = handleBrowserLoadToPad,
                                onLoadToTimeline = handleBrowserLoadToTimeline,
                                onImportMidi = handleBrowserImportMidi,
                                onImportKitZip = handleBrowserImportKitZip,
                                onLoadPatchJson = handleBrowserLoadPatchJson,
                                onStartAudioDrag = handleBrowserAudioDragStart,
                                onMoveAudioDrag = handleBrowserAudioDragMove,
                                onEndAudioDrag = handleBrowserAudioDragEnd,
                                onCancelAudioDrag = clearBrowserAudioDrag,
                                modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                        else -> {
                            StudioMixdownTab(
                                defaultTitle = "PadForge_Master",
                                activePatternIndex = activePatternIndex,
                                hasTimelineArrangement = timelineTracks.any { it.isLoaded } || timelinePatternClips.isNotEmpty() || timelineAutomationClips.isNotEmpty(),
                                isPreviewPlaying = isPreviewPlaying,
                                activePreviewName = activePreviewName,
                                onStopPreview = {
                                    NativeEngine.stopPreview()
                                    isPreviewPlaying = false
                                },
                                onPlayRenderedPreview = { file ->
                                    coroutineScope.launch {
                                        val targetRate = if (sampleRate > 0) sampleRate else 48000
                                        AudioDecoder.decodeAudioFile(file, targetRate).onSuccess { dec ->
                                            activePreviewName = file.name
                                            previewProgressNorm = 0f
                                            NativeEngine.loadAndPlayPreview(dec.directBuffer, dec.frames, dec.sampleRate, false)
                                            isPreviewPlaying = true
                                        }
                                    }
                                },
                                onSaveToDeviceSaf = { file, fileName, _ ->
                                    pendingExportFile = file
                                    safRenderCopyLauncher.launch(fileName)
                                },
                                audioRouteLabel = "${audioRouteInfo.routeType.shortLabel} (${audioRouteInfo.deviceName})",
                                sampleRateHz = sampleRate,
                                bufferSizeFrames = bufferSize,
                                latencyMillis = latencyMs,
                                xRunCount = xrunCount,
                                cpuLoad = cpuLoad,
                                liveOversampling = liveOversampling,
                                fixedVelocity = globalVelocity,
                                onApplyAudioConfig = applyAudioHardwareConfig,
                                onSetLiveOversampling = { factor ->
                                    liveOversampling = factor.coerceIn(1, 2)
                                    NativeEngine.setLiveOversampling(liveOversampling)
                                },
                                onChangeFixedVelocity = { vel ->
                                    globalVelocity = vel
                                    NativeEngine.setFixedVelocity(vel)
                                },
                                currentTheme = themeStyle,
                                currentWp8Accent = wp8Accent,
                                liveTilesEnabled = liveTilesEnabled,
                                isLayoutEditMode = layoutEditMode,
                                isEditorOnTopPortrait = !layoutPadsOnTop,
                                onSelectTheme = { style ->
                                    themeStyle = style
                                    themeStore.saveThemeStyle(style)
                                },
                                onSelectWp8Accent = { accent ->
                                    wp8Accent = accent
                                    themeStore.saveWp8Accent(accent)
                                },
                                onToggleLiveTiles = { enabled ->
                                    liveTilesEnabled = enabled
                                    themeStore.saveLiveTilesEnabled(enabled)
                                },
                                onToggleLayoutEditMode = { enabled -> layoutEditMode = enabled },
                                onSwapSamplePortraitOrder = {
                                    val next = !layoutPadsOnTop
                                    layoutPadsOnTop = next
                                    layoutPrefs.edit().putBoolean("pads_on_top", next).apply()
                                },
                                onResetLayoutDefaults = {
                                    layoutEditMode = false
                                    layoutPadsOnTop = false
                                    layoutPrefs.edit().putBoolean("pads_on_top", false).apply()
                                },
                                bgImagePath = bgImagePath,
                                bgScaleMode = bgScaleMode,
                                bgDimAlpha = bgDimAlpha,
                                onPickWallpaper = { wallpaperPickerLauncher.launch(arrayOf("image/*", "image/gif")) },
                                onSelectBgScaleMode = { mode ->
                                    bgScaleMode = mode
                                    themeStore.saveBgScaleMode(mode)
                                },
                                onChangeBgDimAlpha = { alpha ->
                                    bgDimAlpha = alpha
                                    themeStore.saveBgDimAlpha(alpha)
                                },
                                onClearWallpaper = {
                                    bgImagePath = null
                                    themeStore.saveBgImagePath(null)
                                    WallpaperStorage.clearFiles(context)
                                },
                                activeProjectId = activeProjectId,
                                projectRefreshKey = projectRefreshKey,
                                onSaveNamedProject = handleSaveNamedProject,
                                onLoadNamedProject = handleLoadNamedProject,
                                onDeleteNamedProject = handleDeleteNamedProject,
                                selectedPadLabel = padSymbolLabel(selectedPadIndex),
                                onConsolidatePatternToPad = { slotIdx, mode ->
                                    renderPatternAction(slotIdx, mode, RenderDestination.Pad(selectedPadIndex))
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }

                    if (!modularLayoutState.topBarFloating && modularLayoutState.topBarOnBottom) {
                        renderPortraitTopBar()
                    }

                    // Inspector Drawer if explicitly opened
                    inspectorPad?.let { padIdx ->
                        val pad = pads[padIdx] ?: PadUiModel(padIdx)
                        PadParamInspector(
                            pad = pad,
                            onClose = { inspectorPad = null },
                            onOpenWaveEdit = {
                                waveEditorPad = padIdx
                                inspectorPad = null
                            },
                            onModeChange = { mode ->
                                pads[padIdx] = (pads[padIdx] ?: pad).copy(mode = mode)
                                NativeEngine.setPadMode(padIdx, mode)
                                triggerAutoSave()
                            },
                            onPitchPreview = { pitch ->
                                NativeEngine.setPadPitch(padIdx, pitch)
                            },
                            onPitchCommit = { pitch ->
                                pads[padIdx] = (pads[padIdx] ?: pad).copy(pitchSemitones = pitch)
                                NativeEngine.setPadPitch(padIdx, pitch)
                                triggerAutoSave()
                            },
                            onAttackPreview = { att ->
                                NativeEngine.setPadAttack(padIdx, att)
                            },
                            onAttackCommit = { att ->
                                pads[padIdx] = (pads[padIdx] ?: pad).copy(attackMs = att)
                                NativeEngine.setPadAttack(padIdx, att)
                                triggerAutoSave()
                            },
                            onReleasePreview = { rel ->
                                NativeEngine.setPadRelease(padIdx, rel)
                            },
                            onReleaseCommit = { rel ->
                                pads[padIdx] = (pads[padIdx] ?: pad).copy(releaseMs = rel)
                                NativeEngine.setPadRelease(padIdx, rel)
                                triggerAutoSave()
                            },
                            onChokeChange = { choke ->
                                pads[padIdx] = (pads[padIdx] ?: pad).copy(chokeGroup = choke)
                                NativeEngine.setPadChoke(padIdx, choke)
                                triggerAutoSave()
                            }
                        )
                    }
                }
            } else {
                // LANDSCAPE LAYOUT
                if (activeBottomTab in 2..5) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val renderLandscapeTopRow: @Composable () -> Unit = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!modularLayoutState.topBarFloating) {
                                TopBar(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    isEngineRunning = isEngineRunning,
                                    isProjectPlaying = seqIsPlaying,
                                    isRecording = seqIsRecording,
                                    isMasterRecording = isMasterRecording,
                                    metronomeEnabled = seqMetronome,
                                    playbackSongMode = playbackSongMode,
                                    showTopTransportPopup = showTopTransportPopup,
                                    showMrecConfigPopup = showMrecConfigPopup,
                                    masterRecorderConfig = masterRecorderConfig,
                                    masterExportFormat = masterExportFormat,
                                    bpm = projectBpm,
                                    onSetBpm = { next ->
                                        val clamped = next.coerceIn(40f, 240f)
                                        projectBpm = clamped
                                        NativeEngine.setBpm(clamped)
                                    },
                                    onAdjustBpm = { delta ->
                                        val next = (projectBpm + delta).coerceIn(40f, 240f)
                                        projectBpm = next
                                        NativeEngine.setBpm(next)
                                    },
                                    onToggleMetronome = {
                                        val next = !seqMetronome
                                        NativeEngine.setMetronome(next)
                                        seqMetronome = next
                                    },
                                    onTogglePlayMode = {
                                        playbackSongMode = !playbackSongMode
                                    },
                                    onShowTopTransportPopup = { showTopTransportPopup = it },
                                    onShowMrecConfigPopup = { showMrecConfigPopup = it },
                                    onUpdateMasterRecorderConfig = { masterRecorderConfig = it },
                                    onSelectMasterExportFormat = { masterExportFormat = it },
                                    onStartMasterRecWithConfig = { cfg, fmt ->
                                        masterRecorderConfig = cfg
                                        masterExportFormat = fmt
                                        showMrecConfigPopup = false
                                        handleStartMasterRec(cfg)
                                    },
                                    onToggleMasterRec = {
                                        if (isMasterRecording) {
                                            handleStopMasterRecAndExport(masterExportFormat)
                                        } else {
                                            handleStartMasterRec(masterRecorderConfig)
                                        }
                                    },
                                    activeVoices = activeVoiceCount,
                                    latencyMs = latencyMs,
                                    xrunCount = xrunCount,
                                    peakLevel = { peakLevel },
                                    routeInfo = audioRouteInfo,
                                    layoutEditMode = layoutEditMode,
                                    topBarOrder = modularLayoutState.topBarOrder,
                                    topBarOnBottom = modularLayoutState.topBarOnBottom,
                                    onReorderTopBarItem = { itemId, targetVisualIdx ->
                                        val next = reorderTopBarItem(modularLayoutState, itemId, targetVisualIdx)
                                        modularLayoutState = next
                                        modularLayoutStore.save(next)
                                    },
                                    onSetTopBarOnBottom = { onBottom ->
                                        val next = setTopBarOnBottom(modularLayoutState, onBottom)
                                        modularLayoutState = next
                                        modularLayoutStore.save(next)
                                    },
                                    onResetTopBar = resetTopBarAction,
                                    onDetachToFloating = detachTopBarToFloating,
                                    onDockDragPreview = { active, dyPx ->
                                        topBarDockDragActive = active
                                        topBarDockDragDyPx = dyPx
                                    },
                                    onToggleLayoutEditMode = { layoutEditMode = !layoutEditMode },
                                    onToggleProjectPlay = {
                                        val next = !seqIsPlaying
                                        NativeEngine.setTimelineSongMode(playbackSongMode)
                                        NativeEngine.setPlaying(next)
                                        seqIsPlaying = next
                                    },
                                    onPanicStop = handlePanicStopAll,
                                    onToggleRecord = { handleToggleLiveRecord() },
                                    onOpenSettings = { showSettingsDialog = true },
                                    onOpenRender = { showRenderDialog = true },
                                    canUndo = seqUndoStack.isNotEmpty(),
                                    canRedo = seqRedoStack.isNotEmpty(),
                                    onUndo = { undoSequenceEdit() },
                                    onRedo = { redoSequenceEdit() }
                                )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    KoalaModeTabBar(
                                        activeTab = activeBottomTab,
                                        tabOrder = modularLayoutState.tabOrder,
                                        isEditMode = layoutEditMode,
                                        highlightedTab = browserDragHoverTab ?: patternDragHoverTab,
                                        onTabBoundsChanged = { idx, rect -> tabBounds[idx] = rect },
                                        onReorderTab = { tabId, targetVisualIdx ->
                                            val next = reorderTabBar(modularLayoutState, tabId, targetVisualIdx)
                                            modularLayoutState = next
                                            modularLayoutStore.save(next)
                                        },
                                        onSelectTab = { activeBottomTab = it }
                                    )
                                }
                            }
                        }
                        if (!modularLayoutState.topBarOnBottom) {
                            renderLandscapeTopRow()
                        }
                        if (activeBottomTab == 2) {
                            MixerView(
                                channels = mixerChannels,
                                pads = pads,
                                isEngineRunning = isEngineRunning,
                                cpuLoad = cpuLoad,
                                masterVolume = masterVolume,
                                masterMuted = masterMuted,
                                onMasterVolumeDrag = { vol ->
                                    if (!masterMuted) NativeEngine.setMasterGain(vol)
                                },
                                onMasterVolumeCommit = { vol ->
                                    masterVolume = vol
                                    if (!masterMuted) NativeEngine.setMasterGain(vol)
                                    triggerAutoSave()
                                },
                                onToggleMasterMute = {
                                    val nextMute = !masterMuted
                                    masterMuted = nextMute
                                    NativeEngine.setMasterGain(if (nextMute) 0f else masterVolume)
                                },
                                onUpdateChannel = { chIdx, transform ->
                                    mixerChannels = mixerChannels.map { ch ->
                                        if (ch.channelIndex == chIdx) transform(ch) else ch
                                    }
                                    triggerAutoSave()
                                },
                                onAssignPadToChannel = { padIdx, chIdx ->
                                    NativeEngine.setPadMixerChannel(padIdx, chIdx)
                                    val old = pads[padIdx] ?: PadUiModel(padIdx)
                                    pads[padIdx] = old.copy(mixerChannel = chIdx)
                                    triggerAutoSave()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        } else if (activeBottomTab == 3) {
                            TimelineView(
                                tracks = timelineTracks,
                                lanes = timelineLanes,
                                patternClips = timelinePatternClips,
                                automationClips = timelineAutomationClips,
                                patternBank = patternBank,
                                activePatternIndex = activePatternIndex,
                                projectBpm = projectBpm,
                                isPlaying = seqIsPlaying,
                                playheadBeat = { timelinePlayheadBeat },
                                loopEnabled = timelineLoopEnabled,
                                onTogglePlay = {
                                    val next = !seqIsPlaying
                                    NativeEngine.setTimelineSongMode(true)
                                    NativeEngine.setPlaying(next)
                                    seqIsPlaying = next
                                },
                                onStopAll = handlePanicStopAll,
                                onToggleLoop = {
                                    val next = !timelineLoopEnabled
                                    timelineLoopEnabled = next
                                    val endAudio = timelineTracks.filter { it.isLoaded }.maxOfOrNull { it.startBeat + effectiveAudioClipBeats(it, projectBpm) } ?: 0f
                                    val endPat = timelinePatternClips.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f
                                    val endAuto = timelineAutomationClips.filter { it.patternIndex == null }.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f
                                    val endLoop = max(4f, ceil(max(max(endAudio, endPat), endAuto) / 4f) * 4f)
                                    NativeEngine.setTimelineLoop(next, endLoop)
                                },
                                onRequestAddAudio = {
                                    pendingTimelineInsert = null
                                    returnToSampleAfterBrowserLoad = false
                                    activeBottomTab = 4
                                },
                                onRequestAddAudioAt = { startBeat, laneIdx ->
                                    pendingTimelineInsert = startBeat to laneIdx
                                    returnToSampleAfterBrowserLoad = false
                                    activeBottomTab = 4
                                },
                                onUpdateTrack = { updated ->
                                    timelineTracks = timelineTracks.map {
                                        if (it.trackIndex == updated.trackIndex) updated else it
                                    }
                                    triggerAutoSave()
                                },
                                onRemoveTrack = { trackIdx ->
                                    NativeEngine.clearTimelineClip(trackIdx)
                                    timelineTracks = timelineTracks.filterNot { it.trackIndex == trackIdx }
                                    triggerAutoSave()
                                },
                                onSliceAudioTrack = handleSliceAudioTrack,
                                onCloneAudioTrack = handleCloneAudioTrack,
                                onMakeAudioTrackUnique = handleMakeUniqueAudioTrack,
                                onUpdateLane = { updatedLane ->
                                    timelineLanes = timelineLanes.map {
                                        if (it.laneIndex == updatedLane.laneIndex) updatedLane else it
                                    }
                                    triggerAutoSave()
                                },
                                onAddPatternClip = { newClip ->
                                    timelinePatternClips = timelinePatternClips + newClip
                                    triggerAutoSave()
                                },
                                onUpdatePatternClip = { updatedClip ->
                                    timelinePatternClips = timelinePatternClips.map {
                                        if (it.clipId == updatedClip.clipId) updatedClip else it
                                    }
                                    triggerAutoSave()
                                },
                                onRemovePatternClip = { clipId ->
                                    timelinePatternClips = timelinePatternClips.filterNot { it.clipId == clipId }
                                    triggerAutoSave()
                                },
                                onMakePatternClipUnique = handleMakePatternClipUnique,
                                onConsolidatePatternClip = { clip ->
                                    renderPatternAction(clip.patternIndex, ConsolidationMode.WITH_FX, RenderDestination.Pad(selectedPadIndex))
                                },
                                onSlicePatternClip = handleSlicePatternClip,
                                onAddAutomationClip = { autoClip ->
                                    val nextClips = timelineAutomationClips + autoClip
                                    timelineAutomationClips = nextClips
                                    val lanesSnap = timelineLanes
                                    coroutineScope.launch(AppDispatchers.EngineSync) {
                                        TimelineArrangementSync.syncAutomationToNative(nextClips, lanesSnap)
                                    }
                                    triggerAutoSave()
                                },
                                onUpdateAutomationClip = { updatedAuto ->
                                    val nextClips = timelineAutomationClips.map {
                                        if (it.clipId == updatedAuto.clipId) updatedAuto else it
                                    }
                                    timelineAutomationClips = nextClips
                                    val lanesSnap = timelineLanes
                                    coroutineScope.launch(AppDispatchers.EngineSync) {
                                        TimelineArrangementSync.syncAutomationToNative(nextClips, lanesSnap)
                                    }
                                    triggerAutoSave()
                                },
                                onRemoveAutomationClip = { clipId ->
                                    val nextClips = timelineAutomationClips.filterNot { it.clipId == clipId }
                                    timelineAutomationClips = nextClips
                                    val lanesSnap = timelineLanes
                                    coroutineScope.launch(AppDispatchers.EngineSync) {
                                        TimelineArrangementSync.syncAutomationToNative(nextClips, lanesSnap)
                                    }
                                    triggerAutoSave()
                                },
                                onSliceAutomationClip = handleSliceAutomationClip,
                                onEditPatternInSequencer = { patIdx ->
                                    selectPatternSlot(patIdx)
                                    activeBottomTab = 1
                                },
                                onOpenPatternPianoRoll = { patIdx ->
                                    selectPatternSlot(patIdx)
                                    showPianoRoll = true
                                },
                                onOpenRenderDialog = { showRenderDialog = true },
                                requestedSelectedAutoClipId = pendingSelectedAutoClipId,
                                onConsumeRequestedAutoClipId = { pendingSelectedAutoClipId = null },
                                isRecording = seqIsRecording || isMasterRecording,
                                liveRecStartBeat = liveRecStartBeat,
                                liveRecordedNotes = liveRecordedNotes,
                                liveRecordedAutomations = liveRecordedAutomations,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        } else if (activeBottomTab == 4) {
                            val currentRoot = browserRoots.firstOrNull { it.id == selectedRootId } ?: browserRoots.firstOrNull()
                            val breadcrumb = buildString {
                                append(currentRoot?.label ?: "Kits")
                                browserLocalStack.forEach { append(" / ${it.name}") }
                                browserSafDocStack.forEach { append(" / ${it.second}") }
                            }
                            MediaBrowserView(
                                roots = browserRoots,
                                selectedRootId = selectedRootId,
                                breadcrumbLabel = breadcrumb,
                                canNavigateUp = browserLocalStack.isNotEmpty() || browserSafDocStack.isNotEmpty(),
                                entries = browserEntries,
                                isLoading = isBrowserLoading,
                                activePreviewName = activePreviewName,
                                isPreviewPlaying = isPreviewPlaying,
                                previewLoop = previewLoop,
                                autoPreviewOnTap = autoPreviewOnTap,
                                previewProgressNorm = previewProgressNorm,
                                selectedPadNumber = selectedPadIndex + 1,
                                activeFilter = browserFilter,
                                onFilterChange = { nextFilter ->
                                    browserFilter = nextFilter
                                    MediaFolderStore.saveLastBrowserState(
                                        context,
                                        selectedRootId,
                                        nextFilter.name,
                                        browserLocalStack.map { it.absolutePath },
                                        browserSafDocStack
                                    )
                                },
                                onSelectRoot = { r ->
                                    selectedRootId = r.id
                                    browserLocalStack = emptyList()
                                    browserSafDocStack = emptyList()
                                    if (r.treeUriString != null) {
                                        MediaFolderStore.touchUserFolderRoot(context, r.id)
                                        browserRoots = MediaFolderStore.loadAllRoots(context)
                                    }
                                    MediaFolderStore.saveLastBrowserState(context, r.id, browserFilter.name, emptyList(), emptyList())
                                },
                                onRemoveRoot = { r ->
                                    MediaFolderStore.removeUserFolderRoot(context, r.id)
                                    browserRoots = MediaFolderStore.loadAllRoots(context)
                                    if (selectedRootId == r.id) {
                                        val nextId = MediaFolderStore.resolveInitialRootId(context, browserRoots)
                                        selectedRootId = nextId
                                        browserLocalStack = emptyList()
                                        browserSafDocStack = emptyList()
                                    }
                                },
                                onAddFolderClick = { folderPickerLauncher.launch(null) },
                                onRefreshClick = { coroutineScope.launch { refreshCurrentBrowserFolder() } },
                                onNavigateUp = {
                                    val nextLocal = if (browserLocalStack.isNotEmpty()) browserLocalStack.dropLast(1) else browserLocalStack
                                    val nextSaf = if (browserLocalStack.isEmpty() && browserSafDocStack.isNotEmpty()) browserSafDocStack.dropLast(1) else browserSafDocStack
                                    browserLocalStack = nextLocal
                                    browserSafDocStack = nextSaf
                                    MediaFolderStore.saveLastBrowserState(context, selectedRootId, browserFilter.name, nextLocal.map { it.absolutePath }, nextSaf)
                                },
                                onOpenFolder = { entry ->
                                    if (entry.localFile != null && entry.localFile.isDirectory) {
                                        val nextLocal = browserLocalStack + entry.localFile
                                        browserLocalStack = nextLocal
                                        MediaFolderStore.saveLastBrowserState(context, selectedRootId, browserFilter.name, nextLocal.map { it.absolutePath }, browserSafDocStack)
                                    } else if (entry.documentId != null) {
                                        val nextSaf = browserSafDocStack + (entry.documentId to entry.name)
                                        browserSafDocStack = nextSaf
                                        MediaFolderStore.saveLastBrowserState(context, selectedRootId, browserFilter.name, browserLocalStack.map { it.absolutePath }, nextSaf)
                                    }
                                },
                                onPreviewToggle = handleBrowserPreviewToggle,
                                onSeekPreview = { norm ->
                                    previewProgressNorm = norm
                                    NativeEngine.seekPreview(norm)
                                },
                                onTogglePreviewLoop = { loop ->
                                    previewLoop = loop
                                    NativeEngine.setPreviewLoop(loop)
                                },
                                onToggleAutoPreview = { autoPreviewOnTap = it },
                                onStopPreview = {
                                    NativeEngine.stopPreview()
                                    isPreviewPlaying = false
                                    previewProgressNorm = 0f
                                },
                                onLoadToPad = handleBrowserLoadToPad,
                                onLoadToTimeline = handleBrowserLoadToTimeline,
                                onImportMidi = handleBrowserImportMidi,
                                onImportKitZip = handleBrowserImportKitZip,
                                onLoadPatchJson = handleBrowserLoadPatchJson,
                                onStartAudioDrag = handleBrowserAudioDragStart,
                                onMoveAudioDrag = handleBrowserAudioDragMove,
                                onEndAudioDrag = handleBrowserAudioDragEnd,
                                onCancelAudioDrag = clearBrowserAudioDrag,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        } else {
                            StudioMixdownTab(
                                defaultTitle = "PadForge_Master",
                                activePatternIndex = activePatternIndex,
                                hasTimelineArrangement = timelineTracks.any { it.isLoaded } || timelinePatternClips.isNotEmpty() || timelineAutomationClips.isNotEmpty(),
                                isPreviewPlaying = isPreviewPlaying,
                                activePreviewName = activePreviewName,
                                onStopPreview = {
                                    NativeEngine.stopPreview()
                                    isPreviewPlaying = false
                                },
                                onPlayRenderedPreview = { file ->
                                    coroutineScope.launch {
                                        val targetRate = if (sampleRate > 0) sampleRate else 48000
                                        AudioDecoder.decodeAudioFile(file, targetRate).onSuccess { dec ->
                                            activePreviewName = file.name
                                            previewProgressNorm = 0f
                                            NativeEngine.loadAndPlayPreview(dec.directBuffer, dec.frames, dec.sampleRate, false)
                                            isPreviewPlaying = true
                                        }
                                    }
                                },
                                onSaveToDeviceSaf = { file, fileName, _ ->
                                    pendingExportFile = file
                                    safRenderCopyLauncher.launch(fileName)
                                },
                                audioRouteLabel = "${audioRouteInfo.routeType.shortLabel} (${audioRouteInfo.deviceName})",
                                sampleRateHz = sampleRate,
                                bufferSizeFrames = bufferSize,
                                latencyMillis = latencyMs,
                                xRunCount = xrunCount,
                                cpuLoad = cpuLoad,
                                liveOversampling = liveOversampling,
                                fixedVelocity = globalVelocity,
                                onApplyAudioConfig = applyAudioHardwareConfig,
                                onSetLiveOversampling = { factor ->
                                    liveOversampling = factor.coerceIn(1, 2)
                                    NativeEngine.setLiveOversampling(liveOversampling)
                                },
                                onChangeFixedVelocity = { vel ->
                                    globalVelocity = vel
                                    NativeEngine.setFixedVelocity(vel)
                                },
                                currentTheme = themeStyle,
                                currentWp8Accent = wp8Accent,
                                liveTilesEnabled = liveTilesEnabled,
                                isLayoutEditMode = layoutEditMode,
                                isEditorOnTopPortrait = !layoutPadsOnTop,
                                onSelectTheme = { style ->
                                    themeStyle = style
                                    themeStore.saveThemeStyle(style)
                                },
                                onSelectWp8Accent = { accent ->
                                    wp8Accent = accent
                                    themeStore.saveWp8Accent(accent)
                                },
                                onToggleLiveTiles = { enabled ->
                                    liveTilesEnabled = enabled
                                    themeStore.saveLiveTilesEnabled(enabled)
                                },
                                onToggleLayoutEditMode = { enabled -> layoutEditMode = enabled },
                                onSwapSamplePortraitOrder = {
                                    val next = !layoutPadsOnTop
                                    layoutPadsOnTop = next
                                    layoutPrefs.edit().putBoolean("pads_on_top", next).apply()
                                },
                                onResetLayoutDefaults = {
                                    layoutEditMode = false
                                    layoutPadsOnTop = false
                                    layoutPrefs.edit().putBoolean("pads_on_top", false).apply()
                                },
                                bgImagePath = bgImagePath,
                                bgScaleMode = bgScaleMode,
                                bgDimAlpha = bgDimAlpha,
                                onPickWallpaper = { wallpaperPickerLauncher.launch(arrayOf("image/*", "image/gif")) },
                                onSelectBgScaleMode = { mode ->
                                    bgScaleMode = mode
                                    themeStore.saveBgScaleMode(mode)
                                },
                                onChangeBgDimAlpha = { alpha ->
                                    bgDimAlpha = alpha
                                    themeStore.saveBgDimAlpha(alpha)
                                },
                                onClearWallpaper = {
                                    bgImagePath = null
                                    themeStore.saveBgImagePath(null)
                                    WallpaperStorage.clearFiles(context)
                                },
                                activeProjectId = activeProjectId,
                                projectRefreshKey = projectRefreshKey,
                                onSaveNamedProject = handleSaveNamedProject,
                                onLoadNamedProject = handleLoadNamedProject,
                                onDeleteNamedProject = handleDeleteNamedProject,
                                selectedPadLabel = padSymbolLabel(selectedPadIndex),
                                onConsolidatePatternToPad = { slotIdx, mode ->
                                    renderPatternAction(slotIdx, mode, RenderDestination.Pad(selectedPadIndex))
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                        if (modularLayoutState.topBarOnBottom) {
                            renderLandscapeTopRow()
                        }
                    }
                } else {
                    val loadedCountsPerBank = IntArray(4) { b ->
                        (b * 16 until (b + 1) * 16).count { pads[it]?.isLoaded == true }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Left Column: Controls + Inline Editor (weight 0.44)
                        Column(
                            modifier = Modifier
                                .weight(0.44f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(end = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!modularLayoutState.topBarFloating) {
                            TopBar(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                isEngineRunning = isEngineRunning,
                                isProjectPlaying = seqIsPlaying,
                                isRecording = seqIsRecording,
                                isMasterRecording = isMasterRecording,
                                metronomeEnabled = seqMetronome,
                                playbackSongMode = playbackSongMode,
                                showTopTransportPopup = showTopTransportPopup,
                                showMrecConfigPopup = showMrecConfigPopup,
                                masterRecorderConfig = masterRecorderConfig,
                                masterExportFormat = masterExportFormat,
                                bpm = projectBpm,
                                onSetBpm = { next ->
                                    val clamped = next.coerceIn(40f, 240f)
                                    projectBpm = clamped
                                    NativeEngine.setBpm(clamped)
                                },
                                onAdjustBpm = { delta ->
                                    val next = (projectBpm + delta).coerceIn(40f, 240f)
                                    projectBpm = next
                                    NativeEngine.setBpm(next)
                                },
                                onToggleMetronome = {
                                    val next = !seqMetronome
                                    NativeEngine.setMetronome(next)
                                    seqMetronome = next
                                },
                                onTogglePlayMode = {
                                    playbackSongMode = !playbackSongMode
                                },
                                onShowTopTransportPopup = { showTopTransportPopup = it },
                                onShowMrecConfigPopup = { showMrecConfigPopup = it },
                                onUpdateMasterRecorderConfig = { masterRecorderConfig = it },
                                onSelectMasterExportFormat = { masterExportFormat = it },
                                onStartMasterRecWithConfig = { cfg, fmt ->
                                    masterRecorderConfig = cfg
                                    masterExportFormat = fmt
                                    showMrecConfigPopup = false
                                    handleStartMasterRec(cfg)
                                },
                                onToggleMasterRec = {
                                    if (isMasterRecording) {
                                        handleStopMasterRecAndExport(masterExportFormat)
                                    } else {
                                        handleStartMasterRec(masterRecorderConfig)
                                    }
                                },
                                activeVoices = activeVoiceCount,
                                latencyMs = latencyMs,
                                xrunCount = xrunCount,
                                peakLevel = { peakLevel },
                                routeInfo = audioRouteInfo,
                                layoutEditMode = layoutEditMode,
                                topBarOrder = modularLayoutState.topBarOrder,
                                topBarOnBottom = modularLayoutState.topBarOnBottom,
                                onReorderTopBarItem = { itemId, targetVisualIdx ->
                                    val next = reorderTopBarItem(modularLayoutState, itemId, targetVisualIdx)
                                    modularLayoutState = next
                                    modularLayoutStore.save(next)
                                },
                                onSetTopBarOnBottom = { onBottom ->
                                    val next = setTopBarOnBottom(modularLayoutState, onBottom)
                                    modularLayoutState = next
                                    modularLayoutStore.save(next)
                                },
                                onResetTopBar = resetTopBarAction,
                                onDetachToFloating = detachTopBarToFloating,
                                onDockDragPreview = { active, dyPx ->
                                    topBarDockDragActive = active
                                    topBarDockDragDyPx = dyPx
                                },
                                onToggleLayoutEditMode = { layoutEditMode = !layoutEditMode },
                                onToggleProjectPlay = {
                                    val next = !seqIsPlaying
                                    NativeEngine.setTimelineSongMode(playbackSongMode)
                                    NativeEngine.setPlaying(next)
                                    seqIsPlaying = next
                                },
                                onPanicStop = handlePanicStopAll,
                                onToggleRecord = { handleToggleLiveRecord() },
                                onOpenSettings = { showSettingsDialog = true },
                                onOpenRender = { showRenderDialog = true },
                                canUndo = seqUndoStack.isNotEmpty(),
                                canRedo = seqRedoStack.isNotEmpty(),
                                onUndo = { undoSequenceEdit() },
                                onRedo = { redoSequenceEdit() }
                            )
                            }

                            KoalaModeTabBar(
                                activeTab = activeBottomTab,
                                tabOrder = modularLayoutState.tabOrder,
                                isEditMode = layoutEditMode,
                                highlightedTab = browserDragHoverTab ?: patternDragHoverTab,
                                onTabBoundsChanged = { idx, rect -> tabBounds[idx] = rect },
                                onReorderTab = { tabId, targetVisualIdx ->
                                    val next = reorderTabBar(modularLayoutState, tabId, targetVisualIdx)
                                    modularLayoutState = next
                                    modularLayoutStore.save(next)
                                },
                                onSelectTab = { activeBottomTab = it }
                            )

                            if (audioRouteInfo.isBluetooth) {
                                BluetoothLatencyWarningBanner(deviceName = audioRouteInfo.deviceName)
                            }

                            if (isImporting) {
                                ImportProgressBanner(statusText = importStatusText)
                            }

                            when (activeBottomTab) {
                                0 -> {
                                    val currentPad = pads[selectedPadIndex] ?: PadUiModel(selectedPadIndex)
                                    PadInlineEditor(
                                        pad = currentPad,
                                        bpm = projectBpm,
                                        isEngineRunning = isEngineRunning,
                                        isCompactHeight = true,
                                        onUpdatePad = { updated ->
                                            pads[updated.index] = updated
                                            triggerAutoSave()
                                        },
                                        onRequestFullWaveEdit = { idx -> waveEditorPad = idx },
                                        onRequestImportAudio = { idx ->
                                            targetPadForImport = idx
                                            selectedPadIndex = idx
                                            returnToSampleAfterBrowserLoad = true
                                            activeBottomTab = 4
                                        },
                                        onDeletePad = { idx ->
                                            NativeEngine.clearPad(idx)
                                            NativeEngine.resetPadEq(idx)
                                            pads[idx] = PadUiModel(idx, isLoaded = false, name = "EMPTY")
                                            triggerAutoSave()
                                        },
                                        onTogglePianoMode = { idx -> handlePadPianoTap(idx) },
                                        onClonePad = { idx ->
                                            val src = pads[idx] ?: PadUiModel(idx)
                                            val dstIdx = (0 until NativeEngine.NUM_PADS).firstOrNull { pads[it]?.isLoaded != true }
                                            if (dstIdx == null) {
                                                Toast.makeText(context, "No empty pad slots available to clone", Toast.LENGTH_SHORT).show()
                                            } else {
                                                if (src.isLoaded) NativeEngine.copyPad(idx, dstIdx)
                                                pads[dstIdx] = src.copy(index = dstIdx, midiKeyboardMode = false)
                                                selectedPadIndex = dstIdx
                                                triggerAutoSave()
                                                Toast.makeText(context, "Cloned ${padSymbolLabel(idx)} -> ${padSymbolLabel(dstIdx)}", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onRemoveAudio = { idx ->
                                            val src = pads[idx] ?: PadUiModel(idx)
                                            NativeEngine.clearPad(idx)
                                            pads[idx] = src.copy(
                                                isLoaded = false,
                                                name = "EMPTY",
                                                durationSec = 0.0f,
                                                waveform = FloatArray(0)
                                            )
                                            triggerAutoSave()
                                            Toast.makeText(context, "${padSymbolLabel(idx)} audio removed", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                                else -> {
                                    val activeSlot = patternBank.getOrElse(activePatternIndex) { PatternSlotConfig(activePatternIndex) }
                                    SequencerView(
                                        patternBank = patternBank,
                                        activePatternIndex = activePatternIndex,
                                        bpm = projectBpm,
                                        isPlaying = seqIsPlaying,
                                        isRecording = seqIsRecording,
                                        metronomeEnabled = seqMetronome,
                                        playheadStepFloat = { seqPlayheadFloat },
                                        canUndo = seqUndoStack.isNotEmpty(),
                                        isCompactHeight = true,
                                        onSelectPattern = { slotIdx -> selectPatternSlot(slotIdx) },
                                        onUpdatePatternSlot = { idx, slot, pushUndo -> commitPatternSlot(idx, slot, pushUndo) },
                                        onOpenPianoRoll = { showPianoRoll = true },
                                        onUndo = { undoSequenceEdit() },
                                        onClearActivePattern = {
                                            commitPatternSlot(
                                                activePatternIndex,
                                                activeSlot.copy(notes = emptyList()),
                                                true
                                            )
                                        },
                                        onChangeLength = { newLen ->
                                            commitPatternSlot(
                                                activePatternIndex,
                                                activeSlot.copy(
                                                    lengthSteps = newLen,
                                                    notes = activeSlot.notes.filter { it.tick < newLen * 2 }
                                                ),
                                                true
                                            )
                                        },
                                        onTogglePlay = {
                                            val next = !seqIsPlaying
                                            if (next) {
                                                NativeEngine.setTimelineSongMode(false)
                                                playbackSongMode = false
                                            }
                                            NativeEngine.setPlaying(next)
                                            seqIsPlaying = next
                                        },
                                        onToggleRecord = { handleToggleLiveRecord() },
                                        onToggleMetronome = {
                                            val next = !seqMetronome
                                            NativeEngine.setMetronome(next)
                                            seqMetronome = next
                                        },
                                        onBpmChanged = { newBpm ->
                                            projectBpm = newBpm
                                            triggerAutoSave()
                                        },
                                        isMasterRecording = isMasterRecording,
                                        masterRecorderConfig = masterRecorderConfig,
                                        masterExportFormat = masterExportFormat,
                                        onUpdateMasterRecorderConfig = { masterRecorderConfig = it },
                                        onSelectMasterExportFormat = { masterExportFormat = it },
                                        onStartMasterRec = handleStartMasterRec,
                                        onStopMasterRecAndExport = handleStopMasterRecAndExport,
                                        onRenderPattern = renderPatternAction,
                                        onRequestConsolidateToPad = { slotIdx ->
                                            patternConsolidatePrompt = PatternConsolidatePrompt(slotIdx, selectedPadIndex)
                                        },
                                        isPatternDragActive = draggingPatternIndex != null,
                                        draggingPatternIndex = draggingPatternIndex,
                                        highlightedPatternIndex = dragHighlightedPatternIndex,
                                        onPatternSlotBoundsChanged = { idx, rect -> patternSlotBounds[idx] = rect },
                                        onPatternDragStart = handlePatternDragStart,
                                        onPatternDragMove = handlePatternDragMove,
                                        onPatternDragEnd = handlePatternDragEnd,
                                        patternAutoClips = timelineAutomationClips,
                                        playheadBeat = { if (playbackSongMode) timelinePlayheadBeat else (seqPlayheadFloat * 0.25f) },
                                        patternInputMode = patternInputMode,
                                        onSetPatternInputMode = { patternInputMode = it },
                                        onUpdateAutoClip = { updated ->
                                            val nextClips = timelineAutomationClips.map { if (it.clipId == updated.clipId) updated else it }
                                            timelineAutomationClips = nextClips
                                            TimelineArrangementSync.syncToNative(patternBank, timelinePatternClips, timelineLanes, timelineTracks, nextClips)
                                            triggerAutoSave()
                                        },
                                        onDeleteAutoClip = { clipId ->
                                            val nextClips = timelineAutomationClips.filterNot { it.clipId == clipId }
                                            timelineAutomationClips = nextClips
                                            TimelineArrangementSync.syncToNative(patternBank, timelinePatternClips, timelineLanes, timelineTracks, nextClips)
                                            triggerAutoSave()
                                        }
                                    )
                                }
                            }

                            LandscapeControls(
                                masterVolume = masterVolume,
                                onVolumeChange = { vol ->
                                    masterVolume = vol
                                    NativeEngine.setMasterGain(vol)
                                    triggerAutoSave()
                                },
                                velocity = globalVelocity,
                                onVelocityChange = { globalVelocity = it },
                                cpuLoad = cpuLoad,
                                sampleRate = sampleRate,
                                bufferSize = bufferSize
                            )
                        }

                        // Right Column: PlayStation Bank Bar + Pad Grid 4x4 (weight 0.56)
                        Column(
                            modifier = Modifier
                                .weight(0.56f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PlayStationBankBar(
                                activeBank = activePadBank,
                                loadedCounts = loadedCountsPerBank,
                                highlightedBank = dragHighlightedBank,
                                onBankBoundsChanged = { b, rect -> bankTabBounds[b] = rect },
                                onSelectBank = { b ->
                                    activePadBank = b
                                    if (selectedPadIndex / 16 != b) {
                                        selectedPadIndex = b * 16
                                    }
                                }
                            )
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                val gridSize = minOf(maxWidth, maxHeight)
                                PadGrid4x4(
                                    modifier = Modifier.size(gridSize),
                                    pads = pads,
                                    bankOffset = activePadBank * 16,
                                    selectedPadIndex = selectedPadIndex,
                                    isEnabled = !isProjectLoading,
                                    bankBounds = bankTabBounds,
                                    onBankHoverChanged = { dragHighlightedBank = it },
                                    onSelectBank = { b ->
                                        activePadBank = b
                                        if (selectedPadIndex / 16 != b) {
                                            selectedPadIndex = b * 16
                                        }
                                    },
                                    onSelectPad = { index ->
                                        selectedPadIndex = index
                                    },
                                    onEmptyPadTap = { index ->
                                        selectedPadIndex = index
                                        targetPadForImport = index
                                        returnToSampleAfterBrowserLoad = true
                                        activeBottomTab = 4
                                    },
                                    onLongPress = { index ->
                                        selectedPadIndex = index
                                        showPadActionBar = true
                                    },
                                    onPadDragDrop = handlePadDragDrop,
                                    isCopyMode = effectiveCopyMode,
                                    isDeleteMode = deletePadMode,
                                    deleteSelectedPads = deleteSelectedPads,
                                    onToggleDeletePad = handleToggleDeletePad,
                                    onCopyPadDragDrop = handleCopyPadDragDrop,
                                    onPadGearTap = handlePadGearTap,
                                    onPadPianoTap = handlePadPianoTap,
                                    onUpdatePadMidiConfig = handleUpdatePadMidiConfig,
                                    externalHighlightedPad = dragHighlightedPadIndex,
                                    isPatternDragActive = draggingPatternIndex != null,
                                    onPadBoundsChanged = { idx, rect -> padCellBounds[idx] = rect },
                                    isEditMode = layoutEditMode,
                                    padSlotOrder = modularLayoutState.padSlotOrder,
                                    padSizes = modularLayoutState.padSizes,
                                    onPadEditReorder = { srcPad, dstSlot ->
                                        val next = reorderPadMagneticSlot(modularLayoutState, activePadBank * 16, srcPad, dstSlot)
                                        modularLayoutState = next
                                        modularLayoutStore.save(next)
                                    },
                                    onPadEditResize = { pIdx, newScale ->
                                        val next = resizePadInLayout(modularLayoutState, pIdx, newScale)
                                        modularLayoutState = next
                                        modularLayoutStore.save(next)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // FREE-FLOATING TRANSPORT BAR: place anywhere in 2D X/Y & pinch-resize tiny!
            if (modularLayoutState.topBarFloating) {
                val baseW = (viewportWidthDp * topBarLiveWidthFrac.coerceIn(MIN_TOP_BAR_WIDTH_FRAC, MAX_TOP_BAR_WIDTH_FRAC))
                    .coerceIn(136.dp, viewportWidthDp)
                val baseH = 48.dp
                val baseWPx = with(barDensity) { baseW.toPx() }
                val baseHPx = with(barDensity) { baseH.toPx() }
                val scaledWPx = baseWPx * topBarLiveScale
                val scaledHPx = baseHPx * topBarLiveScale
                val slackX = (viewportWidthPx - scaledWPx).coerceAtLeast(0f)
                val slackY = (viewportHeightPx - scaledHPx).coerceAtLeast(0f)
                val posX = (modularLayoutState.topBarPosXFrac * slackX + topBarLiveDragX).coerceIn(0f, slackX)
                val posY = (modularLayoutState.topBarPosYFrac * slackY + topBarLiveDragY).coerceIn(0f, slackY)
                val cornerHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current

                Box(
                    modifier = Modifier
                        .zIndex(if (topBarIsFreeActive) 65f else 38f)
                        .offset { IntOffset(posX.roundToInt(), posY.roundToInt()) }
                        .width(baseW)
                        .height(baseH)
                        .graphicsLayer {
                            scaleX = topBarLiveScale
                            scaleY = topBarLiveScale
                            transformOrigin = TransformOrigin(0f, 0f)
                            shadowElevation = if (topBarIsFreeActive) 22f else 10f
                        }
                        // Direct 2-finger pinch anywhere on the floating bar to shrink/enlarge freely on GPU
                        .then(
                            if (layoutEditMode) {
                                Modifier.pointerInput(modularLayoutState.topBarScale, modularLayoutState.topBarWidthFrac, slackX, slackY) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                        var pinching = false
                                        var nextScale = modularLayoutState.topBarScale
                                        var nextWidth = modularLayoutState.topBarWidthFrac
                                        while (true) {
                                            val evt = awaitPointerEvent(PointerEventPass.Initial)
                                            val pressed = evt.changes.count { it.pressed }
                                            if (pressed >= 2) {
                                                val zoom = evt.calculateZoom()
                                                if (kotlin.math.abs(zoom - 1f) > 0.004f) {
                                                    if (!pinching) {
                                                        pinching = true
                                                        topBarIsFreeActive = true
                                                        cornerHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                                    }
                                                    nextScale = (nextScale * zoom).coerceIn(MIN_TOP_BAR_SCALE, MAX_TOP_BAR_SCALE)
                                                    nextWidth = (nextWidth * (0.65f + 0.35f * zoom)).coerceIn(MIN_TOP_BAR_WIDTH_FRAC, MAX_TOP_BAR_WIDTH_FRAC)
                                                    topBarLiveScale = nextScale
                                                    topBarLiveWidthFrac = nextWidth
                                                    evt.changes.forEach { it.consume() }
                                                }
                                            } else if (pressed == 0) {
                                                if (pinching) {
                                                    topBarIsFreeActive = false
                                                    commitTopBarFreePlacement(
                                                        true,
                                                        modularLayoutState.topBarPosXFrac,
                                                        modularLayoutState.topBarPosYFrac,
                                                        nextWidth,
                                                        nextScale
                                                    )
                                                }
                                                break
                                            }
                                        }
                                    }
                                }
                            } else Modifier
                        )
                        .testTag("floating_top_bar_overlay")
                ) {
                    TopBar(
                        modifier = Modifier.fillMaxSize(),
                        isEngineRunning = isEngineRunning,
                        isProjectPlaying = seqIsPlaying,
                        isRecording = seqIsRecording,
                        isMasterRecording = isMasterRecording,
                        metronomeEnabled = seqMetronome,
                        playbackSongMode = playbackSongMode,
                        showTopTransportPopup = showTopTransportPopup,
                        showMrecConfigPopup = showMrecConfigPopup,
                        masterRecorderConfig = masterRecorderConfig,
                        masterExportFormat = masterExportFormat,
                        bpm = projectBpm,
                        onSetBpm = { next ->
                            val clamped = next.coerceIn(40f, 240f)
                            projectBpm = clamped
                            NativeEngine.setBpm(clamped)
                        },
                        onAdjustBpm = { delta ->
                            val next = (projectBpm + delta).coerceIn(40f, 240f)
                            projectBpm = next
                            NativeEngine.setBpm(next)
                        },
                        onToggleMetronome = {
                            val next = !seqMetronome
                            NativeEngine.setMetronome(next)
                            seqMetronome = next
                        },
                        onTogglePlayMode = {
                            playbackSongMode = !playbackSongMode
                        },
                        onShowTopTransportPopup = { showTopTransportPopup = it },
                        onShowMrecConfigPopup = { showMrecConfigPopup = it },
                        onUpdateMasterRecorderConfig = { masterRecorderConfig = it },
                        onSelectMasterExportFormat = { masterExportFormat = it },
                        onStartMasterRecWithConfig = { cfg, fmt ->
                            masterRecorderConfig = cfg
                            masterExportFormat = fmt
                            showMrecConfigPopup = false
                            handleStartMasterRec(cfg)
                        },
                        onToggleMasterRec = {
                            if (isMasterRecording) {
                                handleStopMasterRecAndExport(masterExportFormat)
                            } else {
                                handleStartMasterRec(masterRecorderConfig)
                            }
                        },
                        activeVoices = activeVoiceCount,
                        latencyMs = latencyMs,
                        xrunCount = xrunCount,
                        peakLevel = { peakLevel },
                        routeInfo = audioRouteInfo,
                        layoutEditMode = layoutEditMode,
                        isFloating = true,
                        barScale = topBarLiveScale,
                        topBarOrder = modularLayoutState.topBarOrder,
                        topBarOnBottom = modularLayoutState.topBarOnBottom,
                        onReorderTopBarItem = { itemId, targetVisualIdx ->
                            val next = reorderTopBarItem(modularLayoutState, itemId, targetVisualIdx)
                            modularLayoutState = next
                            modularLayoutStore.save(next)
                        },
                        onSetTopBarOnBottom = { onBottom ->
                            val next = setTopBarOnBottom(modularLayoutState, onBottom)
                            modularLayoutState = next
                            modularLayoutStore.save(next)
                        },
                        onResetTopBar = resetTopBarAction,
                        onFreeMoveDrag = { dx, dy ->
                            topBarIsFreeActive = true
                            topBarLiveDragX += dx
                            topBarLiveDragY += dy
                        },
                        onFreeMoveEnd = {
                            val finalX = ((modularLayoutState.topBarPosXFrac * slackX + topBarLiveDragX) / slackX.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val finalY = ((modularLayoutState.topBarPosYFrac * slackY + topBarLiveDragY) / slackY.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            topBarLiveDragX = 0f
                            topBarLiveDragY = 0f
                            topBarIsFreeActive = false
                            when (resolveTopBarDropZone(finalX, finalY, topBarLiveWidthFrac, topBarLiveScale, modularLayoutState.snapEnabled)) {
                                TopBarDropZone.DOCK_TOP -> {
                                    topBarLiveWidthFrac = 1f
                                    topBarLiveScale = 1f
                                    val next = setTopBarOnBottom(modularLayoutState, false)
                                    modularLayoutState = next
                                    modularLayoutStore.save(next)
                                }
                                TopBarDropZone.DOCK_BOTTOM -> {
                                    topBarLiveWidthFrac = 1f
                                    topBarLiveScale = 1f
                                    val next = setTopBarOnBottom(modularLayoutState, true)
                                    modularLayoutState = next
                                    modularLayoutStore.save(next)
                                }
                                TopBarDropZone.FLOATING -> {
                                    commitTopBarFreePlacement(true, finalX, finalY, topBarLiveWidthFrac, topBarLiveScale)
                                }
                            }
                        },
                        onToggleLayoutEditMode = { layoutEditMode = !layoutEditMode },
                        onToggleProjectPlay = {
                            val next = !seqIsPlaying
                            NativeEngine.setTimelineSongMode(playbackSongMode)
                            NativeEngine.setPlaying(next)
                            seqIsPlaying = next
                        },
                        onPanicStop = handlePanicStopAll,
                        onToggleRecord = { handleToggleLiveRecord() },
                        onOpenSettings = { showSettingsDialog = true },
                        onOpenRender = { showRenderDialog = true },
                        canUndo = seqUndoStack.isNotEmpty(),
                        canRedo = seqRedoStack.isNotEmpty(),
                        onUndo = { undoSequenceEdit() },
                        onRedo = { redoSequenceEdit() }
                    )

                    if (layoutEditMode) {
                        // Bottom-right L-bracket corner grip: 1-finger drag resizes width & scale freely
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(48.dp)
                                .pointerInput(modularLayoutState.topBarWidthFrac, modularLayoutState.topBarScale) {
                                    var startW = modularLayoutState.topBarWidthFrac
                                    var startS = modularLayoutState.topBarScale
                                    var accX = 0f
                                    var accY = 0f
                                    detectDragGestures(
                                        onDragStart = {
                                            topBarIsFreeActive = true
                                            startW = modularLayoutState.topBarWidthFrac
                                            startS = modularLayoutState.topBarScale
                                            accX = 0f
                                            accY = 0f
                                            cornerHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                        },
                                        onDragCancel = {
                                            topBarIsFreeActive = false
                                            topBarLiveWidthFrac = startW
                                            topBarLiveScale = startS
                                        },
                                        onDragEnd = {
                                            topBarIsFreeActive = false
                                            commitTopBarFreePlacement(
                                                true,
                                                modularLayoutState.topBarPosXFrac,
                                                modularLayoutState.topBarPosYFrac,
                                                topBarLiveWidthFrac,
                                                topBarLiveScale
                                            )
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            accX += dragAmount.x
                                            accY += dragAmount.y
                                            topBarLiveWidthFrac = (startW + accX / viewportWidthPx.coerceAtLeast(1f)).coerceIn(MIN_TOP_BAR_WIDTH_FRAC, MAX_TOP_BAR_WIDTH_FRAC)
                                            topBarLiveScale = (startS + (accY / 200f) + (accX / 900f)).coerceIn(MIN_TOP_BAR_SCALE, MAX_TOP_BAR_SCALE)
                                        }
                                    )
                                }
                                .testTag("floating_top_bar_corner_resize"),
                            contentAlignment = Alignment.BottomEnd
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .size(20.dp)
                                    .padding(end = 2.dp, bottom = 2.dp)
                            ) {
                                val st = 3.dp.toPx()
                                val col = if (topBarIsFreeActive) visuals.accentPrimary else visuals.accentSecondary
                                drawLine(col, Offset(size.width, 0f), Offset(size.width, size.height), strokeWidth = st, cap = StrokeCap.Round)
                                drawLine(col, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = st, cap = StrokeCap.Round)
                            }
                        }

                        if (topBarIsFreeActive) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .offset(y = (-24).dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(visuals.accentPrimary)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${(topBarLiveWidthFrac * 100).roundToInt()}% × ${(topBarLiveScale * 100).roundToInt()}%",
                                    fontFamily = visuals.bodyFont,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 8.sp,
                                    color = visuals.onAccentPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Magnetic TOP / BOTTOM dock target rails shown while dragging TopBar in Layout Edit Mode
            if (layoutEditMode && (topBarIsFreeActive || topBarDockDragActive)) {
                val activeDropZone = if (modularLayoutState.topBarFloating) {
                    val baseW = (viewportWidthDp * topBarLiveWidthFrac.coerceIn(MIN_TOP_BAR_WIDTH_FRAC, MAX_TOP_BAR_WIDTH_FRAC))
                        .coerceIn(136.dp, viewportWidthDp)
                    val sX = (viewportWidthPx - with(barDensity) { baseW.toPx() } * topBarLiveScale).coerceAtLeast(1f)
                    val sY = (viewportHeightPx - with(barDensity) { 48.dp.toPx() } * topBarLiveScale).coerceAtLeast(1f)
                    val fx = ((modularLayoutState.topBarPosXFrac * sX + topBarLiveDragX) / sX).coerceIn(0f, 1f)
                    val fy = ((modularLayoutState.topBarPosYFrac * sY + topBarLiveDragY) / sY).coerceIn(0f, 1f)
                    resolveTopBarDropZone(fx, fy, topBarLiveWidthFrac, topBarLiveScale, modularLayoutState.snapEnabled)
                } else {
                    val thr = with(barDensity) { 42.dp.toPx() }
                    when {
                        topBarDockDragDyPx >= thr -> TopBarDropZone.DOCK_BOTTOM
                        topBarDockDragDyPx <= -thr -> TopBarDropZone.DOCK_TOP
                        else -> TopBarDropZone.FLOATING
                    }
                }
                val topHot = activeDropZone == TopBarDropZone.DOCK_TOP
                val botHot = activeDropZone == TopBarDropZone.DOCK_BOTTOM
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .height(48.dp)
                        .zIndex(58f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (topHot) visuals.accentPrimary.copy(alpha = 0.34f) else visuals.bgPanel.copy(alpha = 0.22f))
                        .border(
                            width = if (topHot) 2.5.dp else 1.2.dp,
                            color = if (topHot) visuals.accentPrimary else visuals.accentSecondary.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .testTag("top_bar_snap_guide_top"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (topHot) "🧲 ENCAIXAR NO TOPO" else "TOPO",
                        fontFamily = visuals.bodyFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        color = if (topHot) visuals.textPrimary else visuals.textSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .height(48.dp)
                        .zIndex(58f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (botHot) visuals.accentPrimary.copy(alpha = 0.34f) else visuals.bgPanel.copy(alpha = 0.22f))
                        .border(
                            width = if (botHot) 2.5.dp else 1.2.dp,
                            color = if (botHot) visuals.accentPrimary else visuals.accentSecondary.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .testTag("top_bar_snap_guide_bottom"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (botHot) "🧲 ENCAIXAR EMBAIXO" else "INFERIOR",
                        fontFamily = visuals.bodyFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        color = if (botHot) visuals.textPrimary else visuals.textSecondary
                    )
                }
            }

            // Floating draggable Pad Actions Pill: Copy (multi-touch hold or tap-to-arm) & Multi-Delete (red batch select)
            if (showPadActionBar || copyPadMode || copyHoldActive || deletePadMode || layoutEditMode) {
                BackHandler(enabled = !layoutEditMode && (showPadActionBar || copyPadMode || deletePadMode)) {
                    if (deletePadMode || copyPadMode) {
                        copyPadMode = false
                        copyHoldActive = false
                        deletePadMode = false
                        deleteSelectedPads = emptySet()
                    } else {
                        showPadActionBar = false
                    }
                }
                var padActionsWidthPx by remember { mutableFloatStateOf(with(barDensity) { 196.dp.toPx() }) }
                var padActionsHeightPx by remember { mutableFloatStateOf(with(barDensity) { 54.dp.toPx() }) }
                var padActionsDragX by remember { mutableFloatStateOf(0f) }
                var padActionsDragY by remember { mutableFloatStateOf(0f) }
                var isDraggingPadActions by remember { mutableStateOf(false) }

                val maxPillX = (viewportWidthPx - padActionsWidthPx).coerceAtLeast(1f)
                val maxPillY = (viewportHeightPx - padActionsHeightPx).coerceAtLeast(1f)
                val curPillX = (modularLayoutState.padActionsPosXFrac * maxPillX + padActionsDragX).coerceIn(0f, maxPillX)
                val curPillY = (modularLayoutState.padActionsPosYFrac * maxPillY + padActionsDragY).coerceIn(0f, maxPillY)

                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset(curPillX.roundToInt(), curPillY.roundToInt()) }
                        .zIndex(if (isDraggingPadActions) 72f else 62f)
                        .graphicsLayer {
                            shadowElevation = if (isDraggingPadActions) 18f else 10f
                        }
                        .onGloballyPositioned { coords ->
                            padActionsWidthPx = coords.size.width.toFloat().coerceAtLeast(1f)
                            padActionsHeightPx = coords.size.height.toFloat().coerceAtLeast(1f)
                        }
                        .then(
                            if (layoutEditMode) {
                                Modifier.pointerInput(modularLayoutState.padActionsPosXFrac, modularLayoutState.padActionsPosYFrac, maxPillX, maxPillY) {
                                    detectDragGestures(
                                        onDragStart = {
                                            isDraggingPadActions = true
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            padActionsDragX += dragAmount.x
                                            padActionsDragY += dragAmount.y
                                        },
                                        onDragEnd = {
                                            isDraggingPadActions = false
                                            val committedX = ((modularLayoutState.padActionsPosXFrac * maxPillX + padActionsDragX) / maxPillX).coerceIn(0f, 1f)
                                            val committedY = ((modularLayoutState.padActionsPosYFrac * maxPillY + padActionsDragY) / maxPillY).coerceIn(0f, 1f)
                                            padActionsDragX = 0f
                                            padActionsDragY = 0f
                                            val next = setPadActionsPosition(modularLayoutState, committedX, committedY)
                                            modularLayoutState = next
                                            modularLayoutStore.save(next)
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
                    color = visuals.bgPanel.copy(alpha = 0.94f)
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
                                .background(
                                    if (effectiveCopyMode) visuals.accentPrimary else visuals.bgSurface
                                )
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
                                                copyHoldActive = true
                                                deletePadMode = false
                                                deleteSelectedPads = emptySet()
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
                                                copyHoldActive = false
                                                val heldMs = upTime - downTime
                                                if (!cancelled && heldMs < 260L) {
                                                    copyPadMode = !copyPadMode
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
                                        copyPadMode = false
                                        copyHoldActive = false
                                        deleteSelectedPads = emptySet()
                                        deletePadMode = true
                                    } else if (deleteSelectedPads.isNotEmpty()) {
                                        handleBatchDeleteSelectedPads()
                                    } else {
                                        deletePadMode = false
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
                                    showPadActionBar = false
                                    copyPadMode = false
                                    copyHoldActive = false
                                    deletePadMode = false
                                    deleteSelectedPads = emptySet()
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
        }
    }

    // Pad Context Bottom Sheet: [REPLACE], [CLEAR], [EDIT]
    contextMenuPad?.let { padIndex ->
        val pad = pads[padIndex] ?: PadUiModel(padIndex)
        val padColor = padBankColor(padIndex / 16)
        ModalBottomSheet(
            onDismissRequest = { contextMenuPad = null },
            sheetState = sheetState,
            containerColor = visuals.bgPopup,
            scrimColor = visuals.scrimOverlay,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayStationGlyph(
                        bank = padIndex / 16,
                        tint = padColor,
                        glyphSize = 14.dp,
                        strokeWidthDp = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "%s // %s".format(padSymbolLabel(padIndex), if (pad.isLoaded) pad.name else "EMPTY"),
                        fontFamily = visuals.titleFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = padColor
                    )
                }

                // Action: REPLACE / IMPORT SAMPLE
                ContextActionButton(
                    icon = Icons.Default.FileOpen,
                    label = if (pad.isLoaded) "REPLACE AUDIO SAMPLE" else "IMPORT AUDIO SAMPLE",
                    accent = visuals.statusPositive,
                    onClick = {
                        contextMenuPad = null
                        targetPadForImport = padIndex
                        selectedPadIndex = padIndex
                        returnToSampleAfterBrowserLoad = true
                        activeBottomTab = 4
                    }
                )

                // Action: WAVE EDIT / SLICE
                if (pad.isLoaded) {
                    ContextActionButton(
                        icon = Icons.Default.PlayArrow,
                        label = "WAVE EDIT / SLICE (TRIM & DSP)",
                        accent = visuals.statusPositive,
                        onClick = {
                            val target = padIndex
                            contextMenuPad = null
                            waveEditorPad = target
                        }
                    )
                }

                // Action: EDIT PARAMETERS
                ContextActionButton(
                    icon = Icons.Default.Tune,
                    label = "EDIT PAD PARAMETERS",
                    accent = visuals.accentPrimary,
                    onClick = {
                        contextMenuPad = null
                        inspectorPad = padIndex
                    }
                )

                // Action: CLEAR PAD
                if (pad.isLoaded) {
                    ContextActionButton(
                        icon = Icons.Default.Clear,
                        label = "CLEAR PAD (REMOVE AUDIO)",
                        accent = visuals.accentRecord,
                        onClick = {
                            contextMenuPad = null
                            NativeEngine.clearPad(padIndex)
                            pads[padIndex] = PadUiModel(padIndex, isLoaded = false, name = "EMPTY")
                            Toast.makeText(context, "Pad %02d cleared".format(padIndex + 1), Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Full Waveform Editor & Slicer Modal Overlay (Stage 8)
    waveEditorPad?.let { padIdx ->
        val pad = pads[padIdx] ?: PadUiModel(padIdx)
        BackHandler { waveEditorPad = null }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.95f))
        ) {
            PadEditView(
                padIndex = padIdx,
                padModel = pad,
                onClose = { waveEditorPad = null },
                onSampleModified = { newDurationSec, newWaveform ->
                    pads[padIdx] = (pads[padIdx] ?: PadUiModel(padIdx)).copy(
                        durationSec = newDurationSec,
                        waveform = newWaveform
                    )
                },
                onUpdatePad = { updated ->
                    pads[padIdx] = updated
                }
            )
        }
    }

    // Koala Piano Roll Fullscreen Modal Overlay (with FL Studio Micro-Timing Shift Knob)
    if (showPianoRoll) {
        val activeSlot = patternBank.getOrElse(activePatternIndex) { PatternSlotConfig(activePatternIndex) }
        PianoRollDialog(
            patternSlot = activeSlot,
            pads = pads,
            isPlaying = seqIsPlaying,
            isRecording = seqIsRecording,
            playheadStepFloat = { seqPlayheadFloat },
            canUndo = seqUndoStack.isNotEmpty(),
            canRedo = seqRedoStack.isNotEmpty(),
            onTogglePlay = {
                val next = !seqIsPlaying
                if (next) {
                    NativeEngine.setTimelineSongMode(false)
                    playbackSongMode = false
                }
                NativeEngine.setPlaying(next)
                seqIsPlaying = next
            },
            onStopAll = handlePanicStopAll,
            onToggleRecord = { handleToggleLiveRecord() },
            onChangeLength = { newLen ->
                commitPatternSlot(
                    activePatternIndex,
                    activeSlot.copy(
                        lengthSteps = newLen,
                        notes = activeSlot.notes.filter { it.tick < newLen * 2 }
                    ),
                    true
                )
            },
            onCommitNotes = { newNotes ->
                commitPatternSlot(activePatternIndex, activeSlot.copy(notes = newNotes), true)
            },
            onUndo = { undoSequenceEdit() },
            onRedo = { redoSequenceEdit() },
            onClose = { showPianoRoll = false },
            patternBank = patternBank,
            onSelectPattern = { idx -> selectPatternSlot(idx) },
            onDuplicatePattern = { srcIdx, dstIdx ->
                val srcSlot = patternBank.getOrNull(srcIdx)
                if (srcSlot != null && srcIdx != dstIdx) {
                    commitPatternSlot(dstIdx, srcSlot.copy(index = dstIdx), true)
                    Toast.makeText(context, "Duplicated PAT ${srcIdx + 1} -> PAT ${dstIdx + 1}", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    // Project Manager Dialog
    if (showProjectDialog) {
        ProjectDialog(
            onDismiss = { showProjectDialog = false },
            onSaveNow = {
                showProjectDialog = false
                coroutineScope.launch {
                    saveCurrentProjectSync()
                    Toast.makeText(context, "Project saved to disk!", Toast.LENGTH_SHORT).show()
                }
            },
            onReload = {
                showProjectDialog = false
                coroutineScope.launch {
                    isProjectLoading = true
                    val loadRes = ProjectManager.loadProject(
                        context = context,
                        projectDir = ProjectManager.getDefaultProjectDir(context),
                        targetSampleRate = if (sampleRate > 0) sampleRate else 48000,
                        onProgress = { p, s ->
                            projectLoadingProgress = p
                            projectLoadingText = s
                        }
                    )
                    loadRes.onSuccess { data ->
                        applyLoadedProjectData(data)
                        Toast.makeText(context, "Project reloaded!", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, "Failed to reload: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                    isProjectLoading = false
                }
            },
            onExportZip = {
                showProjectDialog = false
                zipExportLauncher.launch("PadForge_Kit.zip")
            },
            onImportZip = {
                showProjectDialog = false
                zipImportLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
            },
            onEmptyProject = {
                showProjectDialog = false
                // Koala-style instant reset: update UI on frame 0, run engine clear & disk save in background
                for (i in 0 until NativeEngine.NUM_PADS) {
                    pads[i] = PadUiModel(i, isLoaded = false, name = "EMPTY")
                }
                val emptyLanes = defaultTimelineLanes()
                timelineTracks = emptyList()
                timelineLanes = emptyLanes
                timelinePatternClips = emptyList()
                timelineAutomationClips = emptyList()
                mixerChannels = defaultMixerChannels() + defaultMasterChannel()
                patternBank = PatternBankUtils.emptyPatternBank()
                activePatternIndex = 0
                seqUndoStack.clear()
                seqRedoStack.clear()
                projectBpm = 120f
                showPadActionBar = false
                copyPadMode = false
                copyHoldActive = false
                deletePadMode = false
                deleteSelectedPads = emptySet()
                Toast.makeText(context, "Projeto vazio criado", Toast.LENGTH_SHORT).show()

                coroutineScope.launch {
                    val newPatVer = withContext(AppDispatchers.EngineSync) {
                        NativeEngine.clearPattern()
                        for (i in 0 until NativeEngine.NUM_PADS) {
                            NativeEngine.clearPad(i)
                            NativeEngine.resetPadEq(i)
                            NativeEngine.setPadStretchEnabled(i, false)
                            NativeEngine.setPadMixerChannel(i, -1)
                        }
                        for (t in 0 until NativeEngine.MAX_TIMELINE_TRACKS) {
                            NativeEngine.clearTimelineClip(t)
                        }
                        for (ch in 0 until NativeEngine.TOTAL_MIXER_BUSES) {
                            NativeEngine.setMixerChannelVolume(ch, if (ch == NativeEngine.MASTER_BUS_CHANNEL) 0.95f else 0.85f)
                            NativeEngine.setMixerChannelPan(ch, 0.0f)
                            NativeEngine.setMixerChannelMute(ch, false)
                            NativeEngine.setMixerChannelSolo(ch, false)
                            for (sl in 0 until NativeEngine.NUM_MIXER_SLOTS) {
                                NativeEngine.setMixerSlotPlugin(ch, sl, 0)
                                NativeEngine.setMixerSlotBypass(ch, sl, false)
                            }
                        }
                        NativeEngine.setActivePatternIndex(0)
                        TimelineArrangementSync.syncAutomationToNative(emptyList(), emptyLanes)
                        NativeEngine.setBpm(120f)
                        NativeEngine.getPatternVersion()
                    }
                    lastPatternVersion = newPatVer
                    triggerAutoSave()
                }
            },
            onResetDefault = {
                showProjectDialog = false
                val emptyLanes = defaultTimelineLanes()
                timelineTracks = emptyList()
                timelineLanes = emptyLanes
                timelinePatternClips = emptyList()
                timelineAutomationClips = emptyList()
                mixerChannels = defaultMixerChannels() + defaultMasterChannel()
                patternBank = PatternBankUtils.defaultPatternBank()
                activePatternIndex = 0
                seqUndoStack.clear()
                seqRedoStack.clear()
                for (i in 0 until 4) {
                    pads[i] = PadUiModel(
                        index = i,
                        isLoaded = true,
                        name = listOf("808 KICK", "RETRO SNARE", "CLOSED HAT", "OPEN HAT")[i],
                        durationSec = floatArrayOf(1.0f, 1.0f, 0.25f, 0.75f)[i],
                        chokeGroup = if (i == 2 || i == 3) 1 else -1,
                        waveform = FloatArray(0)
                    )
                }
                for (i in 4 until NativeEngine.NUM_PADS) {
                    pads[i] = PadUiModel(i, isLoaded = false, name = "EMPTY")
                }
                Toast.makeText(context, "Reset to default 808 kit", Toast.LENGTH_SHORT).show()

                coroutineScope.launch {
                    val pat0 = patternBank[0]
                    val (newPatVer, wfs) = withContext(AppDispatchers.EngineSync) {
                        NativeEngine.clearPattern()
                        for (i in 0 until NativeEngine.NUM_PADS) {
                            NativeEngine.clearPad(i)
                            NativeEngine.resetPadEq(i)
                            NativeEngine.setPadStretchEnabled(i, false)
                            NativeEngine.setPadMixerChannel(i, -1)
                        }
                        for (t in 0 until NativeEngine.MAX_TIMELINE_TRACKS) {
                            NativeEngine.clearTimelineClip(t)
                        }
                        for (ch in 0 until NativeEngine.TOTAL_MIXER_BUSES) {
                            NativeEngine.setMixerChannelVolume(ch, if (ch == NativeEngine.MASTER_BUS_CHANNEL) 0.95f else 0.85f)
                            NativeEngine.setMixerChannelPan(ch, 0.0f)
                            NativeEngine.setMixerChannelMute(ch, false)
                            NativeEngine.setMixerChannelSolo(ch, false)
                            for (sl in 0 until NativeEngine.NUM_MIXER_SLOTS) {
                                NativeEngine.setMixerSlotPlugin(ch, sl, 0)
                                NativeEngine.setMixerSlotBypass(ch, sl, false)
                            }
                        }
                        NativeEngine.setActivePatternIndex(0)
                        TimelineArrangementSync.syncAutomationToNative(emptyList(), emptyLanes)
                        PatternBankUtils.pushPatternToEngine(pat0)
                        val waves = (0 until 4).map { i ->
                            if (NativeEngine.isAvailable) {
                                NativeEngine.getWaveformPeaks(i, 48)?.takeIf { it.isNotEmpty() } ?: FloatArray(0)
                            } else FloatArray(0)
                        }
                        Pair(NativeEngine.getPatternVersion(), waves)
                    }
                    wfs.forEachIndexed { i, realWf ->
                        if (realWf.isNotEmpty()) {
                            pads[i]?.let { cur -> pads[i] = cur.copy(waveform = realWf) }
                        }
                    }
                    lastPatternVersion = newPatVer
                    triggerAutoSave()
                }
            }
        )
    }

    // Settings & Themes Dialog (Windows Phone 8 Metro #1 + Retro Koala + Audio Engine)
    if (showSettingsDialog) {
        AppSettingsDialog(
            currentTheme = themeStyle,
            currentWp8Accent = wp8Accent,
            liveTilesEnabled = liveTilesEnabled,
            audioRouteLabel = "${audioRouteInfo.routeType.shortLabel} (${audioRouteInfo.deviceName})",
            sampleRateHz = sampleRate,
            bufferSizeFrames = bufferSize,
            fixedVelocity = globalVelocity,
            onSelectTheme = { style ->
                themeStyle = style
                themeStore.saveThemeStyle(style)
            },
            onSelectWp8Accent = { accent ->
                wp8Accent = accent
                themeStore.saveWp8Accent(accent)
            },
            onToggleLiveTiles = { enabled ->
                liveTilesEnabled = enabled
                themeStore.saveLiveTilesEnabled(enabled)
            },
            onApplyAudioConfig = applyAudioHardwareConfig,
            onChangeFixedVelocity = { vel ->
                globalVelocity = vel
                NativeEngine.setFixedVelocity(vel)
            },
            bgImagePath = bgImagePath,
            bgScaleMode = bgScaleMode,
            bgDimAlpha = bgDimAlpha,
            onPickWallpaper = { wallpaperPickerLauncher.launch(arrayOf("image/*", "image/gif")) },
            onSelectBgScaleMode = { mode ->
                bgScaleMode = mode
                themeStore.saveBgScaleMode(mode)
            },
            onChangeBgDimAlpha = { alpha ->
                bgDimAlpha = alpha
                themeStore.saveBgDimAlpha(alpha)
            },
            onClearWallpaper = {
                bgImagePath = null
                themeStore.saveBgImagePath(null)
                WallpaperStorage.clearFiles(context)
            },
            uiScaleDpi = uiScaleDpi,
            onChangeUiScaleDpi = { next ->
                val clamped = next.coerceIn(0.80f, 1.35f)
                uiScaleDpi = clamped
                themeStore.saveUiScaleDpi(clamped)
            },
            isEngineRunning = isEngineRunning,
            onOpenProjectMenu = { showProjectDialog = true },
            onPanicStop = { NativeEngine.stopAll() },
            onToggleEngine = {
                if (isEngineRunning) {
                    NativeEngine.stop()
                    isEngineRunning = false
                } else {
                    val (hwRate, hwBurst) = routeMonitor.queryHardwareConfig()
                    NativeEngine.setAudioDefaults(hwRate, hwBurst)
                    coroutineScope.launch { isEngineRunning = withContext(Dispatchers.IO) { NativeEngine.start() } }
                }
            },
            onDismiss = { showSettingsDialog = false }
        )
    }

    // Koala-style Render / Export Audio Dialog (WAV / MP3 from Timeline or Active Pattern)
    if (showRenderDialog) {
        RenderExportDialog(
            defaultTitle = "PadForge_Mix",
            activePatternIndex = activePatternIndex,
            hasTimelineArrangement = timelineTracks.any { it.isLoaded } || timelinePatternClips.isNotEmpty() || timelineAutomationClips.isNotEmpty(),
            isPreviewPlaying = isPreviewPlaying,
            onStopPreview = {
                NativeEngine.stopPreview()
                isPreviewPlaying = false
            },
            onPlayRenderedPreview = { file ->
                coroutineScope.launch {
                    val targetRate = if (sampleRate > 0) sampleRate else 48000
                    AudioDecoder.decodeAudioFile(file, targetRate).onSuccess { dec ->
                        activePreviewName = file.name
                        previewProgressNorm = 0f
                        NativeEngine.loadAndPlayPreview(dec.directBuffer, dec.frames, dec.sampleRate, false)
                        isPreviewPlaying = true
                    }
                }
            },
            onSaveToDeviceSaf = { file, fileName, _ ->
                pendingExportFile = file
                safRenderCopyLauncher.launch(fileName)
            },
            selectedPadLabel = padSymbolLabel(selectedPadIndex),
            onConsolidateToSelectedPad = { mode ->
                renderPatternAction(activePatternIndex, mode, RenderDestination.Pad(selectedPadIndex))
            },
            onDismiss = { showRenderDialog = false }
        )
    }

    // Koala Swap / Merge / Copy Drop Dialog
    padDropPrompt?.let { prompt ->
        val srcPad = pads[prompt.sourcePadIndex] ?: PadUiModel(prompt.sourcePadIndex)
        val dstPad = pads[prompt.targetPadIndex] ?: PadUiModel(prompt.targetPadIndex)
        KoalaPadDropDialog(
            prompt = prompt,
            sourceName = srcPad.name,
            targetName = dstPad.name,
            onSwap = {
                padDropPrompt = null
                if (NativeEngine.swapPads(prompt.sourcePadIndex, prompt.targetPadIndex)) {
                    pads[prompt.targetPadIndex] = srcPad.copy(index = prompt.targetPadIndex)
                    pads[prompt.sourcePadIndex] = dstPad.copy(index = prompt.sourcePadIndex)
                    selectedPadIndex = prompt.targetPadIndex
                    triggerAutoSave()
                }
            },
            onMerge = {
                padDropPrompt = null
                if (NativeEngine.mergePads(prompt.sourcePadIndex, prompt.targetPadIndex)) {
                    val mergedPeaks = NativeEngine.getWaveformPeaks(prompt.targetPadIndex, 48) ?: dstPad.waveform
                    val mergedDur = (NativeEngine.getPadFrames(prompt.targetPadIndex).toFloat() / sampleRate.coerceAtLeast(48000).toFloat())
                        .coerceAtLeast(max(srcPad.durationSec, dstPad.durationSec))
                    pads[prompt.targetPadIndex] = dstPad.copy(
                        isLoaded = true,
                        name = "${srcPad.name}+${dstPad.name}".take(14),
                        durationSec = mergedDur,
                        waveform = mergedPeaks
                    )
                    selectedPadIndex = prompt.targetPadIndex
                    triggerAutoSave()
                }
            },
            onCopy = {
                padDropPrompt = null
                if (NativeEngine.copyPad(prompt.sourcePadIndex, prompt.targetPadIndex)) {
                    pads[prompt.targetPadIndex] = srcPad.copy(index = prompt.targetPadIndex)
                    selectedPadIndex = prompt.targetPadIndex
                    triggerAutoSave()
                }
            },
            onDismiss = { padDropPrompt = null }
        )
    }

    // Per-Pad Gear Dark Glass Popup Menu (Clone Pad, Open Piano Pad Mode, Remove Audio, Delete Pad)
    padGearMenuTarget?.let { padIdx ->
        val pad = pads[padIdx] ?: PadUiModel(padIdx)
        val padColor = padBankColor(padIdx / 16)
        DarkGlassPopupDialog(
            title = "PAD ${padSymbolLabel(padIdx)}",
            subtitle = if (pad.isLoaded) "${pad.name} • ${"%.2f".format(pad.durationSec)}s" else "EMPTY PAD SLOT",
            accentColor = padColor,
            testTag = "pad_gear_menu",
            onDismiss = { padGearMenuTarget = null }
        ) {
            DarkGlassActionRow(
                label = "CLONE PAD",
                icon = Icons.Default.ContentCopy,
                tint = visuals.accentPrimary,
                testTag = "pad_gear_clone",
                onClick = {
                    val dstIdx = (0 until NativeEngine.NUM_PADS).firstOrNull { pads[it]?.isLoaded != true }
                    padGearMenuTarget = null
                    if (dstIdx == null) {
                        Toast.makeText(context, "No empty pad slots available to clone", Toast.LENGTH_SHORT).show()
                    } else {
                        if (pad.isLoaded) {
                            NativeEngine.copyPad(padIdx, dstIdx)
                        }
                        pads[dstIdx] = pad.copy(index = dstIdx, midiKeyboardMode = false)
                        selectedPadIndex = dstIdx
                        triggerAutoSave()
                        Toast.makeText(context, "Cloned ${padSymbolLabel(padIdx)} -> ${padSymbolLabel(dstIdx)}", Toast.LENGTH_SHORT).show()
                    }
                }
            )
            DarkGlassActionRow(
                label = if (pad.midiKeyboardMode) "CLOSE PIANO PAD MODE" else "OPEN PIANO PAD MODE",
                icon = Icons.Default.MusicNote,
                tint = visuals.statusPositive,
                testTag = "pad_gear_piano",
                onClick = {
                    padGearMenuTarget = null
                    handlePadPianoTap(padIdx)
                }
            )
            DarkGlassActionRow(
                label = "REMOVE AUDIO",
                icon = Icons.Default.Clear,
                tint = visuals.statusWarning,
                testTag = "pad_gear_remove_audio",
                onClick = {
                    padGearMenuTarget = null
                    NativeEngine.clearPad(padIdx)
                    pads[padIdx] = pad.copy(
                        isLoaded = false,
                        name = "EMPTY",
                        durationSec = 0.0f,
                        waveform = FloatArray(0)
                    )
                    triggerAutoSave()
                    Toast.makeText(context, "${padSymbolLabel(padIdx)} audio removed", Toast.LENGTH_SHORT).show()
                }
            )
            DarkGlassActionRow(
                label = "DELETE PAD",
                icon = Icons.Default.Delete,
                tint = visuals.accentRecord,
                testTag = "pad_gear_delete",
                onClick = {
                    padGearMenuTarget = null
                    NativeEngine.clearPad(padIdx)
                    NativeEngine.resetPadEq(padIdx)
                    pads[padIdx] = PadUiModel(padIdx, isLoaded = false, name = "EMPTY")
                    triggerAutoSave()
                    Toast.makeText(context, "${padSymbolLabel(padIdx)} deleted", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    // Floating Mini-Timeline Track Picker Dock (appears when holding a Pattern and dragging over TIMELINE tab)
    draggingPatternIndex?.let { srcIdx ->
        if (showPatternTimelineDock) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(58f)
                    .padding(horizontal = 18.dp, vertical = 112.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 320.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(visuals.bgPopup.copy(alpha = 0.96f))
                        .border(1.5.dp, visuals.accentPrimary, RoundedCornerShape(10.dp))
                        .padding(8.dp)
                        .testTag("pattern_timeline_drop_dock"),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "SOLTAR P${srcIdx + 1} NA TIMELINE",
                        fontFamily = visuals.titleFont,
                        color = visuals.accentPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                    for (lane in 0 until 8) {
                        val isHit = patternDragTargetLane == lane
                        val lanePatCount = timelinePatternClips.count { it.laneIndex == lane }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 38.dp)
                                .onGloballyPositioned { coords ->
                                    patternTimelineDropBounds[lane] = coords.boundsInRoot()
                                }
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isHit) visuals.accentPrimary else visuals.bgSurface)
                                .border(1.dp, if (isHit) visuals.textPrimary else visuals.borderColor, RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("pattern_timeline_lane_$lane"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "T${lane + 1}",
                                fontFamily = visuals.titleFont,
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp,
                                color = if (isHit) visuals.onAccentPrimary else visuals.accentPrimary
                            )
                            Text(
                                text = if (lanePatCount == 0) "Vazia" else "$lanePatCount patterns",
                                fontFamily = visuals.bodyFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                color = if (isHit) visuals.onAccentPrimary else visuals.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    // Floating Pattern Drag Ghost Badge (visible across Sequencer -> Pattern Slots, 4x4 Pad Grid, or Timeline tab)
    draggingPatternIndex?.let { srcIdx ->
        val badgeText = when {
            patternDragTargetLane != null -> "P${srcIdx + 1} -> TIMELINE T${patternDragTargetLane!! + 1}"
            patternDragHoverTab == 3 -> "P${srcIdx + 1} -> TIMELINE"
            dragHighlightedPadIndex != null -> "P${srcIdx + 1} -> ${padSymbolLabel(dragHighlightedPadIndex!!)}"
            dragHighlightedPatternIndex != null -> "CLONAR P${srcIdx + 1} -> P${dragHighlightedPatternIndex!! + 1}"
            else -> "ARRASTANDO P${srcIdx + 1}"
        }
        Box(
            modifier = Modifier
                .zIndex(60f)
                .offset {
                    IntOffset(
                        (patternDragRootOffset.x - 110f).roundToInt(),
                        (patternDragRootOffset.y - 72f).roundToInt()
                    )
                }
                .clip(RoundedCornerShape(8.dp))
                .background(visuals.bgPopup.copy(alpha = 0.95f))
                .border(1.5.dp, visuals.accentPrimary, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("pattern_drag_ghost")
        ) {
            Text(
                text = badgeText,
                fontFamily = visuals.bodyFont,
                color = visuals.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black
            )
        }
    }

    // Floating Browser 4x4 Pad Drop Dock (appears when holding an AUDIO row and dragging over SAMPLE tab)
    if (draggingBrowserEntry != null && showBrowserPadDock) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(58f)
                .padding(horizontal = 18.dp, vertical = 120.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 320.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(visuals.bgPopup.copy(alpha = 0.96f))
                    .border(1.5.dp, visuals.accentPrimary, RoundedCornerShape(10.dp))
                    .padding(8.dp)
                    .testTag("browser_pad_drop_dock"),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "DROP ON PAD (${when (activePadBank) { 0 -> "□"; 1 -> "✕"; 2 -> "○"; else -> "△" }})",
                    fontFamily = visuals.titleFont,
                    color = visuals.accentPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black
                )
                for (r in 0 until 4) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (c in 0 until 4) {
                            val localIdx = r * 4 + c
                            val absIdx = activePadBank * 16 + localIdx
                            val isHit = browserDragTargetPad == localIdx
                            val p = pads[absIdx]
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .onGloballyPositioned { coords ->
                                        browserPadDropBounds[localIdx] = coords.boundsInRoot()
                                    }
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        when {
                                            isHit -> visuals.accentPrimary
                                            p?.isLoaded == true -> visuals.bgPanelElevated
                                            else -> visuals.bgSurface
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        if (isHit) visuals.textPrimary else visuals.borderColor,
                                        RoundedCornerShape(6.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${localIdx + 1}",
                                    fontFamily = visuals.bodyFont,
                                    color = if (isHit) {
                                        if (visuals.accentPrimary.luminance() > 0.55f) Color(0xFF101216) else Color.White
                                    } else {
                                        visuals.textPrimary
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Floating Mini-Timeline Track Picker Dock (appears when dragging a Browser AUDIO row over TIMELINE tab)
    if (draggingBrowserEntry != null && showBrowserTimelineDock) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(58f)
                .padding(horizontal = 18.dp, vertical = 112.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 320.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(visuals.bgPopup.copy(alpha = 0.96f))
                    .border(1.5.dp, visuals.statusPositive, RoundedCornerShape(10.dp))
                    .padding(8.dp)
                    .testTag("browser_timeline_drop_dock"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "SOLTAR NA TRACK DA TIMELINE",
                    fontFamily = visuals.titleFont,
                    color = visuals.statusPositive,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black
                )
                for (lane in 0 until 8) {
                    val isHit = browserDragTargetLane == lane
                    val laneClips = timelineTracks.filter { it.isLoaded && it.laneIndex == lane }
                    val laneSummary = when {
                        laneClips.isEmpty() -> "Vazia"
                        laneClips.size == 1 -> laneClips.first().name.take(18)
                        else -> "${laneClips.size} clips"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 38.dp)
                            .onGloballyPositioned { coords ->
                                browserTimelineDropBounds[lane] = coords.boundsInRoot()
                            }
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                when {
                                    isHit -> visuals.statusPositive
                                    laneClips.isNotEmpty() -> visuals.bgPanelElevated
                                    else -> visuals.bgSurface
                                }
                            )
                            .border(
                                1.dp,
                                if (isHit) visuals.textPrimary else visuals.borderColor,
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("browser_timeline_lane_$lane"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "T${lane + 1}",
                            fontFamily = visuals.titleFont,
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp,
                            color = if (isHit) {
                                if (visuals.statusPositive.luminance() > 0.55f) Color(0xFF101216) else Color.White
                            } else {
                                visuals.statusPositive
                            }
                        )
                        Text(
                            text = laneSummary,
                            fontFamily = visuals.bodyFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            color = if (isHit) {
                                if (visuals.statusPositive.luminance() > 0.55f) Color(0xFF101216) else Color.White
                            } else {
                                visuals.textSecondary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    // Floating Browser Audio Drag Chip
    draggingBrowserEntry?.let { entry ->
        val badgeText = when {
            browserDragTargetPad != null -> "-> PAD ${activePadBank * 16 + browserDragTargetPad!! + 1}"
            browserDragTargetLane != null -> "-> TRACK ${browserDragTargetLane!! + 1}"
            browserDragHoverTab == 3 -> "-> TIMELINE"
            browserDragHoverTab == 0 -> "-> SAMPLE PAD"
            else -> entry.name.take(18)
        }
        val accent = when {
            browserDragTargetPad != null || browserDragHoverTab == 0 -> visuals.accentPrimary
            browserDragTargetLane != null || browserDragHoverTab == 3 -> visuals.statusPositive
            else -> visuals.textSecondary
        }
        Box(
            modifier = Modifier
                .zIndex(62f)
                .offset {
                    IntOffset(
                        (browserDragRootOffset.x - 90f).roundToInt(),
                        (browserDragRootOffset.y - 76f).roundToInt()
                    )
                }
                .clip(RoundedCornerShape(8.dp))
                .background(visuals.bgPopup.copy(alpha = 0.96f))
                .border(1.5.dp, accent, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 7.dp)
                .testTag("browser_drag_ghost")
        ) {
            Text(
                text = badgeText,
                fontFamily = visuals.bodyFont,
                color = visuals.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1
            )
        }
    }

    // Pattern-to-Pad Drop Consolidation Dark Glass Popup ("RAW" vs "WITH FX")
    patternConsolidatePrompt?.let { prompt ->
        DarkGlassPopupDialog(
            title = "Consolidar \"P${prompt.sourceSlotIndex + 1}\" no ${padSymbolLabel(prompt.targetPadIndex)}",
            subtitle = "Renderizar pattern offline direto para o Pad",
            accentColor = visuals.accentPrimary,
            testTag = "pat_consolidate_popup",
            onDismiss = { patternConsolidatePrompt = null }
        ) {
            DarkGlassActionRow(
                label = "RAW (sem efeitos)",
                icon = Icons.Default.MusicNote,
                tint = visuals.statusWarning,
                testTag = "pat_consolidate_raw",
                onClick = {
                    patternConsolidatePrompt = null
                    renderPatternAction(
                        prompt.sourceSlotIndex,
                        ConsolidationMode.RAW,
                        RenderDestination.Pad(prompt.targetPadIndex)
                    )
                }
            )
            DarkGlassActionRow(
                label = "MIX / EDIT (com efeitos)",
                icon = Icons.Default.Tune,
                tint = visuals.statusPositive,
                testTag = "pat_consolidate_fx",
                onClick = {
                    patternConsolidatePrompt = null
                    renderPatternAction(
                        prompt.sourceSlotIndex,
                        ConsolidationMode.WITH_FX,
                        RenderDestination.Pad(prompt.targetPadIndex)
                    )
                }
            )
        }
    }

    // Smart BPM Fit Dialog for Acapellas / Vocals / Audio dropped onto Timeline
    pendingSmartBpmFit?.let { pending ->
        SmartBpmFitDialog(
            pending = pending,
            projectBpm = projectBpm,
            onFitClipToProject = { chosenSourceBpm ->
                val trk = timelineTracks.firstOrNull { it.trackIndex == pending.trackIndex }
                if (trk != null) {
                    NativeEngine.setTimelineTrackParam(trk.trackIndex, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, chosenSourceBpm)
                    NativeEngine.setTimelineTrackParam(trk.trackIndex, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                    NativeEngine.setTimelineTrackParam(trk.trackIndex, NativeEngine.TIMELINE_PARAM_LENGTH_BEATS, 0f)
                    timelineTracks = timelineTracks.map {
                        if (it.trackIndex == trk.trackIndex) {
                            it.copy(sourceBpm = chosenSourceBpm, stretchEnabled = true, lengthBeats = 0f)
                        } else it
                    }
                    triggerAutoSave()
                    Toast.makeText(context, "${trk.name} encaixada em %.1f BPM!".format(projectBpm), Toast.LENGTH_SHORT).show()
                }
                pendingSmartBpmFit = null
            },
            onSetProjectToClip = { chosenBpm ->
                val trk = timelineTracks.firstOrNull { it.trackIndex == pending.trackIndex }
                projectBpm = chosenBpm
                NativeEngine.setBpm(chosenBpm)
                masterCaptureSession.updateBpm(chosenBpm)
                if (trk != null) {
                    NativeEngine.setTimelineTrackParam(trk.trackIndex, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, chosenBpm)
                    NativeEngine.setTimelineTrackParam(trk.trackIndex, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                    NativeEngine.setTimelineTrackParam(trk.trackIndex, NativeEngine.TIMELINE_PARAM_LENGTH_BEATS, 0f)
                    timelineTracks = timelineTracks.map {
                        if (it.trackIndex == trk.trackIndex) {
                            it.copy(sourceBpm = chosenBpm, stretchEnabled = true, lengthBeats = 0f)
                        } else it
                    }
                }
                triggerAutoSave()
                Toast.makeText(context, "Projeto ajustado para %.1f BPM!".format(chosenBpm), Toast.LENGTH_SHORT).show()
                pendingSmartBpmFit = null
            },
            onKeepRaw = {
                val trk = timelineTracks.firstOrNull { it.trackIndex == pending.trackIndex }
                if (trk != null) {
                    NativeEngine.setTimelineTrackParam(trk.trackIndex, NativeEngine.TIMELINE_PARAM_STRETCH, 0f)
                    timelineTracks = timelineTracks.map {
                        if (it.trackIndex == trk.trackIndex) it.copy(stretchEnabled = false) else it
                    }
                    triggerAutoSave()
                }
                pendingSmartBpmFit = null
            },
            onDismiss = { pendingSmartBpmFit = null }
        )
    }

    // Dual-Destination Auto Clip Creation Selector (Global Timeline vs Pattern-Exclusive)
    pendingAutoClipSpec?.let { spec ->
        AutoClipDestinationDialog(
            spec = spec,
            activePatternIndex = activePatternIndex,
            onCreateGlobalTimeline = {
                pendingAutoClipSpec = null
                val startBeat = ((timelinePlayheadBeat * 4f).roundToInt() / 4f).coerceAtLeast(0f)
                val laneIdx = (4 + (timelineAutomationClips.size % 4)).coerceIn(0, 7)
                val newClip = TimelineAutomationClip(
                    clipId = UUID.randomUUID().toString(),
                    name = spec.label,
                    laneIndex = laneIdx,
                    startBeat = startBeat,
                    lengthBeats = 4.0f,
                    targetType = spec.targetType,
                    targetId = spec.targetId,
                    targetSubId = spec.targetSubId,
                    targetParamId = spec.targetParamId,
                    minValue = spec.minValue,
                    maxValue = spec.maxValue,
                    colorHex = spec.colorHex,
                    patternIndex = null,
                    points = createDefaultAutomationPoints(spec.currentNormalized(), 4.0f)
                )
                val updatedClips = timelineAutomationClips + newClip
                timelineAutomationClips = updatedClips
                TimelineArrangementSync.syncToNative(patternBank, timelinePatternClips, timelineLanes, timelineTracks, updatedClips)
                pendingSelectedAutoClipId = newClip.clipId
                activeBottomTab = 3
                triggerAutoSave()
                Toast.makeText(context, "Auto '${spec.label}' aberta na TIMELINE", Toast.LENGTH_SHORT).show()
            },
            onCreatePatternExclusive = { patIdx ->
                pendingAutoClipSpec = null
                val patLenSteps = patternBank.getOrElse(patIdx) { PatternSlotConfig(patIdx) }.lengthSteps
                val patLenBeats = (patLenSteps / 4f).coerceAtLeast(1f)
                val newClip = TimelineAutomationClip(
                    clipId = UUID.randomUUID().toString(),
                    name = spec.label,
                    laneIndex = 0,
                    startBeat = 0f,
                    lengthBeats = patLenBeats,
                    targetType = spec.targetType,
                    targetId = spec.targetId,
                    targetSubId = spec.targetSubId,
                    targetParamId = spec.targetParamId,
                    minValue = spec.minValue,
                    maxValue = spec.maxValue,
                    colorHex = spec.colorHex,
                    patternIndex = patIdx,
                    points = createDefaultAutomationPoints(spec.currentNormalized(), patLenBeats)
                )
                val updatedClips = timelineAutomationClips + newClip
                timelineAutomationClips = updatedClips
                TimelineArrangementSync.syncToNative(patternBank, timelinePatternClips, timelineLanes, timelineTracks, updatedClips)
                activeBottomTab = 1
                playbackSongMode = false
                triggerAutoSave()
                Toast.makeText(context, "Auto '${spec.label}' vinculada ao PAT ${patIdx + 1}", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { pendingAutoClipSpec = null }
        )
    }

    // Global XYZ Dynamic Pad Popup (launched from any knob/slider long-press menu)
    activeXyzSpec?.let { spec ->
        XyzDynamicPadPopup(
            spec = spec,
            isRecording = seqIsRecording,
            isPlaying = seqIsPlaying,
            onCreateAutoClip = { updatedSpec ->
                pendingAutoClipSpec = updatedSpec
            },
            onDismiss = { activeXyzSpec = null }
        )
    }

    // Project Loading Progress HUD Modal Overlay
    if (isProjectLoading) {
        ProjectRestoreOverlay(
            progress = projectLoadingProgress,
            statusText = projectLoadingText
        )
    }
    } // end Root Box
    } // end LocalAutomationCreator
    } // end PadSamplerTheme
    } // end LocalDensity
}

@Composable
private fun TopBar(
    modifier: Modifier = Modifier,
    isEngineRunning: Boolean,
    isProjectPlaying: Boolean = false,
    isRecording: Boolean = false,
    isMasterRecording: Boolean = false,
    metronomeEnabled: Boolean = false,
    playbackSongMode: Boolean = false,
    showTopTransportPopup: Boolean = false,
    showMrecConfigPopup: Boolean = false,
    masterRecorderConfig: MasterRecorderConfig = MasterRecorderConfig(),
    masterExportFormat: MasterExportFormat = MasterExportFormat.WAV_16,
    bpm: Float = 120f,
    onSetBpm: (Float) -> Unit = {},
    onAdjustBpm: (Float) -> Unit = {},
    onToggleMetronome: () -> Unit = {},
    onTogglePlayMode: () -> Unit = {},
    onShowTopTransportPopup: (Boolean) -> Unit = {},
    onShowMrecConfigPopup: (Boolean) -> Unit = {},
    onUpdateMasterRecorderConfig: (MasterRecorderConfig) -> Unit = {},
    onSelectMasterExportFormat: (MasterExportFormat) -> Unit = {},
    onStartMasterRecWithConfig: (MasterRecorderConfig, MasterExportFormat) -> Unit = { _, _ -> },
    onToggleMasterRec: () -> Unit = {},
    activeVoices: Int,
    latencyMs: Float,
    xrunCount: Int,
    peakLevel: () -> Float,
    routeInfo: AudioRouteInfo,
    layoutEditMode: Boolean = false,
    isFloating: Boolean = false,
    barScale: Float = 1.0f,
    topBarOrder: List<Int> = DEFAULT_TOP_BAR_ORDER,
    topBarOnBottom: Boolean = false,
    onReorderTopBarItem: ((itemId: Int, targetVisualIndex: Int) -> Unit)? = null,
    onSetTopBarOnBottom: ((onBottom: Boolean) -> Unit)? = null,
    onResetTopBar: (() -> Unit)? = null,
    onDetachToFloating: ((dxPx: Float, dyPx: Float, nextScale: Float?, nextWidthFrac: Float?) -> Unit)? = null,
    onDockDragPreview: ((active: Boolean, dyPx: Float) -> Unit)? = null,
    onFreeMoveDrag: ((dxPx: Float, dyPx: Float) -> Unit)? = null,
    onFreeMoveEnd: (() -> Unit)? = null,
    onToggleLayoutEditMode: () -> Unit = {},
    onToggleProjectPlay: () -> Unit = {},
    onPanicStop: () -> Unit = { NativeEngine.stopAll() },
    onToggleRecord: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenRender: () -> Unit = {},
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {}
) {
    val visuals = LocalPadForgeVisuals.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val dockThresholdPx = with(density) { 30.dp.toPx() }
    val popupScope = rememberCoroutineScope()
    var showMoreMenu by remember { mutableStateOf(false) }
    val tapTempoTimes = remember { mutableStateListOf<Long>() }
    var lastTapTempoMs by remember { mutableLongStateOf(0L) }

    // Dismiss any open Pop-Up Window cleanly before switching edit/dock/floating state
    LaunchedEffect(layoutEditMode, isFloating, topBarOnBottom) {
        if (layoutEditMode) {
            showMoreMenu = false
            onShowTopTransportPopup(false)
            onShowMrecConfigPopup(false)
        }
    }

    val orderedIds = remember(topBarOrder) {
        if (topBarOrder.size == DEFAULT_TOP_BAR_ORDER.size && topBarOrder.toSet() == DEFAULT_TOP_BAR_ORDER.toSet()) {
            topBarOrder
        } else {
            DEFAULT_TOP_BAR_ORDER
        }
    }
    val scrollableIds = remember(orderedIds) {
        orderedIds.filter { it != TopBarItemId.MENU.id }
    }
    val itemRects = remember { mutableStateMapOf<Int, Rect>() }
    var draggingItemId by remember { mutableStateOf<Int?>(null) }
    var hoverVisualIdx by remember { mutableStateOf<Int?>(null) }
    var itemDragOffsetX by remember { mutableFloatStateOf(0f) }
    var isDraggingDock by remember { mutableStateOf(false) }
    var dockDragX by remember { mutableFloatStateOf(0f) }
    var dockDragY by remember { mutableFloatStateOf(0f) }
    val scrollState = rememberScrollState()
    val corner = visuals.cornerRadiusDp.coerceAtLeast(3.dp)

    Surface(
        modifier = modifier
            .zIndex(if (isDraggingDock || draggingItemId != null) 45f else 1f)
            .graphicsLayer {
                if (!isFloating) {
                    translationX = dockDragX
                    translationY = dockDragY
                }
                shadowElevation = if (isDraggingDock) 18f else 0f
            }
            // Pinch 2 fingers anywhere on docked TopBar in Edit Mode to detach & shrink into a free-floating pill
            .then(
                if (layoutEditMode && !isFloating && onDetachToFloating != null) {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            var detached = false
                            var liveS = 1.0f
                            while (true) {
                                val evt = awaitPointerEvent(PointerEventPass.Initial)
                                val pressed = evt.changes.count { it.pressed }
                                if (pressed >= 2) {
                                    val zoom = evt.calculateZoom()
                                    if (kotlin.math.abs(zoom - 1f) > 0.01f) {
                                        liveS = (liveS * zoom).coerceIn(MIN_TOP_BAR_SCALE, MAX_TOP_BAR_SCALE)
                                        evt.changes.forEach { it.consume() }
                                        detached = true
                                    }
                                } else if (pressed == 0) {
                                    if (detached) {
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        onDetachToFloating(0f, 0f, liveS, (0.85f * liveS).coerceIn(MIN_TOP_BAR_WIDTH_FRAC, MAX_TOP_BAR_WIDTH_FRAC))
                                    }
                                    break
                                }
                            }
                        }
                    }
                } else Modifier
            )
            .clip(RoundedCornerShape(visuals.cornerRadiusDp))
            .border(
                width = if (layoutEditMode) 1.8.dp else 1.dp,
                color = when {
                    isDraggingDock -> visuals.accentPrimary
                    layoutEditMode -> visuals.accentSecondary
                    else -> visuals.borderColor
                },
                shape = RoundedCornerShape(visuals.cornerRadiusDp)
            )
            .testTag("top_bar"),
        color = visuals.bgTopBar
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val barWidth = maxWidth
            val isUltraNarrow = barWidth < 350.dp
            val isNarrow = barWidth < 395.dp
            val showVuMeter = barWidth >= 420.dp
            val visibleScrollableIds = remember(scrollableIds, showVuMeter) {
                scrollableIds.filter { showVuMeter || it != TopBarItemId.BRAND.id }
            }
            val onPlayAccent = if (visuals.accentPrimary.luminance() > 0.55f) Color(0xFF101216) else Color.White

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Permanently pinned ⋮ menu button — never scrolls, drags, or shifts with the bar contents
                Box(
                    modifier = Modifier
                        .zIndex(50f)
                        .testTag("top_bar_fixed_menu_slot"),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = { if (!layoutEditMode) showMoreMenu = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("top_bar_more_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Menu de Layout e Temas",
                            tint = if (layoutEditMode) visuals.accentPrimary else visuals.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                        containerColor = visuals.bgPanel,
                        shape = RoundedCornerShape(8.dp),
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                        border = BorderStroke(1.dp, visuals.borderColor)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (layoutEditMode) "Done editing layout" else "Edit Layout",
                                    fontFamily = visuals.bodyFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (layoutEditMode) visuals.accentPrimary else visuals.textPrimary
                                )
                            },
                            modifier = Modifier.testTag("menu_edit_layout"),
                            onClick = {
                                showMoreMenu = false
                                popupScope.launch {
                                    withFrameNanos {}
                                    withFrameNanos {}
                                    onToggleLayoutEditMode()
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Settings & Themes",
                                    fontFamily = visuals.bodyFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = visuals.accentPrimary
                                )
                            },
                            modifier = Modifier.testTag("menu_settings"),
                            onClick = {
                                showMoreMenu = false
                                popupScope.launch {
                                    withFrameNanos {}
                                    withFrameNanos {}
                                    onOpenSettings()
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Render / Export Audio",
                                    fontFamily = visuals.bodyFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = visuals.accentSecondary
                                )
                            },
                            modifier = Modifier.testTag("menu_render_export"),
                            onClick = {
                                showMoreMenu = false
                                popupScope.launch {
                                    withFrameNanos {}
                                    withFrameNanos {}
                                    onOpenRender()
                                }
                            }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight(0.62f)
                        .background(visuals.borderColor.copy(alpha = 0.65f))
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .horizontalScroll(scrollState, enabled = draggingItemId == null && !isDraggingDock)
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                if (layoutEditMode) {
                    // Free 2D drag handle: drag ANYWHERE on screen (detaches if docked), double-tap to reset to top full-width
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(corner))
                            .background(if (isDraggingDock) visuals.accentPrimary else visuals.bgSurface)
                            .border(
                                1.dp,
                                if (isDraggingDock) visuals.accentPrimary else visuals.accentSecondary,
                                RoundedCornerShape(corner)
                            )
                            .pointerInput(isFloating) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        onResetTopBar?.invoke()
                                    }
                                )
                            }
                            .pointerInput(isFloating, topBarOnBottom) {
                                detectDragGestures(
                                    onDragStart = {
                                        isDraggingDock = true
                                        dockDragX = 0f
                                        dockDragY = 0f
                                        if (!isFloating) onDockDragPreview?.invoke(true, 0f)
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    },
                                    onDragCancel = {
                                        isDraggingDock = false
                                        dockDragX = 0f
                                        dockDragY = 0f
                                        if (isFloating) onFreeMoveEnd?.invoke() else onDockDragPreview?.invoke(false, 0f)
                                    },
                                    onDragEnd = {
                                        val finalDx = dockDragX
                                        val finalDy = dockDragY
                                        isDraggingDock = false
                                        dockDragX = 0f
                                        dockDragY = 0f
                                        if (!isFloating) onDockDragPreview?.invoke(false, 0f)
                                        if (isFloating) {
                                            onFreeMoveEnd?.invoke()
                                        } else if (kotlin.math.hypot(finalDx.toDouble(), finalDy.toDouble()) >= dockThresholdPx) {
                                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                            onDetachToFloating?.invoke(finalDx, finalDy, null, null)
                                        }
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        if (isFloating) {
                                            onFreeMoveDrag?.invoke(dragAmount.x, dragAmount.y)
                                        } else {
                                            dockDragX += dragAmount.x
                                            dockDragY += dragAmount.y
                                            onDockDragPreview?.invoke(true, dockDragY)
                                        }
                                    }
                                )
                            }
                            .padding(horizontal = 4.dp)
                            .testTag("top_bar_dock_handle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DragHandle,
                                contentDescription = "Drag anywhere to move bar, double tap to reset to top",
                                tint = if (isDraggingDock) visuals.onAccentPrimary else visuals.accentPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "✥",
                                fontFamily = visuals.bodyFont,
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp,
                                color = if (isDraggingDock) visuals.onAccentPrimary else visuals.accentPrimary
                            )
                        }
                    }
                }

                visibleScrollableIds.forEachIndexed { visualIdx, itemId ->
                    val isDragged = draggingItemId == itemId
                    val isDropTarget = draggingItemId != null && hoverVisualIdx == visualIdx && !isDragged
                    Box(
                        modifier = Modifier
                            .zIndex(if (isDragged) 20f else 1f)
                            .onGloballyPositioned { coords ->
                                itemRects[itemId] = coords.boundsInRoot()
                            }
                            .graphicsLayer {
                                if (isDragged) {
                                    translationX = itemDragOffsetX
                                    scaleX = 1.08f
                                    scaleY = 1.08f
                                    alpha = 0.85f
                                }
                            }
                            .then(
                                if (layoutEditMode) {
                                    Modifier
                                        .clip(RoundedCornerShape(corner))
                                        .background(
                                            when {
                                                isDropTarget -> visuals.accentPrimary.copy(alpha = 0.28f)
                                                isDragged -> visuals.accentSecondary.copy(alpha = 0.22f)
                                                else -> Color.Transparent
                                            }
                                        )
                                        .border(
                                            width = if (isDragged || isDropTarget) 1.8.dp else 1.dp,
                                            color = when {
                                                isDropTarget -> visuals.accentPrimary
                                                isDragged -> visuals.accentPrimary
                                                else -> visuals.accentSecondary.copy(alpha = 0.65f)
                                            },
                                            shape = RoundedCornerShape(corner)
                                        )
                                } else {
                                    Modifier
                                }
                            )
                            .testTag("top_bar_slot_$itemId"),
                        contentAlignment = Alignment.Center
                    ) {
                        when (TopBarItemId.fromId(itemId)) {
                            TopBarItemId.MENU -> Unit

                            TopBarItemId.BRAND -> {
                                if (showVuMeter) {
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 4.dp)
                                            .width(42.dp)
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(visuals.bgSurface)
                                            .border(1.dp, visuals.borderColor, RoundedCornerShape(2.dp))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    scaleX = peakLevel().coerceIn(0f, 1f)
                                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                                }
                                                .background(
                                                    if (peakLevel() > 0.92f) visuals.accentRecord
                                                    else if (peakLevel() > 0.70f) visuals.statusWarning
                                                    else visuals.statusPositive
                                                )
                                        )
                                    }
                                }
                            }

                            TopBarItemId.UNDO -> {
                                IconButton(
                                    onClick = { if (!layoutEditMode) onUndo() },
                                    enabled = canUndo || layoutEditMode,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("top_bar_undo_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = "Undo",
                                        tint = if (canUndo) visuals.textPrimary else visuals.textSecondary.copy(alpha = 0.35f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            TopBarItemId.REDO -> {
                                IconButton(
                                    onClick = { if (!layoutEditMode) onRedo() },
                                    enabled = canRedo || layoutEditMode,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("top_bar_redo_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Redo,
                                        contentDescription = "Redo",
                                        tint = if (canRedo) visuals.textPrimary else visuals.textSecondary.copy(alpha = 0.35f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            TopBarItemId.PLAY_MODE -> {
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(corner))
                                        .background(if (playbackSongMode) visuals.accentSecondary else visuals.accentPrimary)
                                        .border(1.dp, visuals.textPrimary.copy(alpha = 0.35f), RoundedCornerShape(corner))
                                        .clickable(enabled = !layoutEditMode) { onTogglePlayMode() }
                                        .padding(horizontal = if (isUltraNarrow) 4.dp else 6.dp)
                                        .testTag("top_bar_play_mode_btn"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (playbackSongMode) "SONG" else "PAT",
                                        fontFamily = visuals.bodyFont,
                                        fontWeight = FontWeight.Black,
                                        fontSize = if (isUltraNarrow) 7.sp else 9.sp,
                                        color = if (playbackSongMode) visuals.onAccentSecondary else visuals.onAccentPrimary,
                                        maxLines = 1
                                    )
                                }
                            }

                            TopBarItemId.BPM -> {
                                Box {
                                    Box(
                                        modifier = Modifier
                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .clip(RoundedCornerShape(corner))
                                            .background(if (showTopTransportPopup) visuals.accentPrimary else visuals.bgSurface)
                                            .border(1.dp, if (showTopTransportPopup) visuals.textPrimary else visuals.borderColor, RoundedCornerShape(corner))
                                            .clickable(enabled = !layoutEditMode) { onShowTopTransportPopup(!showTopTransportPopup) }
                                            .padding(horizontal = if (isUltraNarrow) 4.dp else 6.dp)
                                            .testTag("top_bar_bpm_btn"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${bpm.toInt()} BPM",
                                            fontFamily = visuals.bodyFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = if (isUltraNarrow) 8.sp else 9.sp,
                                            color = if (showTopTransportPopup) visuals.onAccentPrimary else visuals.accentPrimary,
                                            maxLines = 1
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = showTopTransportPopup,
                                        onDismissRequest = { onShowTopTransportPopup(false) },
                                        containerColor = visuals.bgPopup,
                                        shape = RoundedCornerShape(8.dp),
                                        tonalElevation = 0.dp,
                                        shadowElevation = 0.dp,
                                        border = BorderStroke(1.dp, visuals.borderColor),
                                        modifier = Modifier
                                            .width(276.dp)
                                            .padding(8.dp)
                                            .testTag("top_transport_popup")
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "TRANSPORT & TEMPO",
                                                    fontFamily = visuals.titleFont,
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 11.sp,
                                                    color = visuals.accentPrimary
                                                )
                                                Text(
                                                    text = "${bpm.toInt()} BPM",
                                                    fontFamily = visuals.bodyFont,
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 14.sp,
                                                    color = visuals.textPrimary
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                listOf(-5f to "-5", -1f to "-1", 1f to "+1", 5f to "+5").forEach { (delta, lbl) ->
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(visuals.bgPanelDeep)
                                                            .border(1.dp, visuals.borderColor, RoundedCornerShape(6.dp))
                                                            .clickable { onAdjustBpm(delta) },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(lbl, fontFamily = visuals.bodyFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = visuals.textPrimary)
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1.1f)
                                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(visuals.accentPrimary.copy(alpha = 0.2f))
                                                        .border(1.dp, visuals.accentPrimary, RoundedCornerShape(6.dp))
                                                        .clickable {
                                                            val now = System.currentTimeMillis()
                                                            if (now - lastTapTempoMs > 2000L) tapTempoTimes.clear()
                                                            lastTapTempoMs = now
                                                            tapTempoTimes.add(now)
                                                            if (tapTempoTimes.size > 4) tapTempoTimes.removeAt(0)
                                                            if (tapTempoTimes.size >= 2) {
                                                                val avg = (1 until tapTempoTimes.size).map { tapTempoTimes[it] - tapTempoTimes[it - 1] }.average()
                                                                if (avg > 0) {
                                                                    onSetBpm(kotlin.math.round((60000.0 / avg).toFloat().coerceIn(40f, 240f)))
                                                                }
                                                            }
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text("TAP", fontFamily = visuals.bodyFont, fontWeight = FontWeight.Black, fontSize = 10.sp, color = visuals.accentPrimary)
                                                }
                                            }
                                            Slider(
                                                value = bpm.coerceIn(40f, 240f),
                                                onValueChange = { onSetBpm(it) },
                                                valueRange = 40f..240f,
                                                colors = SliderDefaults.colors(
                                                    thumbColor = visuals.accentPrimary,
                                                    activeTrackColor = visuals.accentPrimary,
                                                    inactiveTrackColor = visuals.bgPanelDeep
                                                )
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .sizeIn(minHeight = 48.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (isProjectPlaying) visuals.accentPrimary else visuals.bgPanelDeep)
                                                        .border(1.dp, visuals.accentPrimary, RoundedCornerShape(6.dp))
                                                        .clickable { onToggleProjectPlay() },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = if (isProjectPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                                        contentDescription = if (isProjectPlaying) "Stop" else "Play",
                                                        tint = if (isProjectPlaying) visuals.onAccentPrimary else visuals.accentPrimary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .sizeIn(minHeight = 48.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (isRecording) visuals.accentRecord else visuals.bgPanelDeep)
                                                        .border(1.dp, visuals.accentRecord, RoundedCornerShape(6.dp))
                                                        .clickable { onToggleRecord() },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "REC",
                                                        fontFamily = visuals.bodyFont,
                                                        fontWeight = FontWeight.Black,
                                                        fontSize = 10.sp,
                                                        color = if (isRecording) Color.White else visuals.accentRecord
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .sizeIn(minHeight = 48.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (playbackSongMode) visuals.accentSecondary else visuals.accentPrimary)
                                                        .clickable { onTogglePlayMode() },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = if (playbackSongMode) "SONG" else "PAT",
                                                        fontFamily = visuals.bodyFont,
                                                        fontWeight = FontWeight.Black,
                                                        fontSize = 10.sp,
                                                        color = if (playbackSongMode) visuals.onAccentSecondary else visuals.onAccentPrimary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            TopBarItemId.MREC -> {
                                Box {
                                    Box(
                                        modifier = Modifier
                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .clip(RoundedCornerShape(corner))
                                            .background(if (isMasterRecording) visuals.accentRecord else visuals.bgSurface)
                                            .border(
                                                1.dp,
                                                if (isMasterRecording) Color.White else visuals.accentRecord.copy(alpha = 0.75f),
                                                RoundedCornerShape(corner)
                                            )
                                            .semantics {
                                                role = Role.Button
                                                onClick(
                                                    label = if (isMasterRecording) "Stop master recording" else "Start master recording",
                                                    action = {
                                                        if (!layoutEditMode) onToggleMasterRec()
                                                        true
                                                    }
                                                )
                                            }
                                            .pointerInput(isMasterRecording, layoutEditMode) {
                                                if (layoutEditMode) return@pointerInput
                                                detectTapGestures(
                                                    onTap = { onToggleMasterRec() },
                                                    onDoubleTap = { onShowMrecConfigPopup(true) }
                                                )
                                            }
                                            .padding(horizontal = if (isUltraNarrow) 4.dp else 6.dp)
                                            .testTag("top_bar_mrec_btn"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (isMasterRecording) "STOP" else "M-REC",
                                            fontFamily = visuals.bodyFont,
                                            fontWeight = FontWeight.Black,
                                            fontSize = if (isUltraNarrow) 7.sp else 8.sp,
                                            color = if (isMasterRecording) Color.White else visuals.accentRecord,
                                            maxLines = 1
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = showMrecConfigPopup,
                                        onDismissRequest = { onShowMrecConfigPopup(false) },
                                        containerColor = visuals.bgPopup,
                                        shape = RoundedCornerShape(8.dp),
                                        tonalElevation = 0.dp,
                                        shadowElevation = 0.dp,
                                        border = BorderStroke(1.dp, visuals.borderColor),
                                        modifier = Modifier
                                            .width(270.dp)
                                            .padding(8.dp)
                                            .testTag("master_rec_config_popup")
                                    ) {
                                        var localCfg by remember(masterRecorderConfig) { mutableStateOf(masterRecorderConfig) }
                                        var localFmt by remember(masterExportFormat) { mutableStateOf(masterExportFormat) }
                                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text(
                                                text = "M-REC CONFIG (2x TAP)",
                                                fontFamily = visuals.titleFont,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 11.sp,
                                                color = visuals.accentRecord
                                            )
                                            listOf(
                                                Triple("MASTER BUS ÁUDIO", localCfg.recordMasterBus) { v: Boolean -> localCfg = localCfg.copy(recordMasterBus = v) },
                                                Triple("PAD TRIGGERS", localCfg.recordPadTriggers) { v: Boolean -> localCfg = localCfg.copy(recordPadTriggers = v) },
                                                Triple("EVENTOS MIDI", localCfg.recordMidiEvents) { v: Boolean -> localCfg = localCfg.copy(recordMidiEvents = v) },
                                                Triple("AUTO LANES", localCfg.recordAutomationLanes) { v: Boolean -> localCfg = localCfg.copy(recordAutomationLanes = v) },
                                                Triple("AUTO-QUANTIZAR", localCfg.autoQuantizeEvents) { v: Boolean -> localCfg = localCfg.copy(autoQuantizeEvents = v) }
                                            ).forEach { (label, checked, setter) ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .sizeIn(minHeight = 40.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(visuals.bgPanelDeep)
                                                        .clickable {
                                                            setter(!checked)
                                                            onUpdateMasterRecorderConfig(localCfg)
                                                        }
                                                        .padding(horizontal = 8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(label, fontFamily = visuals.bodyFont, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = visuals.textPrimary)
                                                    Switch(
                                                        checked = checked,
                                                        onCheckedChange = {
                                                            setter(it)
                                                            onUpdateMasterRecorderConfig(localCfg)
                                                        }
                                                    )
                                                }
                                            }
                                            var recQuantMode by remember { mutableIntStateOf(NativeEngine.getRecQuantizeMode()) }
                                            Text(
                                                text = "GRID DE GRAVAÇÃO",
                                                fontFamily = visuals.titleFont,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp,
                                                color = visuals.textSecondary
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                listOf(
                                                    NativeEngine.REC_QUANT_FREE to "FREE",
                                                    NativeEngine.REC_QUANT_1_16 to "1/16",
                                                    NativeEngine.REC_QUANT_1_32 to "1/32"
                                                ).forEach { (qMode, qLabel) ->
                                                    val selected = recQuantMode == qMode
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp)
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(if (selected) visuals.accentPrimary else visuals.bgPanelDeep)
                                                            .border(
                                                                1.dp,
                                                                if (selected) visuals.accentPrimary else visuals.borderColor,
                                                                RoundedCornerShape(6.dp)
                                                            )
                                                            .clickable {
                                                                recQuantMode = qMode
                                                                NativeEngine.setRecQuantizeMode(qMode)
                                                                localCfg = localCfg.copy(autoQuantizeEvents = (qMode != NativeEngine.REC_QUANT_FREE))
                                                                onUpdateMasterRecorderConfig(localCfg)
                                                            }
                                                            .testTag("rec_quant_chip_$qMode"),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = qLabel,
                                                            fontFamily = visuals.titleFont,
                                                            fontWeight = FontWeight.Black,
                                                            fontSize = 10.sp,
                                                            color = if (selected) visuals.onAccentPrimary else visuals.textSecondary
                                                        )
                                                    }
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                listOf(
                                                    MasterExportFormat.WAV_16,
                                                    MasterExportFormat.WAV_24,
                                                    MasterExportFormat.WAV_32F,
                                                    MasterExportFormat.MP3_320
                                                ).forEach { f ->
                                                    val sel = localFmt == f
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .sizeIn(minHeight = 40.dp)
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(if (sel) visuals.accentPrimary else visuals.bgPanelDeep)
                                                            .border(1.dp, if (sel) visuals.textPrimary else visuals.borderColor, RoundedCornerShape(4.dp))
                                                            .clickable {
                                                                localFmt = f
                                                                onSelectMasterExportFormat(f)
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(f.label, fontFamily = visuals.bodyFont, fontWeight = FontWeight.Bold, fontSize = 8.sp, color = if (sel) visuals.onAccentPrimary else visuals.textPrimary)
                                                    }
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .sizeIn(minHeight = 44.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(visuals.accentRecord)
                                                    .clickable {
                                                        val cfgSnapshot = localCfg
                                                        val fmtSnapshot = localFmt
                                                        onShowMrecConfigPopup(false)
                                                        popupScope.launch {
                                                            withFrameNanos {}
                                                            withFrameNanos {}
                                                            onStartMasterRecWithConfig(cfgSnapshot, fmtSnapshot)
                                                        }
                                                    }
                                                    .testTag("master_rec_popup_start_btn"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("INICIAR GRAVAÇÃO", fontFamily = visuals.bodyFont, fontWeight = FontWeight.Black, fontSize = 10.sp, color = Color.White)
                                            }
                                        }
                                    }
                                }
                            }

                            TopBarItemId.REC -> {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(visuals.cornerRadiusDp))
                                        .clickable(enabled = !layoutEditMode) { onToggleRecord() }
                                        .testTag("top_bar_rec_btn"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(RoundedCornerShape(visuals.cornerRadiusDp))
                                            .background(if (isRecording) visuals.accentRecord else visuals.bgSurface)
                                            .border(
                                                1.dp,
                                                if (isRecording) Color.White else visuals.accentRecord.copy(alpha = 0.75f),
                                                RoundedCornerShape(visuals.cornerRadiusDp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isRecording) Color.White else visuals.accentRecord)
                                        )
                                    }
                                }
                            }

                            TopBarItemId.PLAY -> {
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(visuals.cornerRadiusDp))
                                        .clickable(enabled = !layoutEditMode) { onToggleProjectPlay() }
                                        .testTag("top_bar_play_btn"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(visuals.cornerRadiusDp))
                                            .background(if (isProjectPlaying) visuals.accentPrimary else visuals.bgSurface)
                                            .border(
                                                1.dp,
                                                if (isProjectPlaying) visuals.accentPrimary else visuals.borderColor,
                                                RoundedCornerShape(visuals.cornerRadiusDp)
                                            )
                                            .padding(horizontal = if (isNarrow) 8.dp else 10.dp, vertical = 6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isProjectPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                                contentDescription = if (isProjectPlaying) "Stop Project" else "Play Project",
                                                tint = if (isProjectPlaying) onPlayAccent else visuals.accentPrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            if (!isUltraNarrow) {
                                                Text(
                                                    text = if (isProjectPlaying) "STOP" else "PLAY",
                                                    fontFamily = visuals.bodyFont,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 9.sp,
                                                    color = if (isProjectPlaying) onPlayAccent else visuals.textPrimary,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            TopBarItemId.STOP -> {
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(visuals.cornerRadiusDp))
                                        .clickable(enabled = !layoutEditMode) { onPanicStop() }
                                        .testTag("top_bar_stop_all_btn"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(visuals.cornerRadiusDp))
                                            .background(visuals.bgSurface)
                                            .border(1.dp, visuals.accentRecord.copy(alpha = 0.8f), RoundedCornerShape(visuals.cornerRadiusDp))
                                            .padding(horizontal = if (isUltraNarrow) 6.dp else 8.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Stop,
                                            contentDescription = "Stop All Audio Immediately",
                                            tint = visuals.accentRecord,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            TopBarItemId.SETTINGS -> {
                                IconButton(
                                    onClick = { if (!layoutEditMode) onOpenSettings() },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("settings_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = "Settings, Project, Panic and Audio Engine",
                                        tint = visuals.accentPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            null -> Unit
                        }

                        // In Layout Edit Mode, dragging ANY item horizontally reorders it inside the bar,
                        // OR dragging vertically detaches / moves the entire bar freely anywhere on screen!
                        if (layoutEditMode) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .pointerInput(itemId, orderedIds, isFloating, topBarOnBottom) {
                                        var totalDx = 0f
                                        var totalDy = 0f
                                        var freeMoveMode = false
                                        detectDragGestures(
                                            onDragStart = {
                                                draggingItemId = itemId
                                                hoverVisualIdx = visualIdx
                                                itemDragOffsetX = 0f
                                                totalDx = 0f
                                                totalDy = 0f
                                                freeMoveMode = false
                                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                            },
                                            onDragCancel = {
                                                draggingItemId = null
                                                hoverVisualIdx = null
                                                itemDragOffsetX = 0f
                                                isDraggingDock = false
                                                dockDragX = 0f
                                                dockDragY = 0f
                                                if (freeMoveMode && isFloating) onFreeMoveEnd?.invoke()
                                                else if (freeMoveMode) onDockDragPreview?.invoke(false, 0f)
                                            },
                                            onDragEnd = {
                                                val src = draggingItemId
                                                val dst = hoverVisualIdx
                                                val wasFree = freeMoveMode
                                                val finalDx = totalDx
                                                val finalDy = totalDy
                                                draggingItemId = null
                                                hoverVisualIdx = null
                                                itemDragOffsetX = 0f
                                                isDraggingDock = false
                                                dockDragX = 0f
                                                dockDragY = 0f
                                                if (wasFree && !isFloating) onDockDragPreview?.invoke(false, 0f)
                                                if (wasFree) {
                                                    if (isFloating) {
                                                        onFreeMoveEnd?.invoke()
                                                    } else {
                                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                        onDetachToFloating?.invoke(finalDx, finalDy, null, null)
                                                    }
                                                } else if (src != null && dst != null && dst != visualIdx) {
                                                    val targetId = scrollableIds.getOrNull(dst)
                                                    val mappedOrderIdx = if (targetId != null) orderedIds.indexOf(targetId).coerceAtLeast(0) else dst
                                                    onReorderTopBarItem?.invoke(src, mappedOrderIdx)
                                                }
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                totalDx += dragAmount.x
                                                totalDy += dragAmount.y
                                                if (!freeMoveMode && kotlin.math.abs(totalDy) >= dockThresholdPx && kotlin.math.abs(totalDy) > kotlin.math.abs(totalDx) * 1.1f) {
                                                    freeMoveMode = true
                                                    isDraggingDock = true
                                                }
                                                if (freeMoveMode) {
                                                    itemDragOffsetX = 0f
                                                    if (isFloating) {
                                                        onFreeMoveDrag?.invoke(dragAmount.x, dragAmount.y)
                                                    } else {
                                                        dockDragX = totalDx
                                                        dockDragY = totalDy
                                                        onDockDragPreview?.invoke(true, totalDy)
                                                    }
                                                } else {
                                                    itemDragOffsetX = totalDx
                                                    val myRect = itemRects[itemId] ?: return@detectDragGestures
                                                    val rootX = myRect.center.x + totalDx
                                                    val nearest = scrollableIds.indices.minByOrNull { vi ->
                                                        val r = itemRects[scrollableIds[vi]]
                                                        if (r == null) Float.MAX_VALUE else kotlin.math.abs(r.center.x - rootX)
                                                    }
                                                    if (nearest != null) {
                                                        hoverVisualIdx = nearest
                                                    }
                                                }
                                            }
                                        )
                                    }
                                    .testTag("top_bar_drag_overlay_$itemId")
                            )
                        }
                    }
                }
                }
            }

            if (isDraggingDock && !isFloating) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(999.dp))
                        .background(visuals.accentPrimary)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "✥ SOLTE ONDE QUISER",
                        fontFamily = visuals.titleFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 9.sp,
                        color = visuals.onAccentPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun BluetoothLatencyWarningBanner(deviceName: String) {
    val visuals = LocalPadForgeVisuals.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(visuals.statusWarning.copy(alpha = 0.16f))
            .border(1.dp, visuals.statusWarning, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("bluetooth_latency_warning"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Bluetooth,
            contentDescription = "Bluetooth latency warning",
            tint = visuals.statusWarning,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "BT ($deviceName) adds 100+ ms latency — wired headphones recommended",
            fontFamily = visuals.bodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            color = visuals.statusWarning,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = visuals.statusWarning,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun KoalaModeTabBar(
    activeTab: Int,
    tabOrder: List<Int> = DEFAULT_TAB_ORDER,
    isEditMode: Boolean = false,
    highlightedTab: Int? = null,
    onTabBoundsChanged: ((Int, Rect) -> Unit)? = null,
    onReorderTab: ((tabId: Int, targetVisualIndex: Int) -> Unit)? = null,
    onSelectTab: (Int) -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val tabRects = remember { mutableStateMapOf<Int, Rect>() }
    var draggingTabId by remember { mutableStateOf<Int?>(null) }
    var hoverVisualIdx by remember { mutableStateOf<Int?>(null) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(visuals.cornerRadiusDp))
            .background(visuals.bgPrimary)
            .border(
                if (isEditMode) 1.5.dp else 1.dp,
                if (isEditMode) visuals.accentSecondary else visuals.borderColor,
                RoundedCornerShape(visuals.cornerRadiusDp)
            )
            .padding(horizontal = 2.dp)
    ) {
        val compactTabs = maxWidth < 380.dp
        val needScroll = maxWidth < 296.dp
        val labelsById = if (compactTabs) {
            mapOf(
                0 to "SMPL",
                1 to "SEQ",
                2 to "MIX",
                3 to "TIME",
                4 to "FILE",
                5 to "DAW"
            )
        } else {
            mapOf(
                0 to "SAMPLE",
                1 to "SEQUENCE",
                2 to "MIXER",
                3 to "TIMELINE",
                4 to "BROWSER",
                5 to "MIXDOWN"
            )
        }
        val orderedIds = remember(tabOrder) {
            if (tabOrder.size == DEFAULT_TAB_ORDER.size && tabOrder.toSet() == DEFAULT_TAB_ORDER.toSet()) {
                tabOrder
            } else {
                DEFAULT_TAB_ORDER
            }
        }
        Row(
            modifier = if (needScroll) {
                Modifier
                    .fillMaxHeight()
                    .horizontalScroll(rememberScrollState())
            } else {
                Modifier.fillMaxSize()
            },
            horizontalArrangement = Arrangement.spacedBy(1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            orderedIds.forEachIndexed { visualIdx, idx ->
                val label = labelsById[idx] ?: "TAB"
                val selected = idx == activeTab
                val isDropHovered = idx == highlightedTab || (draggingTabId != null && hoverVisualIdx == visualIdx)
                val isDragged = draggingTabId == idx
                val tag = when (idx) {
                    0 -> "tab_sample_mode"
                    1 -> "tab_sequencer"
                    2 -> "tab_mixer_mode"
                    3 -> "tab_timeline"
                    4 -> "tab_browser"
                    else -> "tab_mixdown"
                }
                Box(
                    modifier = (if (needScroll) Modifier.width(49.dp) else Modifier.weight(1f))
                        .fillMaxHeight()
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .graphicsLayer {
                            alpha = if (isDragged) 0.65f else 1.0f
                            scaleX = if (isDragged) 1.06f else 1.0f
                            scaleY = if (isDragged) 1.06f else 1.0f
                        }
                        .onGloballyPositioned { coords ->
                            val rect = coords.boundsInRoot()
                            tabRects[idx] = rect
                            onTabBoundsChanged?.invoke(idx, rect)
                        }
                        .pointerInput(idx, orderedIds, isEditMode, onReorderTab != null) {
                            if (onReorderTab == null) return@pointerInput
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingTabId = idx
                                    hoverVisualIdx = visualIdx
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                },
                                onDragCancel = {
                                    draggingTabId = null
                                    hoverVisualIdx = null
                                },
                                onDragEnd = {
                                    val src = draggingTabId
                                    val dst = hoverVisualIdx
                                    draggingTabId = null
                                    hoverVisualIdx = null
                                    if (src != null && dst != null) {
                                        onReorderTab(src, dst)
                                    }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val myRect = tabRects[idx] ?: return@detectDragGesturesAfterLongPress
                                    val rootX = myRect.left + change.position.x
                                    val nearest = orderedIds.indices.minByOrNull { vi ->
                                        val r = tabRects[orderedIds[vi]]
                                        if (r == null) Float.MAX_VALUE else kotlin.math.abs(r.center.x - rootX)
                                    }
                                    if (nearest != null) {
                                        hoverVisualIdx = nearest
                                    }
                                }
                            )
                        }
                        .clickable { onSelectTab(idx) }
                        .padding(vertical = 3.dp)
                        .testTag(tag),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(visuals.cornerRadiusDp))
                            .background(
                                when {
                                    isDropHovered -> visuals.accentSecondary
                                    selected -> visuals.accentPrimary
                                    else -> visuals.bgPanel
                                }
                            )
                            .border(
                                if (isDropHovered || isEditMode) 1.8.dp else 1.dp,
                                when {
                                    isDropHovered -> Color.White
                                    selected -> visuals.accentPrimary
                                    isEditMode -> visuals.accentSecondary.copy(alpha = 0.65f)
                                    else -> visuals.borderColor
                                },
                                RoundedCornerShape(visuals.cornerRadiusDp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontFamily = visuals.titleFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compactTabs) 8.sp else 9.sp,
                            color = if (selected) Color.White else visuals.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun BottomControlsSection(
    masterVolume: Float,
    onVolumeChange: (Float) -> Unit,
    velocity: Float,
    onVelocityChange: (Float) -> Unit,
    inspectorPad: Int?,
    onOpenInspector: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = visuals.bgPanel,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, visuals.borderColor, RoundedCornerShape(8.dp))
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompactWidth = maxWidth < 400.dp

            if (isCompactWidth) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ParamSlider(
                            paramId = NativeEngine.PARAM_MASTER_GAIN,
                            label = "MASTER",
                            valueRange = 0.0f..1.0f,
                            initial = masterVolume,
                            defaultValue = 0.95f,
                            accentColor = visuals.accentSecondary,
                            onValueChangeFinished = onVolumeChange
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        ParamSlider(
                            paramId = -1,
                            label = "VEL",
                            valueRange = 0.1f..1.0f,
                            initial = velocity,
                            defaultValue = 1.0f,
                            accentColor = visuals.statusPositive,
                            onCustomChange = { NativeEngine.setFixedVelocity(it) },
                            onValueChangeFinished = {
                                NativeEngine.setFixedVelocity(it)
                                onVelocityChange(it)
                            }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onOpenInspector() },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (inspectorPad != null) visuals.accentPrimary.copy(alpha = 0.25f) else visuals.bgSurface)
                                .border(1.dp, if (inspectorPad != null) visuals.accentPrimary else visuals.borderColor, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Inspector",
                                tint = if (inspectorPad != null) visuals.accentPrimary else visuals.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Master Gain ParamSlider (atomic update to C++ engine, parent commit only on finish)
                    Box(modifier = Modifier.weight(1.1f)) {
                        ParamSlider(
                            paramId = NativeEngine.PARAM_MASTER_GAIN,
                            label = "MASTER GAIN",
                            valueRange = 0.0f..1.0f,
                            initial = masterVolume,
                            defaultValue = 0.95f,
                            accentColor = visuals.accentSecondary,
                            onValueChangeFinished = onVolumeChange
                        )
                    }

                    // Touch Velocity ParamSlider (atomic update on drag, Compose state commit only on finish)
                    Box(modifier = Modifier.weight(1.0f)) {
                        ParamSlider(
                            paramId = -1,
                            label = "VELOCITY",
                            valueRange = 0.1f..1.0f,
                            initial = velocity,
                            defaultValue = 1.0f,
                            accentColor = visuals.statusPositive,
                            onCustomChange = { NativeEngine.setFixedVelocity(it) },
                            onValueChangeFinished = {
                                NativeEngine.setFixedVelocity(it)
                                onVelocityChange(it)
                            }
                        )
                    }

                    // Real-time Bitcrush DSP Rotary Knob
                    ParamKnob(
                        paramId = NativeEngine.PARAM_BITCRUSH,
                        label = "CRUSH",
                        valueRange = 0.0f..1.0f,
                        initial = NativeEngine.getParam(NativeEngine.PARAM_BITCRUSH),
                        defaultValue = 0.0f,
                        accentColor = visuals.statusWarning,
                        sizeDp = 38.dp
                    )

                    // Real-time Saturation / Overdrive DSP Rotary Knob
                    ParamKnob(
                        paramId = NativeEngine.PARAM_DRIVE,
                        label = "DRIVE",
                        valueRange = 1.0f..4.0f,
                        initial = NativeEngine.getParam(NativeEngine.PARAM_DRIVE).coerceAtLeast(1.0f),
                        defaultValue = 1.0f,
                        displayFormatter = { "%.1fx".format(it) },
                        accentColor = visuals.accentPrimary,
                        sizeDp = 38.dp
                    )

                    // Quick Inspector Button (>= 48.dp touch target)
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onOpenInspector() },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (inspectorPad != null) visuals.accentPrimary.copy(alpha = 0.25f) else visuals.bgSurface)
                                .border(1.dp, if (inspectorPad != null) visuals.accentPrimary else visuals.borderColor, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Inspector",
                                tint = if (inspectorPad != null) visuals.accentPrimary else visuals.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LandscapeControls(
    masterVolume: Float,
    onVolumeChange: (Float) -> Unit,
    velocity: Float,
    onVelocityChange: (Float) -> Unit,
    cpuLoad: Float,
    sampleRate: Int,
    bufferSize: Int
) {
    val visuals = LocalPadForgeVisuals.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = visuals.bgPanel,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, visuals.borderColor, RoundedCornerShape(8.dp))
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Master Gain ParamSlider
            ParamSlider(
                paramId = NativeEngine.PARAM_MASTER_GAIN,
                label = "MASTER GAIN",
                valueRange = 0.0f..1.0f,
                initial = masterVolume,
                defaultValue = 0.95f,
                accentColor = visuals.accentSecondary,
                onValueChangeFinished = onVolumeChange
            )

            // Touch Velocity ParamSlider (atomic update on drag, Compose state commit only on finish)
            ParamSlider(
                paramId = -1,
                label = "TOUCH VELOCITY",
                valueRange = 0.1f..1.0f,
                initial = velocity,
                defaultValue = 1.0f,
                accentColor = visuals.statusPositive,
                onCustomChange = { NativeEngine.setFixedVelocity(it) },
                onValueChangeFinished = {
                    NativeEngine.setFixedVelocity(it)
                    onVelocityChange(it)
                }
            )

            // DSP Knobs Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ParamKnob(
                    paramId = NativeEngine.PARAM_BITCRUSH,
                    label = "CRUSH",
                    valueRange = 0.0f..1.0f,
                    initial = NativeEngine.getParam(NativeEngine.PARAM_BITCRUSH),
                    defaultValue = 0.0f,
                    accentColor = visuals.statusWarning,
                    sizeDp = 42.dp
                )

                ParamKnob(
                    paramId = NativeEngine.PARAM_DRIVE,
                    label = "DRIVE",
                    valueRange = 1.0f..4.0f,
                    initial = NativeEngine.getParam(NativeEngine.PARAM_DRIVE).coerceAtLeast(1.0f),
                    defaultValue = 1.0f,
                    displayFormatter = { "%.1fx".format(it) },
                    accentColor = visuals.accentPrimary,
                    sizeDp = 42.dp
                )
            }

            // Telemetry Tag
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(visuals.bgSurface)
                    .border(1.dp, visuals.borderColor, RoundedCornerShape(4.dp))
                    .padding(6.dp)
            ) {
                Text(
                    text = "CPU: %.1f%% • %dk • BUF:%d".format(cpuLoad, sampleRate / 1000, bufferSize),
                    fontFamily = visuals.bodyFont,
                    fontSize = 8.sp,
                    color = visuals.statusWarning
                )
            }
        }
    }
}

@Composable
private fun ImportProgressBanner(statusText: String) {
    val visuals = LocalPadForgeVisuals.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(visuals.statusPositive.copy(alpha = 0.2f))
            .border(1.dp, visuals.statusPositive, RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                color = visuals.statusPositive,
                strokeWidth = 2.dp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = statusText,
                fontFamily = visuals.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = visuals.statusPositive
            )
        }
    }
}

@Composable
private fun ContextActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.15f))
            .border(1.dp, accent, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                fontFamily = visuals.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = accent
            )
        }
    }
}

@Composable
private fun PadParamInspector(
    pad: PadUiModel,
    onClose: () -> Unit,
    onOpenWaveEdit: () -> Unit,
    onModeChange: (PadMode) -> Unit,
    onPitchPreview: (Float) -> Unit,
    onPitchCommit: (Float) -> Unit,
    onAttackPreview: (Float) -> Unit,
    onAttackCommit: (Float) -> Unit,
    onReleasePreview: (Float) -> Unit,
    onReleaseCommit: (Float) -> Unit,
    onChokeChange: (Int) -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = visuals.bgPanel,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, visuals.borderColor, RoundedCornerShape(8.dp))
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val inspColor = padBankColor(pad.index / 16)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlayStationGlyph(
                        bank = pad.index / 16,
                        tint = inspColor,
                        glyphSize = 11.dp,
                        strokeWidthDp = 1.6.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "%s // %s".format(padSymbolLabel(pad.index), pad.name),
                        fontFamily = visuals.titleFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = inspColor
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Close",
                        tint = visuals.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Mode Selector (>= 48.dp touch target height)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PadMode.values().forEach { mode ->
                    val isSelected = pad.mode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onModeChange(mode) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(30.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isSelected) visuals.accentSecondary.copy(alpha = 0.25f) else visuals.bgSurface)
                                .border(1.dp, if (isSelected) visuals.accentSecondary else visuals.borderColor, RoundedCornerShape(4.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                fontFamily = visuals.bodyFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.sp,
                                color = if (isSelected) visuals.accentSecondary else visuals.textSecondary
                            )
                        }
                    }
                }
            }

            // Sliders Container
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(visuals.bgPanelElevated)
                    .border(1.dp, visuals.borderColor, RoundedCornerShape(4.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Pitch ParamSlider (atomic C++ on drag, Compose state commit only on finish)
                ParamSlider(
                    paramId = -1,
                    label = "PITCH",
                    valueRange = -24.0f..24.0f,
                    initial = pad.pitchSemitones,
                    defaultValue = 0.0f,
                    steps = 47,
                    displayFormatter = { "%+.0f st".format(it) },
                    accentColor = visuals.statusPositive,
                    onCustomChange = onPitchPreview,
                    onValueChangeFinished = onPitchCommit
                )

                // Attack & Release ParamSliders (atomic C++ on drag, Compose state commit only on finish)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ParamSlider(
                            paramId = -1,
                            label = "ATTACK",
                            valueRange = 2.0f..150.0f,
                            initial = pad.attackMs,
                            defaultValue = 2.0f,
                            displayFormatter = { "%.0f ms".format(it) },
                            accentColor = visuals.accentPrimary,
                            onCustomChange = onAttackPreview,
                            onValueChangeFinished = onAttackCommit
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        ParamSlider(
                            paramId = -1,
                            label = "RELEASE",
                            valueRange = 2.0f..350.0f,
                            initial = pad.releaseMs,
                            defaultValue = 50.0f,
                            displayFormatter = { "%.0f ms".format(it) },
                            accentColor = visuals.statusWarning,
                            onCustomChange = onReleasePreview,
                            onValueChangeFinished = onReleaseCommit
                        )
                    }
                }

                // Choke Group (>= 48.dp touch target)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "CHOKE GROUP:", fontFamily = visuals.bodyFont, fontSize = 7.sp, color = visuals.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(Pair(-1, "OFF"), Pair(1, "GRP 1"), Pair(2, "GRP 2")).forEach { (id, label) ->
                            val isSelected = pad.chokeGroup == id
                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .clickable { onChokeChange(id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(if (isSelected) visuals.accentRecord.copy(alpha = 0.35f) else visuals.bgSurface)
                                        .border(1.dp, if (isSelected) visuals.accentRecord else visuals.borderColor, RoundedCornerShape(3.dp))
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = label,
                                        fontFamily = visuals.bodyFont,
                                        fontSize = 7.sp,
                                        color = if (isSelected) visuals.accentRecord else visuals.textSecondary.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Open Waveform Editor Button (>= 48.dp touch target)
                if (pad.isLoaded) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .sizeIn(minHeight = 48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(visuals.statusPositive.copy(alpha = 0.18f))
                            .border(1.dp, visuals.statusPositive, RoundedCornerShape(4.dp))
                            .clickable { onOpenWaveEdit() }
                            .testTag("open_waveform_editor_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "OPEN WAVEFORM EDITOR / SLICER",
                            fontFamily = visuals.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = visuals.statusPositive
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectRestoreOverlay(
    progress: Float,
    statusText: String
) {
    val visuals = LocalPadForgeVisuals.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(visuals.scrimOverlay)
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = visuals.bgPopup,
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(0.85f)
                .border(1.dp, visuals.statusPositive, RoundedCornerShape(8.dp))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "RESTORING PROJECT...",
                    fontFamily = visuals.titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = visuals.statusPositive
                )

                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = visuals.statusPositive,
                    trackColor = visuals.bgSurface
                )

                Text(
                    text = statusText,
                    fontFamily = visuals.bodyFont,
                    fontSize = 9.sp,
                    color = visuals.textSecondary
                )
            }
        }
    }
}

@Composable
private fun ProjectDialog(
    onDismiss: () -> Unit,
    onSaveNow: () -> Unit,
    onReload: () -> Unit,
    onExportZip: () -> Unit,
    onImportZip: () -> Unit,
    onEmptyProject: () -> Unit,
    onResetDefault: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = visuals.bgPopup,
        title = {
            Text(
                text = "PROJECT & KIT MANAGER",
                fontFamily = visuals.titleFont,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = visuals.accentPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Projects auto-save on close and 2s after edits. Export as a .zip kit to share or archive.",
                    fontFamily = visuals.bodyFont,
                    fontSize = 9.sp,
                    color = visuals.textSecondary
                )

                Spacer(modifier = Modifier.height(4.dp))

                ProjectActionButton(
                    icon = Icons.Default.Save,
                    label = "SAVE PROJECT NOW",
                    accent = visuals.statusPositive,
                    onClick = onSaveNow
                )

                ProjectActionButton(
                    icon = Icons.Default.FileOpen,
                    label = "RELOAD SAVED PROJECT",
                    accent = visuals.accentPrimary,
                    onClick = onReload
                )

                ProjectActionButton(
                    icon = Icons.Default.Download,
                    label = "EXPORT KIT (.ZIP)",
                    accent = visuals.statusWarning,
                    onClick = onExportZip
                )

                ProjectActionButton(
                    icon = Icons.Default.Upload,
                    label = "IMPORT KIT (.ZIP)",
                    accent = visuals.accentSecondary,
                    onClick = onImportZip
                )

                ProjectActionButton(
                    icon = Icons.Default.Clear,
                    label = "EMPTY PROJECT (PROJETO VAZIO)",
                    accent = visuals.accentPrimary,
                    modifier = Modifier.testTag("project_empty_btn"),
                    onClick = onEmptyProject
                )

                ProjectActionButton(
                    icon = Icons.Default.Clear,
                    label = "RESET TO DEFAULT 808 KIT",
                    accent = visuals.accentRecord,
                    onClick = onResetDefault
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Text(
                    text = "CLOSE",
                    fontFamily = visuals.bodyFont,
                    fontWeight = FontWeight.Bold,
                    color = visuals.statusPositive
                )
            }
        }
    )
}

@Composable
private fun ProjectActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.15f))
            .border(1.dp, accent, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                fontFamily = visuals.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = accent
            )
        }
    }
}
