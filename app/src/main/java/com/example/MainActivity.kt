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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Undo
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import android.content.Intent
import androidx.compose.material.icons.filled.Settings
import com.example.audio.AudioDecoder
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
import androidx.compose.ui.input.pointer.PointerEventPass
import com.example.ui.components.KoalaPadDropDialog
import com.example.ui.components.KoalaPadDropPrompt
import com.example.ui.components.LocalAutomationCreator
import com.example.ui.components.LocalAutomationRecorder
import com.example.ui.components.LocalLiveAutomationValues
import com.example.ui.components.evaluateAutomationClipsMap
import com.example.ui.components.MediaBrowserView
import com.example.ui.components.MixerPluginId
import com.example.ui.components.MixerView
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
import com.example.ui.components.StudioMixdownTab
import com.example.ui.components.TimelineView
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
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.KoalaBurgundyBg
import com.example.ui.theme.KoalaCoral
import com.example.ui.theme.KoalaCyan
import com.example.ui.theme.KoalaEmptyPad
import com.example.ui.theme.KoalaPanelWine
import com.example.ui.theme.LocalPadForgeVisuals
import com.example.ui.theme.PadSamplerTheme
import com.example.ui.theme.PastelBlue
import com.example.ui.theme.PastelMint
import com.example.ui.theme.PastelPink
import com.example.ui.theme.PastelYellow
import com.example.ui.theme.RetroBorder
import com.example.ui.theme.RetroDarkBg
import com.example.ui.theme.RetroGlassSurface
import com.example.ui.theme.RetroPanelBg
import com.example.ui.theme.RetroPlayGreen
import com.example.ui.theme.RetroRecordRed
import com.example.ui.theme.RetroTextDisabled
import com.example.ui.theme.RetroTextPrimary
import com.example.ui.theme.RetroTextSecondary
import com.example.ui.theme.ThemePreferencesStore
import com.example.ui.theme.WallpaperStorage
import com.example.ui.theme.Wp8Accent
import com.example.core.AppDispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
    val releaseMs: Float = 50.0f,
    val chokeGroup: Int = -1,
    val mixerChannel: Int = -1,
    val stretchEnabled: Boolean = false,
    val stretchBeats: Float = 16.0f,
    val eq: PadEqConfig = PadEqConfig(),
    val midiKeyboardMode: Boolean = false,
    val rootNote: String = "C",
    val scale: MusicalScale = MusicalScale.PENTATONIC_MINOR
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
                releaseMs == other.releaseMs &&
                chokeGroup == other.chokeGroup &&
                mixerChannel == other.mixerChannel &&
                stretchEnabled == other.stretchEnabled &&
                stretchBeats == other.stretchBeats &&
                eq == other.eq &&
                midiKeyboardMode == other.midiKeyboardMode &&
                rootNote == other.rootNote &&
                scale == other.scale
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
        result = 31 * result + releaseMs.hashCode()
        result = 31 * result + chokeGroup
        result = 31 * result + mixerChannel
        result = 31 * result + stretchEnabled.hashCode()
        result = 31 * result + stretchBeats.hashCode()
        result = 31 * result + eq.hashCode()
        result = 31 * result + midiKeyboardMode.hashCode()
        result = 31 * result + rootNote.hashCode()
        result = 31 * result + scale.hashCode()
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
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showRenderDialog by remember { mutableStateOf(false) }
    var pendingExportFile by remember { mutableStateOf<File?>(null) }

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

    // Koala Media Browser State
    var browserRoots by remember { mutableStateOf(MediaFolderStore.loadAllRoots(context)) }
    var selectedRootId by remember { mutableStateOf(browserRoots.firstOrNull()?.id ?: "builtin_exports") }
    var browserLocalStack by remember { mutableStateOf<List<File>>(emptyList()) }
    var browserSafDocStack by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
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
    var layoutPadsOnTop by remember {
        mutableStateOf(layoutPrefs.getBoolean("pads_on_top", false))
    }

    // Koala Sequencer ("Casinha" 24 Pattern Bank + Piano Roll + Live Telemetry)
    var patternBank by remember { mutableStateOf(PatternBankUtils.emptyPatternBank()) }
    var activePatternIndex by remember { mutableIntStateOf(0) }
    var showPianoRoll by remember { mutableStateOf(false) }
    var seqIsPlaying by remember { mutableStateOf(NativeEngine.isPlaying()) }
    var seqIsRecording by remember { mutableStateOf(NativeEngine.isRecording()) }
    var seqMetronome by remember { mutableStateOf(NativeEngine.isMetronomeEnabled()) }
    var seqPlayheadFloat by remember { mutableFloatStateOf(0f) }
    var lastPatternVersion by remember { mutableIntStateOf(NativeEngine.getPatternVersion()) }
    val seqUndoStack = remember { mutableStateListOf<Pair<Int, List<PatternSlotConfig>>>() }
    val seqRedoStack = remember { mutableStateListOf<Pair<Int, List<PatternSlotConfig>>>() }

    // Master Live Performance Recorder + Pattern Drag-and-Drop / Consolidation State
    var masterRecorderConfig by remember { mutableStateOf(MasterRecorderConfig()) }
    var masterExportFormat by remember { mutableStateOf(MasterExportFormat.WAV_16) }
    var isMasterRecording by remember { mutableStateOf(false) }
    val masterCaptureSession = remember { MasterPerformanceCaptureSession() }
    val masterTempRawFile = remember(context) { File(context.cacheDir, "zampler_master_rec_tmp.f32") }
    var draggingPatternIndex by remember { mutableStateOf<Int?>(null) }
    var patternDragRootOffset by remember { mutableStateOf(Offset.Zero) }
    var dragHighlightedPatternIndex by remember { mutableStateOf<Int?>(null) }
    var dragHighlightedPadIndex by remember { mutableStateOf<Int?>(null) }
    val patternSlotBounds = remember { mutableStateMapOf<Int, Rect>() }
    val padCellBounds = remember { mutableStateMapOf<Int, Rect>() }
    val tabBounds = remember { mutableStateMapOf<Int, Rect>() }
    val browserPadDropBounds = remember { mutableStateMapOf<Int, Rect>() }
    var draggingBrowserEntry by remember { mutableStateOf<BrowserEntry?>(null) }
    var browserDragRootOffset by remember { mutableStateOf(Offset.Zero) }
    var browserDragHoverTab by remember { mutableStateOf<Int?>(null) }
    var browserDragTargetPad by remember { mutableStateOf<Int?>(null) }
    var showBrowserPadDock by remember { mutableStateOf(false) }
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
                scale = p.scale.name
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
                val wf = if (p.isLoaded) FloatArray(36) { 0.8f * (1.0f - (it / 36f)) } else FloatArray(0)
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
                    scale = MusicalScale.fromName(p.scale)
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
                        sampleRate = decoded.sampleRate
                    )
                    val loaded = NativeEngine.loadTimelineClip(
                        trackIdx = slotIdx,
                        byteBuffer = decoded.directBuffer,
                        frames = decoded.frames,
                        sampleRate = decoded.sampleRate
                    )
                    if (loaded) {
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_START_BEAT, startBeat)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, bpmRes.bpm)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_GAIN, 0.90f)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_MUTE, 0f)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                        val trackCfg = TimelineTrackConfig(
                            trackIndex = slotIdx,
                            name = decoded.name,
                            fileName = "timeline_$slotIdx.wav",
                            detectedBpm = bpmRes.bpm,
                            bpmConfidence = bpmRes.confidence,
                            sourceBpm = bpmRes.bpm,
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
                        Toast.makeText(
                            context,
                            "T${slotIdx + 1} loaded • Detected %.1f BPM".format(bpmRes.bpm),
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
            browserLocalStack = emptyList()
            browserSafDocStack = emptyList()
            Toast.makeText(context, "Folder added: ${added.label}", Toast.LENGTH_SHORT).show()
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

    // Auto-start stream on launch (configured with device optimal sampleRate & burst) and restore saved project
    LaunchedEffect(autoStartEngine) {
        if (autoStartEngine && NativeEngine.isAvailable) {
            val (hwRate, hwBurst) = routeMonitor.queryHardwareConfig()
            NativeEngine.setAudioDefaults(hwRate, hwBurst)
            val started = kotlinx.coroutines.withContext(Dispatchers.IO) {
                NativeEngine.start()
            }
            isEngineRunning = started
            if (started) {
                sampleRate = NativeEngine.getSampleRate()
                bufferSize = NativeEngine.getBufferSize()
            }
        }

        if (autoStartEngine && ProjectManager.hasSavedProject(context)) {
            isProjectLoading = true
            val loadRes = ProjectManager.loadProject(
                context = context,
                projectDir = ProjectManager.getDefaultProjectDir(context),
                targetSampleRate = if (sampleRate > 0) sampleRate else 48000,
                onProgress = { prog, text ->
                    projectLoadingProgress = prog
                    projectLoadingText = text
                }
            )
            loadRes.onSuccess { data ->
                applyLoadedProjectData(data)
            }
            isProjectLoading = false
        } else {
            // [4] Primeiro start sem projeto salvo: limpar padrão do motor, limpar pads 0..63, timeline e patterns vazias
            NativeEngine.clearPattern()
            for (i in 0 until NativeEngine.NUM_PADS) {
                NativeEngine.clearPad(i)
                pads[i] = PadUiModel(i, isLoaded = false, name = "EMPTY")
            }
            for (t in 0 until NativeEngine.MAX_TIMELINE_TRACKS) {
                NativeEngine.clearTimelineClip(t)
            }
            timelineTracks = emptyList()
            timelineLanes = defaultTimelineLanes()
            timelinePatternClips = emptyList()
            timelineAutomationClips = emptyList()
            mixerChannels = defaultMixerChannels() + defaultMasterChannel()
            patternBank = PatternBankUtils.emptyPatternBank()
            activePatternIndex = 0
            lastPatternVersion = NativeEngine.getPatternVersion()
        }
    }

    // Sync FL Timeline Arrangement, Automation Clips & Song Mode on dedicated EngineSync thread
    LaunchedEffect(patternBank, timelinePatternClips, timelineAutomationClips, timelineLanes, timelineTracks) {
        val patSnap = patternBank
        val patClipsSnap = timelinePatternClips
        val autoClipsSnap = timelineAutomationClips
        val lanesSnap = timelineLanes
        val tracksSnap = timelineTracks
        val loopOn = timelineLoopEnabled
        val bpmSnap = projectBpm
        withContext(AppDispatchers.EngineSync) {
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
                val endAuto = autoClipsSnap.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f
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
    LaunchedEffect(activeBottomTab) {
        NativeEngine.setTimelineSongMode(activeBottomTab == 3 || activeBottomTab == 5)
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
                    val ok = withContext(Dispatchers.IO) {
                        NativeEngine.consolidatePatternToPad(
                            slotIdx = slotIdx,
                            targetPadIdx = targetPadIdx,
                            includeInsertsAndSends = opts.includeInserts || opts.includeSends,
                            includeMasterFx = opts.includeMasterFx,
                            targetSampleRate = sr
                        )
                    }
                    if (ok) {
                        val peaks = NativeEngine.getWaveformPeaks(targetPadIdx, 48) ?: FloatArray(0)
                        val durSec = (NativeEngine.getPadFrames(targetPadIdx).toFloat() / sr.toFloat()).coerceAtLeast(0.1f)
                        val existing = pads[targetPadIdx] ?: PadUiModel(targetPadIdx)
                        pads[targetPadIdx] = existing.copy(
                            isLoaded = true,
                            name = "P${slotIdx + 1} (${mode.name})",
                            durationSec = durSec,
                            waveform = peaks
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

    val handleStartMasterRec: (MasterRecorderConfig) -> Unit = { cfg ->
        masterRecorderConfig = cfg
        masterCaptureSession.start(cfg, projectBpm)
        isMasterRecording = true
        seqIsRecording = true
        NativeEngine.setRecording(true)
        NativeEngine.startMasterRecording(masterTempRawFile.absolutePath, cfg.recordMasterBus)
        Toast.makeText(context, "M-REC ativo: tocando & capturando Master + Eventos", Toast.LENGTH_SHORT).show()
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

    val handlePatternDragStart: (Int, Offset) -> Unit = { srcIdx, rootOffset ->
        draggingPatternIndex = srcIdx
        patternDragRootOffset = rootOffset
        dragHighlightedPatternIndex = null
        dragHighlightedPadIndex = null
    }

    val handlePatternDragMove: (Int, Offset) -> Unit = { srcIdx, rootOffset ->
        patternDragRootOffset = rootOffset
        val hitPad = padCellBounds.entries.firstOrNull { (_, r) -> r.contains(rootOffset) }?.key
        val hitSlot = if (hitPad == null) {
            patternSlotBounds.entries.firstOrNull { (idx, r) -> idx != srcIdx && r.contains(rootOffset) }?.key
        } else null
        dragHighlightedPadIndex = hitPad
        dragHighlightedPatternIndex = hitSlot
    }

    val handlePatternDragEnd: (Int) -> Unit = { srcIdx ->
        val dstPad = dragHighlightedPadIndex
        val dstSlot = dragHighlightedPatternIndex
        draggingPatternIndex = null
        dragHighlightedPadIndex = null
        dragHighlightedPatternIndex = null
        val target: DropTarget? = when {
            dstPad != null -> DropTarget.Pad(dstPad)
            dstSlot != null && dstSlot != srcIdx -> DropTarget.PatternSlot(dstSlot)
            else -> null
        }
        when (target) {
            is DropTarget.PatternSlot -> {
                val srcSlot = patternBank.getOrNull(srcIdx)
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

    // Refresh Browser Folder Contents when BROWSER tab is opened or folder changes
    suspend fun refreshCurrentBrowserFolder() {
        val root = browserRoots.firstOrNull { it.id == selectedRootId } ?: browserRoots.firstOrNull() ?: return
        isBrowserLoading = true
        val list = if (root.treeUriString != null) {
            val treeUri = Uri.parse(root.treeUriString)
            val docId = browserSafDocStack.lastOrNull()?.first
            MediaFolderStore.listSafTreeFolder(context, treeUri, docId)
        } else {
            val dir = browserLocalStack.lastOrNull() ?: File(root.localPath ?: MediaFolderStore.getExportsDir(context).absolutePath)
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
        coroutineScope.launch {
            val targetRate = if (sampleRate > 0) sampleRate else 48000
            val res = if (entry.localFile != null) AudioDecoder.decodeAudioFile(entry.localFile, targetRate)
            else if (entry.uri != null) AudioDecoder.decodeAudioUri(context, entry.uri, targetRate)
            else Result.failure(Exception("Missing URI"))
            res.onSuccess { dec ->
                if (NativeEngine.loadSample(padIndex, dec.directBuffer, dec.frames, dec.sampleRate)) {
                    pads[padIndex] = (pads[padIndex] ?: PadUiModel(padIndex)).copy(
                        isLoaded = true,
                        name = dec.name,
                        durationSec = dec.durationSec,
                        waveform = dec.waveform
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
                    val bpmRes = SmartBpmAnalyzer.analyze(dec.directBuffer, dec.frames, dec.sampleRate)
                    if (NativeEngine.loadTimelineClip(slotIdx, dec.directBuffer, dec.frames, dec.sampleRate)) {
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_START_BEAT, startBeat)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, bpmRes.bpm)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_GAIN, 0.90f)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_MUTE, 0f)
                        NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                        val trackCfg = TimelineTrackConfig(
                            trackIndex = slotIdx,
                            name = dec.name,
                            fileName = "timeline_$slotIdx.wav",
                            detectedBpm = bpmRes.bpm,
                            bpmConfidence = bpmRes.confidence,
                            sourceBpm = bpmRes.bpm,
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
                        Toast.makeText(context, "Added to Timeline T${slotIdx + 1}", Toast.LENGTH_SHORT).show()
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
        showBrowserPadDock = false
    }

    val handleBrowserAudioDragMove: (Offset) -> Unit = { rootOffset ->
        browserDragRootOffset = rootOffset
        val hitTab = tabBounds.entries.firstOrNull { (_, r) -> r.contains(rootOffset) }?.key
        browserDragHoverTab = hitTab
        if (hitTab == 0) {
            showBrowserPadDock = true
        }
        val hitDockPad = if (showBrowserPadDock) {
            browserPadDropBounds.entries.firstOrNull { (_, r) -> r.contains(rootOffset) }?.key
        } else null
        browserDragTargetPad = hitDockPad
    }

    val clearBrowserAudioDrag: () -> Unit = {
        draggingBrowserEntry = null
        browserDragHoverTab = null
        browserDragTargetPad = null
        showBrowserPadDock = false
        browserPadDropBounds.clear()
    }

    val handleBrowserAudioDragEnd: () -> Unit = {
        val entry = draggingBrowserEntry
        val hoverTab = browserDragHoverTab
        val targetPad = browserDragTargetPad
        clearBrowserAudioDrag()
        if (entry != null) {
            when {
                targetPad != null -> {
                    val absolutePadIdx = activePadBank * 16 + targetPad
                    loadBrowserEntryToPad(entry, absolutePadIdx, true)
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
                val autoClipsSnap = timelineAutomationClips
                val prevPatVer = lastPatternVersion
                val activePatIdxSnap = activePatternIndex
                val doSlowPoll = (slowTick % 8 == 0)
                slowTick++

                val snap = withContext(AppDispatchers.Telemetry) {
                    val curPeak = NativeEngine.getPeakLevel()
                    val nextHold = if (curPeak > lastPeakHold) curPeak else (lastPeakHold * 0.94f).coerceAtLeast(0f)
                    lastPeakHold = nextHold

                    val engPlay = NativeEngine.isPlaying()
                    val engRec = NativeEngine.isRecording()
                    val engMetro = NativeEngine.isMetronomeEnabled()
                    val stepF = if (engPlay) NativeEngine.getPlayheadStepFloat() else -1f
                    val beatNow = if (engPlay || timelinePlayheadBeat != 0f) NativeEngine.getTimelinePlayheadBeat() else 0f
                    val autoMap = if (engPlay && autoClipsSnap.isNotEmpty()) {
                        evaluateAutomationClipsMap(autoClipsSnap, beatNow)
                    } else null

                    val patVer = NativeEngine.getPatternVersion()
                    val capturedNotes = if (patVer != prevPatVer) PatternBankUtils.captureEngineNotes() else null

                    val prevPlayNow = NativeEngine.isPreviewPlaying()
                    val prevNorm = if (prevPlayNow) NativeEngine.getPreviewPositionNorm() else -1f

                    val cpu = if (doSlowPoll) (NativeEngine.getCpuLoad() * 100f).coerceIn(0f, 100f) else -1f
                    val xr = if (doSlowPoll) NativeEngine.getXRunCount() else -1
                    val lat = if (doSlowPoll) NativeEngine.getLatencyMillis() else -1f
                    val sr = if (doSlowPoll) NativeEngine.getSampleRate() else -1
                    val buf = if (doSlowPoll) NativeEngine.getBufferSize() else -1
                    val voices = if (doSlowPoll) NativeEngine.getActiveVoiceCount() else -1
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

                if (abs(peakLevel - snap.peak) > 0.002f || (snap.peak == 0f && peakLevel != 0f)) {
                    peakLevel = snap.peak
                }
                if (abs(peakHold - snap.hold) > 0.002f || (snap.hold == 0f && peakHold != 0f)) {
                    peakHold = snap.hold
                }
                if (snap.cpuVal >= 0f && abs(cpuLoad - snap.cpuVal) > 0.1f) cpuLoad = snap.cpuVal
                if (snap.xruns >= 0 && xrunCount != snap.xruns) xrunCount = snap.xruns
                if (snap.latency >= 0f && abs(latencyMs - snap.latency) > 0.05f) latencyMs = snap.latency
                if (snap.rate > 0 && sampleRate != snap.rate) sampleRate = snap.rate
                if (snap.buffer > 0 && bufferSize != snap.buffer) bufferSize = snap.buffer
                if (snap.voiceCount >= 0 && activeVoiceCount != snap.voiceCount) activeVoiceCount = snap.voiceCount
                if (snap.bpmVal > 0f && abs(projectBpm - snap.bpmVal) > 0.05f) projectBpm = snap.bpmVal

                if (seqIsPlaying != snap.playing) seqIsPlaying = snap.playing
                if (seqIsRecording != snap.recording) seqIsRecording = snap.recording
                if (seqMetronome != snap.metro) seqMetronome = snap.metro

                if (snap.playing) {
                    if (snap.stepFloat >= 0f) seqPlayheadFloat = snap.stepFloat
                    timelinePlayheadBeat = snap.beat
                    if (snap.autos != null) {
                        liveAutomationValues = snap.autos
                    } else if (liveAutomationValues.isNotEmpty()) {
                        liveAutomationValues = emptyMap()
                    }
                } else {
                    if (timelinePlayheadBeat != snap.beat) timelinePlayheadBeat = snap.beat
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
                if (snap.prevPos >= 0f) previewProgressNorm = snap.prevPos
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
                points = createDefaultAutomationPoints(spec.currentNormalized(), 4.0f)
            )
            val updatedClips = timelineAutomationClips + newClip
            timelineAutomationClips = updatedClips
            TimelineArrangementSync.syncToNative(
                patternBank = patternBank,
                patternClips = timelinePatternClips,
                lanes = timelineLanes,
                audioTracks = timelineTracks,
                automationClips = updatedClips
            )
            pendingSelectedAutoClipId = newClip.clipId
            activeBottomTab = 3 // Immediately open Timeline with the new automation clip selected
            triggerAutoSave()
            Toast.makeText(context, "Auto '${spec.label}' aberta na TIMELINE", Toast.LENGTH_SHORT).show()
        },
        LocalAutomationRecorder provides { spec: AutomationTargetSpec ->
            masterCaptureSession.recordAutomation(spec)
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
                    TopBar(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        isEngineRunning = isEngineRunning,
                        isProjectPlaying = seqIsPlaying,
                        isRecording = seqIsRecording,
                        activeVoices = activeVoiceCount,
                        latencyMs = latencyMs,
                        xrunCount = xrunCount,
                        peakLevel = peakLevel,
                        routeInfo = audioRouteInfo,
                        layoutEditMode = layoutEditMode,
                        onToggleLayoutEditMode = { layoutEditMode = !layoutEditMode },
                        onToggleProjectPlay = {
                            val next = !seqIsPlaying
                            NativeEngine.setTimelineSongMode(true)
                            NativeEngine.setPlaying(next)
                            seqIsPlaying = next
                        },
                        onToggleRecord = {
                            val next = !seqIsRecording
                            NativeEngine.setRecording(next)
                            seqIsRecording = next
                        },
                        onOpenSettings = { showSettingsDialog = true },
                        onOpenRender = { showRenderDialog = true },
                        canUndo = seqUndoStack.isNotEmpty(),
                        canRedo = seqRedoStack.isNotEmpty(),
                        onUndo = { undoSequenceEdit() },
                        onRedo = { redoSequenceEdit() }
                    )

                    KoalaModeTabBar(
                        activeTab = activeBottomTab,
                        highlightedTab = browserDragHoverTab,
                        onTabBoundsChanged = { idx, rect -> tabBounds[idx] = rect },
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
                            // [5] Layout swap control when layoutEditMode is enabled in portrait SAMPLE tab
                            if (layoutEditMode) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .sizeIn(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(KoalaPanelWine)
                                        .border(1.dp, KoalaCyan, RoundedCornerShape(6.dp))
                                        .clickable {
                                            val next = !layoutPadsOnTop
                                            layoutPadsOnTop = next
                                            layoutPrefs.edit().putBoolean("pads_on_top", next).apply()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .testTag("btn_swap_sample_layout"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SwapVert,
                                            contentDescription = "Trocar ordem de layout",
                                            tint = KoalaCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (layoutPadsOnTop) "PADS EM CIMA" else "EDITOR EM CIMA",
                                            fontFamily = HelveticaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = KoalaCyan
                                        )
                                    }
                                }
                            }

                            val loadedCountsPerBank = IntArray(4) { b ->
                                (b * 16 until (b + 1) * 16).count { pads[it]?.isLoaded == true }
                            }
                            val currentPad = pads[selectedPadIndex] ?: PadUiModel(selectedPadIndex)
                            val editorSlot: @Composable () -> Unit = {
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
                                                contextMenuPad = index
                                            },
                                            onPadDragDrop = handlePadDragDrop,
                                            onPadGearTap = handlePadGearTap,
                                            onPadPianoTap = handlePadPianoTap,
                                            onUpdatePadMidiConfig = handleUpdatePadMidiConfig
                                        )
                                    }
                                }
                            }

                            if (layoutPadsOnTop) {
                                gridSlot()
                                editorSlot()
                            } else {
                                editorSlot()
                                gridSlot()
                            }
                        }
                        1 -> {
                            // SEQUENCE: Koala Transport + "Casinha" Pattern Blocks + PlayStation Bank + 4x4 Pad Grid
                            val loadedCountsPerBank = IntArray(4) { b ->
                                (b * 16 until (b + 1) * 16).count { pads[it]?.isLoaded == true }
                            }
                            val activeSlot = patternBank.getOrElse(activePatternIndex) { PatternSlotConfig(activePatternIndex) }
                            SequencerView(
                                patternBank = patternBank,
                                activePatternIndex = activePatternIndex,
                                bpm = projectBpm,
                                isPlaying = seqIsPlaying,
                                isRecording = seqIsRecording,
                                metronomeEnabled = seqMetronome,
                                playheadStepFloat = seqPlayheadFloat,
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
                                    NativeEngine.setPlaying(next)
                                    seqIsPlaying = next
                                },
                                onToggleRecord = {
                                    val next = !seqIsRecording
                                    NativeEngine.setRecording(next)
                                    seqIsRecording = next
                                },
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
                                onPatternDragEnd = handlePatternDragEnd
                            )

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
                                        contextMenuPad = index
                                    },
                                    onPadDragDrop = handlePadDragDrop,
                                    onPadGearTap = handlePadGearTap,
                                    onPadPianoTap = handlePadPianoTap,
                                    onUpdatePadMidiConfig = handleUpdatePadMidiConfig,
                                    externalHighlightedPad = dragHighlightedPadIndex,
                                    isPatternDragActive = draggingPatternIndex != null,
                                    onPadBoundsChanged = { idx, rect -> padCellBounds[idx] = rect }
                                )
                            }
                        }
                        2 -> {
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
                        }
                        3 -> {
                            TimelineView(
                                tracks = timelineTracks,
                                lanes = timelineLanes,
                                patternClips = timelinePatternClips,
                                automationClips = timelineAutomationClips,
                                patternBank = patternBank,
                                activePatternIndex = activePatternIndex,
                                projectBpm = projectBpm,
                                isPlaying = seqIsPlaying,
                                playheadBeat = timelinePlayheadBeat,
                                loopEnabled = timelineLoopEnabled,
                                onTogglePlay = {
                                    val next = !seqIsPlaying
                                    NativeEngine.setTimelineSongMode(true)
                                    NativeEngine.setPlaying(next)
                                    seqIsPlaying = next
                                },
                                onToggleLoop = {
                                    val next = !timelineLoopEnabled
                                    timelineLoopEnabled = next
                                    val endAudio = timelineTracks.filter { it.isLoaded }.maxOfOrNull { it.startBeat + effectiveAudioClipBeats(it, projectBpm) } ?: 0f
                                    val endPat = timelinePatternClips.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f
                                    val endAuto = timelineAutomationClips.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f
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
                                    timelineAutomationClips = timelineAutomationClips + autoClip
                                    triggerAutoSave()
                                },
                                onUpdateAutomationClip = { updatedAuto ->
                                    timelineAutomationClips = timelineAutomationClips.map {
                                        if (it.clipId == updatedAuto.clipId) updatedAuto else it
                                    }
                                    triggerAutoSave()
                                },
                                onRemoveAutomationClip = { clipId ->
                                    timelineAutomationClips = timelineAutomationClips.filterNot { it.clipId == clipId }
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                        4 -> {
                            val currentRoot = browserRoots.firstOrNull { it.id == selectedRootId } ?: browserRoots.firstOrNull()
                            val breadcrumb = buildString {
                                append(currentRoot?.label ?: "Exports")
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
                                onSelectRoot = { r ->
                                    selectedRootId = r.id
                                    browserLocalStack = emptyList()
                                    browserSafDocStack = emptyList()
                                },
                                onRemoveRoot = { r ->
                                    MediaFolderStore.removeUserFolderRoot(context, r.id)
                                    browserRoots = MediaFolderStore.loadAllRoots(context)
                                    if (selectedRootId == r.id) {
                                        selectedRootId = browserRoots.firstOrNull()?.id ?: "builtin_exports"
                                        browserLocalStack = emptyList()
                                        browserSafDocStack = emptyList()
                                    }
                                },
                                onAddFolderClick = { folderPickerLauncher.launch(null) },
                                onRefreshClick = { coroutineScope.launch { refreshCurrentBrowserFolder() } },
                                onNavigateUp = {
                                    if (browserLocalStack.isNotEmpty()) {
                                        browserLocalStack = browserLocalStack.dropLast(1)
                                    } else if (browserSafDocStack.isNotEmpty()) {
                                        browserSafDocStack = browserSafDocStack.dropLast(1)
                                    }
                                },
                                onOpenFolder = { entry ->
                                    if (entry.localFile != null && entry.localFile.isDirectory) {
                                        browserLocalStack = browserLocalStack + entry.localFile
                                    } else if (entry.documentId != null) {
                                        browserSafDocStack = browserSafDocStack + (entry.documentId to entry.name)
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TopBar(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                isEngineRunning = isEngineRunning,
                                isProjectPlaying = seqIsPlaying,
                                isRecording = seqIsRecording,
                                activeVoices = activeVoiceCount,
                                latencyMs = latencyMs,
                                xrunCount = xrunCount,
                                peakLevel = peakLevel,
                                routeInfo = audioRouteInfo,
                                layoutEditMode = layoutEditMode,
                                onToggleLayoutEditMode = { layoutEditMode = !layoutEditMode },
                                onToggleProjectPlay = {
                                    val next = !seqIsPlaying
                                    NativeEngine.setTimelineSongMode(true)
                                    NativeEngine.setPlaying(next)
                                    seqIsPlaying = next
                                },
                                onToggleRecord = {
                                    val next = !seqIsRecording
                                    NativeEngine.setRecording(next)
                                    seqIsRecording = next
                                },
                                onOpenSettings = { showSettingsDialog = true },
                                onOpenRender = { showRenderDialog = true },
                                canUndo = seqUndoStack.isNotEmpty(),
                                canRedo = seqRedoStack.isNotEmpty(),
                                onUndo = { undoSequenceEdit() },
                                onRedo = { redoSequenceEdit() }
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                KoalaModeTabBar(
                                    activeTab = activeBottomTab,
                                    highlightedTab = browserDragHoverTab,
                                    onTabBoundsChanged = { idx, rect -> tabBounds[idx] = rect },
                                    onSelectTab = { activeBottomTab = it }
                                )
                            }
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
                                playheadBeat = timelinePlayheadBeat,
                                loopEnabled = timelineLoopEnabled,
                                onTogglePlay = {
                                    val next = !seqIsPlaying
                                    NativeEngine.setTimelineSongMode(true)
                                    NativeEngine.setPlaying(next)
                                    seqIsPlaying = next
                                },
                                onToggleLoop = {
                                    val next = !timelineLoopEnabled
                                    timelineLoopEnabled = next
                                    val endAudio = timelineTracks.filter { it.isLoaded }.maxOfOrNull { it.startBeat + effectiveAudioClipBeats(it, projectBpm) } ?: 0f
                                    val endPat = timelinePatternClips.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f
                                    val endAuto = timelineAutomationClips.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f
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
                                    timelineAutomationClips = timelineAutomationClips + autoClip
                                    triggerAutoSave()
                                },
                                onUpdateAutomationClip = { updatedAuto ->
                                    timelineAutomationClips = timelineAutomationClips.map {
                                        if (it.clipId == updatedAuto.clipId) updatedAuto else it
                                    }
                                    triggerAutoSave()
                                },
                                onRemoveAutomationClip = { clipId ->
                                    timelineAutomationClips = timelineAutomationClips.filterNot { it.clipId == clipId }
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        } else if (activeBottomTab == 4) {
                            val currentRoot = browserRoots.firstOrNull { it.id == selectedRootId } ?: browserRoots.firstOrNull()
                            val breadcrumb = buildString {
                                append(currentRoot?.label ?: "Exports")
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
                                onSelectRoot = { r ->
                                    selectedRootId = r.id
                                    browserLocalStack = emptyList()
                                    browserSafDocStack = emptyList()
                                },
                                onRemoveRoot = { r ->
                                    MediaFolderStore.removeUserFolderRoot(context, r.id)
                                    browserRoots = MediaFolderStore.loadAllRoots(context)
                                    if (selectedRootId == r.id) {
                                        selectedRootId = browserRoots.firstOrNull()?.id ?: "builtin_exports"
                                        browserLocalStack = emptyList()
                                        browserSafDocStack = emptyList()
                                    }
                                },
                                onAddFolderClick = { folderPickerLauncher.launch(null) },
                                onRefreshClick = { coroutineScope.launch { refreshCurrentBrowserFolder() } },
                                onNavigateUp = {
                                    if (browserLocalStack.isNotEmpty()) browserLocalStack = browserLocalStack.dropLast(1)
                                    else if (browserSafDocStack.isNotEmpty()) browserSafDocStack = browserSafDocStack.dropLast(1)
                                },
                                onOpenFolder = { entry ->
                                    if (entry.localFile != null && entry.localFile.isDirectory) {
                                        browserLocalStack = browserLocalStack + entry.localFile
                                    } else if (entry.documentId != null) {
                                        browserSafDocStack = browserSafDocStack + (entry.documentId to entry.name)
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
                            TopBar(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                isEngineRunning = isEngineRunning,
                                isProjectPlaying = seqIsPlaying,
                                isRecording = seqIsRecording,
                                activeVoices = activeVoiceCount,
                                latencyMs = latencyMs,
                                xrunCount = xrunCount,
                                peakLevel = peakLevel,
                                routeInfo = audioRouteInfo,
                                layoutEditMode = layoutEditMode,
                                onToggleLayoutEditMode = { layoutEditMode = !layoutEditMode },
                                onToggleProjectPlay = {
                                    val next = !seqIsPlaying
                                    NativeEngine.setTimelineSongMode(true)
                                    NativeEngine.setPlaying(next)
                                    seqIsPlaying = next
                                },
                                onToggleRecord = {
                                    val next = !seqIsRecording
                                    NativeEngine.setRecording(next)
                                    seqIsRecording = next
                                },
                                onOpenSettings = { showSettingsDialog = true },
                                onOpenRender = { showRenderDialog = true },
                                canUndo = seqUndoStack.isNotEmpty(),
                                canRedo = seqRedoStack.isNotEmpty(),
                                onUndo = { undoSequenceEdit() },
                                onRedo = { redoSequenceEdit() }
                            )

                            KoalaModeTabBar(
                                activeTab = activeBottomTab,
                                highlightedTab = browserDragHoverTab,
                                onTabBoundsChanged = { idx, rect -> tabBounds[idx] = rect },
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
                                        playheadStepFloat = seqPlayheadFloat,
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
                                            NativeEngine.setPlaying(next)
                                            seqIsPlaying = next
                                        },
                                        onToggleRecord = {
                                            val next = !seqIsRecording
                                            NativeEngine.setRecording(next)
                                            seqIsRecording = next
                                        },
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
                                        onPatternDragEnd = handlePatternDragEnd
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
                                        contextMenuPad = index
                                    },
                                    onPadDragDrop = handlePadDragDrop,
                                    onPadGearTap = handlePadGearTap,
                                    onPadPianoTap = handlePadPianoTap,
                                    onUpdatePadMidiConfig = handleUpdatePadMidiConfig,
                                    externalHighlightedPad = dragHighlightedPadIndex,
                                    isPatternDragActive = draggingPatternIndex != null,
                                    onPadBoundsChanged = { idx, rect -> padCellBounds[idx] = rect }
                                )
                            }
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
            containerColor = RetroPanelBg,
            scrimColor = Color.Black.copy(alpha = 0.65f),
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
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = padColor
                    )
                }

                // Action: REPLACE / IMPORT SAMPLE
                ContextActionButton(
                    icon = Icons.Default.FileOpen,
                    label = if (pad.isLoaded) "REPLACE AUDIO SAMPLE" else "IMPORT AUDIO SAMPLE",
                    accent = PastelMint,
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
                        accent = PastelMint,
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
                    accent = PastelBlue,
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
                        accent = RetroRecordRed,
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
            playheadStepFloat = seqPlayheadFloat,
            canUndo = seqUndoStack.isNotEmpty(),
            canRedo = seqRedoStack.isNotEmpty(),
            onTogglePlay = {
                val next = !seqIsPlaying
                NativeEngine.setPlaying(next)
                seqIsPlaying = next
            },
            onToggleRecord = {
                val next = !seqIsRecording
                NativeEngine.setRecording(next)
                seqIsRecording = next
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
            onResetDefault = {
                showProjectDialog = false
                coroutineScope.launch {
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
                    timelineTracks = emptyList()
                    timelineLanes = defaultTimelineLanes()
                    timelinePatternClips = emptyList()
                    timelineAutomationClips = emptyList()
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
                    mixerChannels = defaultMixerChannels() + defaultMasterChannel()
                    pads[0] = PadUiModel(0, isLoaded = true, name = "808 KICK", durationSec = 1.0f, waveform = FloatArray(36) { 1.0f - (it / 36f) })
                    pads[1] = PadUiModel(1, isLoaded = true, name = "RETRO SNARE", durationSec = 1.0f, waveform = FloatArray(36) { 0.8f * (1.0f - (it / 36f)) })
                    pads[2] = PadUiModel(2, isLoaded = true, name = "CLOSED HAT", durationSec = 0.25f, chokeGroup = 1, waveform = FloatArray(36) { 0.6f * (1.0f - (it / 15f).coerceAtMost(1f)) })
                    pads[3] = PadUiModel(3, isLoaded = true, name = "OPEN HAT", durationSec = 0.75f, chokeGroup = 1, waveform = FloatArray(36) { 0.75f * (1.0f - (it / 36f)) })
                    for (i in 4 until NativeEngine.NUM_PADS) {
                        pads[i] = PadUiModel(i, isLoaded = false, name = "EMPTY")
                    }
                    patternBank = PatternBankUtils.defaultPatternBank()
                    activePatternIndex = 0
                    seqUndoStack.clear()
                    seqRedoStack.clear()
                    PatternBankUtils.pushPatternToEngine(patternBank[0])
                    lastPatternVersion = NativeEngine.getPatternVersion()
                    saveCurrentProjectSync()
                    Toast.makeText(context, "Reset to default 808 kit", Toast.LENGTH_SHORT).show()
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
                    isEngineRunning = NativeEngine.start()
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
                tint = KoalaCyan,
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
                tint = PastelMint,
                testTag = "pad_gear_piano",
                onClick = {
                    padGearMenuTarget = null
                    handlePadPianoTap(padIdx)
                }
            )
            DarkGlassActionRow(
                label = "REMOVE AUDIO",
                icon = Icons.Default.Clear,
                tint = PastelYellow,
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
                tint = RetroRecordRed,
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

    // Floating Pattern Drag Ghost Badge (visible across Sequencer -> Pattern Slots or 4x4 Pad Grid)
    draggingPatternIndex?.let { srcIdx ->
        val badgeText = when {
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
                .background(KoalaPanelWine.copy(alpha = 0.94f))
                .border(1.5.dp, KoalaCyan, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("pattern_drag_ghost")
        ) {
            Text(
                text = badgeText,
                color = Color.White,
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
                    .background(Color(0xF0161619))
                    .border(1.5.dp, KoalaCyan, RoundedCornerShape(10.dp))
                    .padding(8.dp)
                    .testTag("browser_pad_drop_dock"),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "DROP ON PAD (${when (activePadBank) { 0 -> "□"; 1 -> "✕"; 2 -> "○"; else -> "△" }})",
                    color = KoalaCyan,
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
                                            isHit -> KoalaCyan
                                            p?.isLoaded == true -> Color(0xFF2B2B34)
                                            else -> Color(0xFF1F1F25)
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        if (isHit) Color.White else Color(0xFF3E3E48),
                                        RoundedCornerShape(6.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${localIdx + 1}",
                                    color = if (isHit) Color.Black else Color.White,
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

    // Floating Browser Audio Drag Chip
    draggingBrowserEntry?.let { entry ->
        val badgeText = when {
            browserDragTargetPad != null -> "-> PAD ${activePadBank * 16 + browserDragTargetPad!! + 1}"
            browserDragHoverTab == 3 -> "-> TIMELINE"
            browserDragHoverTab == 0 -> "-> SAMPLE PAD"
            else -> entry.name.take(18)
        }
        val accent = when {
            browserDragTargetPad != null || browserDragHoverTab == 0 -> KoalaCyan
            browserDragHoverTab == 3 -> PastelMint
            else -> Color(0xFF8A8A96)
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
                .background(Color(0xF5161619))
                .border(1.5.dp, accent, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 7.dp)
                .testTag("browser_drag_ghost")
        ) {
            Text(
                text = badgeText,
                color = Color.White,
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
            accentColor = KoalaCyan,
            testTag = "pat_consolidate_popup",
            onDismiss = { patternConsolidatePrompt = null }
        ) {
            DarkGlassActionRow(
                label = "RAW (sem efeitos)",
                icon = Icons.Default.MusicNote,
                tint = PastelYellow,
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
                tint = PastelMint,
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
}

@Composable
private fun TopBar(
    modifier: Modifier = Modifier,
    isEngineRunning: Boolean,
    isProjectPlaying: Boolean = false,
    isRecording: Boolean = false,
    activeVoices: Int,
    latencyMs: Float,
    xrunCount: Int,
    peakLevel: Float,
    routeInfo: AudioRouteInfo,
    layoutEditMode: Boolean = false,
    onToggleLayoutEditMode: () -> Unit = {},
    onToggleProjectPlay: () -> Unit = {},
    onToggleRecord: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenRender: () -> Unit = {},
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {}
) {
    val visuals = LocalPadForgeVisuals.current
    var showMoreMenu by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(visuals.cornerRadiusDp))
            .border(1.dp, visuals.borderColor, RoundedCornerShape(visuals.cornerRadiusDp))
            .testTag("top_bar"),
        color = visuals.bgTopBar
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isUltraNarrow = maxWidth < 350.dp
            val isNarrow = maxWidth < 395.dp
            val showVuMeter = maxWidth >= 420.dp

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // [5] Top-left ⋮ Menu + App Title & Telemetry Pills
                Row(
                    modifier = Modifier
                        .weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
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
                            modifier = Modifier.background(visuals.bgPanel)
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
                                    onToggleLayoutEditMode()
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
                                    onOpenSettings()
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
                                    onOpenRender()
                                }
                            )
                        }
                    }

                    if (!isUltraNarrow) {
                        Text(
                            text = if (isNarrow) "PF" else if (visuals.isWp8) "padforge" else "PADFORGE",
                            fontFamily = visuals.titleFont,
                            fontWeight = if (visuals.isWp8) FontWeight.Light else FontWeight.Bold,
                            fontSize = if (isNarrow) 11.sp else 13.sp,
                            color = visuals.accentPrimary,
                            maxLines = 1
                        )
                    }

                    // Voices / Latency / XRuns Status Tag
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(RetroDarkBg)
                            .border(1.dp, RetroBorder, RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (isUltraNarrow) {
                                "V%d X%d".format(activeVoices, xrunCount)
                            } else if (isNarrow) {
                                "V%d XR%d".format(activeVoices, xrunCount)
                            } else {
                                "V:%02d/32 %s XR:%d".format(
                                    activeVoices,
                                    if (latencyMs > 0f) "%.1fms".format(latencyMs) else "<8ms",
                                    xrunCount
                                )
                            },
                            fontFamily = HelveticaFontFamily,
                            fontSize = 8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (xrunCount == 0) PastelMint else RetroRecordRed
                        )
                    }

                    // Active output route indicator
                    val routeColor = when {
                        routeInfo.isBluetooth -> PastelYellow
                        routeInfo.routeType == com.example.audio.AudioRouteType.WIRED -> RetroPlayGreen
                        routeInfo.routeType == com.example.audio.AudioRouteType.USB -> PastelBlue
                        else -> RetroTextSecondary
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(routeColor.copy(alpha = 0.14f))
                            .border(1.dp, routeColor.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("audio_route_badge")
                    ) {
                        Text(
                            text = routeInfo.routeType.shortLabel,
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = routeColor,
                            maxLines = 1
                        )
                    }
                }

                // Real-time Mini VU Indicator on standard+ widths
                if (showVuMeter) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(8.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(RetroDarkBg)
                            .border(1.dp, RetroBorder, RoundedCornerShape(2.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize(fraction = peakLevel.coerceIn(0f, 1f))
                                .background(
                                    if (peakLevel > 0.92f) RetroRecordRed
                                    else if (peakLevel > 0.70f) PastelYellow
                                    else PastelMint
                                )
                        )
                    }
                }

                // Action Buttons: Global Undo/Redo + REC + Project PLAY/STOP + Settings Gear
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Global Undo (>= 48.dp touch target)
                    IconButton(
                        onClick = onUndo,
                        enabled = canUndo,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("top_bar_undo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Undo,
                            contentDescription = "Undo",
                            tint = if (canUndo) visuals.textPrimary else visuals.textSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Global Redo (>= 48.dp touch target)
                    IconButton(
                        onClick = onRedo,
                        enabled = canRedo,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("top_bar_redo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Redo,
                            contentDescription = "Redo",
                            tint = if (canRedo) visuals.textPrimary else visuals.textSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Global Live Event Recorder button (always visible across all tabs)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(visuals.cornerRadiusDp))
                            .clickable { onToggleRecord() }
                            .testTag("top_bar_rec_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(visuals.cornerRadiusDp))
                                .background(if (isRecording) RetroRecordRed else visuals.bgSurface)
                                .border(
                                    1.dp,
                                    if (isRecording) Color.White else RetroRecordRed.copy(alpha = 0.75f),
                                    RoundedCornerShape(visuals.cornerRadiusDp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isRecording) Color.White else RetroRecordRed)
                            )
                        }
                    }

                    // Global Project Player (Play/Stop entire Timeline song)
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(visuals.cornerRadiusDp))
                            .clickable { onToggleProjectPlay() }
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
                                    tint = if (isProjectPlaying) Color.Black else visuals.accentPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                if (!isUltraNarrow) {
                                    Text(
                                        text = if (isProjectPlaying) "STOP" else "PLAY",
                                        fontFamily = visuals.bodyFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp,
                                        color = if (isProjectPlaying) Color.Black else visuals.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Settings / Theme / Project / Panic / Live Gear at far top-right corner (>= 48.dp touch target)
                    IconButton(
                        onClick = onOpenSettings,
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
            }
        }
    }
}

@Composable
private fun BluetoothLatencyWarningBanner(deviceName: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(PastelYellow.copy(alpha = 0.16f))
            .border(1.dp, PastelYellow, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("bluetooth_latency_warning"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Bluetooth,
            contentDescription = "Bluetooth latency warning",
            tint = PastelYellow,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "BT ($deviceName) adds 100+ ms latency — wired headphones recommended",
            fontFamily = HelveticaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            color = PastelYellow,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = PastelYellow,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun KoalaModeTabBar(
    activeTab: Int,
    highlightedTab: Int? = null,
    onTabBoundsChanged: ((Int, Rect) -> Unit)? = null,
    onSelectTab: (Int) -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(visuals.cornerRadiusDp))
            .background(visuals.bgPrimary)
            .border(1.dp, visuals.borderColor, RoundedCornerShape(visuals.cornerRadiusDp))
            .padding(horizontal = 2.dp)
    ) {
        val compactTabs = maxWidth < 380.dp
        val needScroll = maxWidth < 296.dp
        val tabs = if (compactTabs) {
            listOf(
                0 to "SMPL",
                1 to "SEQ",
                2 to "MIX",
                3 to "TIME",
                4 to "FILE",
                5 to "DAW"
            )
        } else {
            listOf(
                0 to "SAMPLE",
                1 to "SEQUENCE",
                2 to "MIXER",
                3 to "TIMELINE",
                4 to "BROWSER",
                5 to "MIXDOWN"
            )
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
            tabs.forEach { (idx, label) ->
                val selected = idx == activeTab
                val isDropHovered = idx == highlightedTab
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
                        .onGloballyPositioned { coords ->
                            onTabBoundsChanged?.invoke(idx, coords.boundsInRoot())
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
                                if (isDropHovered) 2.dp else 1.dp,
                                when {
                                    isDropHovered -> Color.White
                                    selected -> visuals.accentPrimary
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
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = RetroPanelBg,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, RetroBorder, RoundedCornerShape(8.dp))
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
                            accentColor = PastelPink,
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
                            accentColor = PastelMint,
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
                                .background(if (inspectorPad != null) PastelBlue.copy(alpha = 0.25f) else RetroDarkBg)
                                .border(1.dp, if (inspectorPad != null) PastelBlue else RetroBorder, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Inspector",
                                tint = if (inspectorPad != null) PastelBlue else RetroTextSecondary,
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
                            accentColor = PastelPink,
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
                            accentColor = PastelMint,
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
                        accentColor = PastelYellow,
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
                        accentColor = PastelBlue,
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
                                .background(if (inspectorPad != null) PastelBlue.copy(alpha = 0.25f) else RetroDarkBg)
                                .border(1.dp, if (inspectorPad != null) PastelBlue else RetroBorder, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Inspector",
                                tint = if (inspectorPad != null) PastelBlue else RetroTextSecondary,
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
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = RetroPanelBg,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, RetroBorder, RoundedCornerShape(8.dp))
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
                accentColor = PastelPink,
                onValueChangeFinished = onVolumeChange
            )

            // Touch Velocity ParamSlider (atomic update on drag, Compose state commit only on finish)
            ParamSlider(
                paramId = -1,
                label = "TOUCH VELOCITY",
                valueRange = 0.1f..1.0f,
                initial = velocity,
                defaultValue = 1.0f,
                accentColor = PastelMint,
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
                    accentColor = PastelYellow,
                    sizeDp = 42.dp
                )

                ParamKnob(
                    paramId = NativeEngine.PARAM_DRIVE,
                    label = "DRIVE",
                    valueRange = 1.0f..4.0f,
                    initial = NativeEngine.getParam(NativeEngine.PARAM_DRIVE).coerceAtLeast(1.0f),
                    defaultValue = 1.0f,
                    displayFormatter = { "%.1fx".format(it) },
                    accentColor = PastelBlue,
                    sizeDp = 42.dp
                )
            }

            // Telemetry Tag
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(RetroDarkBg)
                    .border(1.dp, RetroBorder, RoundedCornerShape(4.dp))
                    .padding(6.dp)
            ) {
                Text(
                    text = "CPU: %.1f%% • %dk • BUF:%d".format(cpuLoad, sampleRate / 1000, bufferSize),
                    fontFamily = HelveticaFontFamily,
                    fontSize = 8.sp,
                    color = PastelYellow
                )
            }
        }
    }
}

@Composable
private fun ImportProgressBanner(statusText: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(PastelMint.copy(alpha = 0.2f))
            .border(1.dp, PastelMint, RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                color = PastelMint,
                strokeWidth = 2.dp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = statusText,
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = PastelMint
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
                fontFamily = HelveticaFontFamily,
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
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = RetroPanelBg,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, RetroBorder, RoundedCornerShape(8.dp))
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
                        fontFamily = HelveticaFontFamily,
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
                        tint = RetroTextSecondary,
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
                                .background(if (isSelected) PastelPink.copy(alpha = 0.25f) else RetroDarkBg)
                                .border(1.dp, if (isSelected) PastelPink else RetroBorder, RoundedCornerShape(4.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.sp,
                                color = if (isSelected) PastelPink else RetroTextSecondary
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
                    .background(RetroGlassSurface)
                    .border(1.dp, RetroBorder, RoundedCornerShape(4.dp))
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
                    accentColor = PastelMint,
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
                            accentColor = PastelBlue,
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
                            accentColor = PastelYellow,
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
                    Text(text = "CHOKE GROUP:", fontFamily = HelveticaFontFamily, fontSize = 7.sp, color = RetroTextSecondary)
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
                                        .background(if (isSelected) RetroRecordRed.copy(alpha = 0.35f) else RetroDarkBg)
                                        .border(1.dp, if (isSelected) RetroRecordRed else RetroBorder, RoundedCornerShape(3.dp))
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = label,
                                        fontFamily = HelveticaFontFamily,
                                        fontSize = 7.sp,
                                        color = if (isSelected) RetroRecordRed else RetroTextDisabled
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
                            .background(PastelMint.copy(alpha = 0.18f))
                            .border(1.dp, PastelMint, RoundedCornerShape(4.dp))
                            .clickable { onOpenWaveEdit() }
                            .testTag("open_waveform_editor_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "⚡ OPEN WAVEFORM EDITOR / SLICER",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = PastelMint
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
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = RetroPanelBg,
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(0.85f)
                .border(1.dp, PastelMint, RoundedCornerShape(8.dp))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "RESTORING PROJECT...",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = PastelMint
                )

                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = PastelMint,
                    trackColor = RetroDarkBg
                )

                Text(
                    text = statusText,
                    fontFamily = HelveticaFontFamily,
                    fontSize = 9.sp,
                    color = RetroTextSecondary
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
    onResetDefault: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RetroPanelBg,
        title = {
            Text(
                text = "PROJECT & KIT MANAGER",
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = PastelMint
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Projects auto-save on close and 2s after edits. Export as a .zip kit to share or archive.",
                    fontFamily = HelveticaFontFamily,
                    fontSize = 9.sp,
                    color = RetroTextSecondary
                )

                Spacer(modifier = Modifier.height(4.dp))

                ProjectActionButton(
                    icon = Icons.Default.Save,
                    label = "SAVE PROJECT NOW",
                    accent = PastelMint,
                    onClick = onSaveNow
                )

                ProjectActionButton(
                    icon = Icons.Default.FileOpen,
                    label = "RELOAD SAVED PROJECT",
                    accent = PastelBlue,
                    onClick = onReload
                )

                ProjectActionButton(
                    icon = Icons.Default.Download,
                    label = "EXPORT KIT (.ZIP)",
                    accent = PastelYellow,
                    onClick = onExportZip
                )

                ProjectActionButton(
                    icon = Icons.Default.Upload,
                    label = "IMPORT KIT (.ZIP)",
                    accent = PastelPink,
                    onClick = onImportZip
                )

                ProjectActionButton(
                    icon = Icons.Default.Clear,
                    label = "RESET TO DEFAULT 808 KIT",
                    accent = RetroRecordRed,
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
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = PastelMint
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
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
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
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = accent
            )
        }
    }
}
