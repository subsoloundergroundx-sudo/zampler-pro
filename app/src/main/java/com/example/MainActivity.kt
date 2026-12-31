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
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.ViewTimeline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import com.example.audio.PatternDropPrompt
import com.example.audio.RecordSongFinishPrompt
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
import com.example.ui.components.KoalaPatternDropDialog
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
import com.example.ui.components.ModularLayoutState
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
import com.example.ui.components.reorderPadMagneticSlotForTab
import com.example.ui.components.resizePadInLayoutForTab
import androidx.activity.result.PickVisualMediaRequest
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import com.example.audio.KoalaLaunchQuantize
import com.example.audio.QuickMicPadRecorder
import com.example.browser.BrowserFavoritesStore
import com.example.browser.SampleBadgeInfo
import com.example.browser.SampleInfoAnalyzer
import com.example.media.ImportLinkKind
import com.example.media.MediaVideoImportHelper
import com.example.media.classifyImportUrl
import com.example.ui.components.EmptyPadQuickRecordDialog
import com.example.ui.components.ImportMediaTabContainer
import com.example.ui.components.MediaImportDestination
import com.example.ui.components.PadSamplerAuxState
import com.example.ui.components.PadSamplerFloatingOverlays
import com.example.ui.components.SharedIntentPromptDialog
import com.example.ui.components.ZamplerStartupSplashOverlay
import com.example.ui.graphics.LocalGraphicsSettings
import com.example.ui.graphics.VisualQualityTier
import com.example.ui.graphics.applyWindowRefreshRate
import com.example.ui.graphics.inspectGraphicsCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.example.ui.components.toggleSnapForTab
import com.example.ui.components.toggleVectorscopeWidget
import com.example.ui.components.setVectorscopeOpacity
import com.example.ui.components.setVectorscopePlacement
import com.example.ui.components.toggleOscilloscopeWidget
import com.example.ui.components.setOscilloscopeSpeed
import com.example.ui.components.setOscilloscopeFps
import com.example.ui.components.setOscilloscopePlacement
import com.example.ui.components.VectorscopeWidgetOverlay
import com.example.ui.components.OscilloscopeWidgetOverlay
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
import com.example.ui.theme.xperiaChromeBackdrop
import com.example.ui.theme.xperiaSkeuomorphicBevel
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
        captureShareIntent(intent)
        setContent {
            PadSamplerTheme {
                PadSamplerApp(activity = this)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureShareIntent(intent)
    }

    private fun captureShareIntent(incoming: Intent?) {
        if (incoming?.action == Intent.ACTION_SEND) {
            sharedIntentFlow.value = incoming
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

    companion object {
        val sharedIntentFlow = MutableStateFlow<Intent?>(null)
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
    var iconOnlyUiEnabled by remember { mutableStateOf(themeStore.loadIconOnlyUiEnabled()) }
    var bitPerfectUsbEnabled by remember { mutableStateOf(themeStore.loadBitPerfectUsbEnabled()) }
    val latestBitPerfectUsbEnabled by androidx.compose.runtime.rememberUpdatedState(bitPerfectUsbEnabled)
    var smartDisableEnabled by remember { mutableStateOf(themeStore.loadSmartDisableEnabled()) }
    var hyperFocusEnabled by remember { mutableStateOf(themeStore.loadHyperFocusEnabled()) }
    var materialYouEnabled by remember { mutableStateOf(themeStore.loadMaterialYouEnabled()) }
    var recCountIn3sEnabled by remember { mutableStateOf(themeStore.loadRecCountIn3sEnabled()) }
    var extractedMaterialSeed by remember { mutableStateOf<com.example.ui.theme.MaterialYouSeed?>(null) }
    LaunchedEffect(materialYouEnabled, bgImagePath, themeStyle) {
        if (!materialYouEnabled) {
            extractedMaterialSeed = null
        } else {
            extractedMaterialSeed = withContext(Dispatchers.Default) {
                com.example.ui.theme.extractMaterialYouSeedFromFile(bgImagePath)
                    ?: com.example.ui.theme.extractSystemMaterialYouSeed(
                        context = context,
                        preferLight = (themeStyle == AppThemeStyle.STUDIO_LIGHT)
                    )
            }
        }
    }
    LaunchedEffect(smartDisableEnabled) {
        NativeEngine.setSmartDisableEnabled(smartDisableEnabled)
    }
    LaunchedEffect(hyperFocusEnabled) {
        com.example.core.PerformanceScheduler.setHyperFocusEnabled(hyperFocusEnabled)
        NativeEngine.setSmartHyperFocusEnabled(hyperFocusEnabled)
    }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showRenderDialog by remember { mutableStateOf(false) }
    var pendingExportFile by remember { mutableStateOf<File?>(null) }

    val baseDensity = androidx.compose.ui.platform.LocalDensity.current
    val screenWidthPx = context.resources.displayMetrics.widthPixels
    val effectiveUiScaleDpi = remember(baseDensity, uiScaleDpi, screenWidthPx) {
        com.example.ui.theme.computeAdaptiveUiScaleDpi(
            requestedScale = uiScaleDpi,
            screenWidthPx = screenWidthPx,
            baseDensity = baseDensity.density,
            minLogicalWidthDp = 320f
        )
    }
    val scaledDensity = remember(baseDensity, effectiveUiScaleDpi) {
        androidx.compose.ui.unit.Density(
            density = (baseDensity.density * effectiveUiScaleDpi).coerceAtLeast(1.0f),
            fontScale = baseDensity.fontScale
        )
    }

    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides scaledDensity) {
    PadSamplerTheme(
        themeStyle = themeStyle,
        wp8Accent = wp8Accent,
        liveTilesEnabled = liveTilesEnabled,
        materialYouSeed = if (materialYouEnabled) extractedMaterialSeed else null,
        iconOnlyUi = iconOnlyUiEnabled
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
    var showStartupSplash by remember { mutableStateOf(true) }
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

    // Consolidated auxiliary state (favorites, badges, render folder, quick-record, import, graphics)
    val aux = remember(context) { PadSamplerAuxState(context) }
    val pendingShareIntent by MainActivity.sharedIntentFlow.collectAsStateWithLifecycle()

    // Query real device graphics pipeline capabilities, Shizuku status & preferred display refresh rate
    val hostActivity = remember(context) { context as? ComponentActivity }
    LaunchedEffect(hostActivity) {
        com.example.shizuku.ShizukuBridge.init(context)
        aux.graphicsCapabilities = inspectGraphicsCapabilities(context, hostActivity?.window)
    }
    LaunchedEffect(aux.graphicsSettings.targetRefreshRateHz, hostActivity) {
        applyWindowRefreshRate(hostActivity, aux.graphicsSettings.targetRefreshRateHz)
        aux.graphicsCapabilities = inspectGraphicsCapabilities(context, hostActivity?.window)
    }

    // Native In-App Video + Master Audio Recorder (PixelCopy app-only + lock-free SPSC PCM tap + MP4 mux)
    val inAppRecorder = remember(context) { com.example.media.InAppScreenRecorder(context.applicationContext) }
    val inAppRecState by inAppRecorder.state.collectAsStateWithLifecycle()
    var inAppRecConfig by remember {
        val (savedTreeUri, savedDirLabel) = com.example.media.InAppScreenRecorder.loadSavedOutputFolder(context)
        val savedEngine = com.example.media.InAppScreenRecorder.loadSavedCaptureEngine(context)
        mutableStateOf(
            com.example.media.InAppRecConfig(
                captureEngine = savedEngine,
                outputTreeUri = savedTreeUri,
                outputDirLabel = savedDirLabel
            )
        )
    }
    val recProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == android.app.Activity.RESULT_OK && data != null) {
            inAppRecorder.startWithProjection(result.resultCode, data, hostActivity?.window, inAppRecConfig)
        } else {
            Toast.makeText(context, "Captura GPU cancelada.", Toast.LENGTH_SHORT).show()
        }
    }
    DisposableEffect(inAppRecorder) {
        onDispose { inAppRecorder.stop() }
    }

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
    val commandHistory = remember { com.example.core.CommandHistory(50) }
    var commandHistoryVersion by remember { mutableIntStateOf(0) }

    // Master Live Performance Recorder + Live Timeline Event Preview State
    var masterRecorderConfig by remember { mutableStateOf(MasterRecorderConfig(countIn3s = recCountIn3sEnabled)) }
    LaunchedEffect(recCountIn3sEnabled) {
        if (masterRecorderConfig.countIn3s != recCountIn3sEnabled) {
            masterRecorderConfig = masterRecorderConfig.copy(countIn3s = recCountIn3sEnabled)
        }
    }
    LaunchedEffect(aux.recQuantizeMode) {
        NativeEngine.setRecQuantizeMode(aux.recQuantizeMode)
        val shouldAutoQuant = aux.recQuantizeMode != NativeEngine.REC_QUANT_FREE
        if (masterRecorderConfig.autoQuantizeEvents != shouldAutoQuant) {
            masterRecorderConfig = masterRecorderConfig.copy(autoQuantizeEvents = shouldAutoQuant)
        }
    }
    var masterExportFormat by remember { mutableStateOf(MasterExportFormat.WAV_16) }
    var isMasterRecording by remember { mutableStateOf(false) }
    var recCountdownSec by remember { mutableIntStateOf(0) }
    var recCountdownJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var padPlaybackMask by remember { mutableLongStateOf(0L) }
    var timelineSnapBeats by remember { mutableStateOf<Float?>(null) }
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
    var patternDropPrompt by remember { mutableStateOf<PatternDropPrompt?>(null) }
    var recordSongFinishPrompt by remember { mutableStateOf<RecordSongFinishPrompt?>(null) }
    var timelineConsolidateClipPrompt by remember { mutableStateOf<TimelinePatternClip?>(null) }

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
                synfonexPresetId = p.synfonexPresetId,
                waveformPeaks = p.waveform.toList()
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
        if (commandHistory.canUndo && seqUndoStack.isEmpty()) {
            commandHistory.undo()
            commandHistoryVersion = commandHistory.version
            triggerAutoSave()
            return
        }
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
        if (commandHistory.canRedo && seqRedoStack.isEmpty()) {
            commandHistory.redo()
            commandHistoryVersion = commandHistory.version
            triggerAutoSave()
            return
        }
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

    fun sendActivePatternToTimeline() {
        val activeSlot = patternBank.getOrElse(activePatternIndex) { PatternSlotConfig(activePatternIndex) }
        val lenBeats = (activeSlot.lengthSteps / 4f).coerceAtLeast(1f)
        val placeBeat = timelinePlayheadBeat.coerceAtLeast(0f)
        val newClip = TimelinePatternClip(
            clipId = "pc_${java.util.UUID.randomUUID().toString().take(8)}",
            laneIndex = 0,
            patternIndex = activePatternIndex,
            startBeat = placeBeat,
            lengthBeats = lenBeats,
            mute = false,
            customName = "PAT ${activePatternIndex + 1}"
        )
        timelinePatternClips = timelinePatternClips + newClip
        commandHistory.push(
            com.example.core.LambdaUndoCommand(
                label = "Send Pattern to Timeline",
                undoAction = { timelinePatternClips = timelinePatternClips.filterNot { it.clipId == newClip.clipId } },
                redoAction = { timelinePatternClips = timelinePatternClips + newClip }
            )
        )
        commandHistoryVersion = commandHistory.version
        triggerAutoSave()
        Toast.makeText(context, "PAT ${activePatternIndex + 1} enviado para Timeline!", Toast.LENGTH_SHORT).show()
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

    fun applyLoadedProjectData(
        data: com.example.project.ProjectData,
        prefetchedWaveforms: Map<Int, FloatArray>? = null
    ) {
        masterVolume = data.metadata.masterVolume
        projectBpm = data.metadata.bpm
        val padMap = data.pads.associateBy { it.padIndex }
        for (i in 0 until NativeEngine.NUM_PADS) {
            val p = padMap[i]
            if (p != null) {
                val wf = when {
                    prefetchedWaveforms != null && prefetchedWaveforms.containsKey(i) -> prefetchedWaveforms[i] ?: FloatArray(0)
                    p.waveformPeaks.isNotEmpty() -> p.waveformPeaks.toFloatArray()
                    p.isLoaded && NativeEngine.isAvailable ->
                        NativeEngine.getWaveformPeaks(i, 48)?.takeIf { it.isNotEmpty() } ?: FloatArray(0)
                    else -> FloatArray(0)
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
        // LaunchedEffect(patternBank, activePatternIndex, timelinePatternClips, timelineAutomationClips, timelineLanes, timelineTracks)
        // handles TimelineArrangementSync.syncToNative automatically — avoiding duplicate sync work on open.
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
            val isHeavy = withContext(Dispatchers.IO) { ProjectManager.isHeavyProject(entry.dir) }
            val spinnerJob = if (isHeavy) {
                isProjectLoading = true
                projectLoadingProgress = 0.15f
                projectLoadingText = "Loading ${entry.name}..."
                null
            } else {
                launch {
                    delay(450L)
                    projectLoadingProgress = 0.25f
                    projectLoadingText = "Loading ${entry.name}..."
                    isProjectLoading = true
                }
            }
            val res = ProjectManager.loadProject(
                context = context,
                projectDir = entry.dir,
                targetSampleRate = if (sampleRate > 0) sampleRate else 48000,
                onProgress = { p, s ->
                    if (isProjectLoading) {
                        projectLoadingProgress = p
                        projectLoadingText = s
                    }
                }
            )
            res.onSuccess { data ->
                val peaksMap = withContext(Dispatchers.IO) {
                    if (!NativeEngine.isAvailable) emptyMap()
                    else buildMap(data.pads.size) {
                        for (p in data.pads) {
                            if (p.isLoaded) {
                                val pk = NativeEngine.getWaveformPeaks(p.padIndex, 48)
                                if (pk != null && pk.isNotEmpty()) put(p.padIndex, pk)
                            }
                        }
                    }
                }
                spinnerJob?.cancel()
                applyLoadedProjectData(data, peaksMap)
                activeProjectId = entry.id
                saveCurrentProjectSync()
                withContext(Dispatchers.Main) {
                    projectRefreshKey++
                    Toast.makeText(context, "Loaded: ${entry.name}", Toast.LENGTH_SHORT).show()
                }
            }.onFailure { err ->
                spinnerJob?.cancel()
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

    // Custom Wallpaper Picker using zero-permission Android Photo Picker
    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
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

    // Custom Render Output Folder Picker (persisted SAF tree URI)
    val renderFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val label = Uri.decode(treeUri.lastPathSegment ?: "Pasta selecionada")
                .substringAfterLast(':')
                .substringAfterLast('/')
                .ifBlank { "Pasta selecionada" }
            aux.customRenderTreeUri = treeUri.toString()
            aux.customRenderDirLabel = label
            aux.renderFolderPrefs.edit()
                .putString("render_tree_uri", treeUri.toString())
                .putString("render_tree_label", label)
                .apply()
            Toast.makeText(context, "Pasta de render definida: $label", Toast.LENGTH_SHORT).show()
        }
    }

    // Custom In-App Screen Recording Output Folder Picker (persisted SAF tree URI)
    val recFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val label = Uri.decode(treeUri.lastPathSegment ?: "Pasta selecionada")
                .substringAfterLast(':')
                .substringAfterLast('/')
                .ifBlank { "Pasta selecionada" }
            com.example.media.InAppScreenRecorder.saveOutputFolder(context, treeUri.toString(), label)
            inAppRecConfig = inAppRecConfig.copy(
                outputTreeUri = treeUri.toString(),
                outputDirLabel = label
            )
            Toast.makeText(context, "Pasta de gravação definida: $label", Toast.LENGTH_SHORT).show()
        }
    }

    // Local runtime helper to load a decoded WAV File directly into a Pad or Timeline
    val loadImportedFileToDestination: (File, MediaImportDestination, Int) -> Unit = { file, dest, padIdx ->
        if (file !in aux.recentImportedFiles) aux.recentImportedFiles.add(0, file)
        if (dest == MediaImportDestination.TRAY_ONLY) {
            Toast.makeText(context, "Pronto! Segure e arraste para SAMPLE, SEQUENCE ou TIMELINE.", Toast.LENGTH_SHORT).show()
        } else if (dest == MediaImportDestination.PAD_EDITOR || dest == MediaImportDestination.SEQUENCE) {
            val targetTab = if (dest == MediaImportDestination.SEQUENCE) 1 else 0
            coroutineScope.launch {
                val targetRate = if (sampleRate > 0) sampleRate else 48000
                AudioDecoder.decodeAudioFile(file, targetRate).onSuccess { dec ->
                    if (NativeEngine.loadSample(padIdx, dec.directBuffer, dec.frames, dec.sampleRate)) {
                        NativeEngine.setSynfonexEnabled(padIdx, false)
                        pads[padIdx] = (pads[padIdx] ?: PadUiModel(padIdx)).copy(
                            isLoaded = true,
                            name = dec.name,
                            durationSec = dec.durationSec,
                            waveform = dec.waveform,
                            isSynfonex = false
                        )
                        selectedPadIndex = padIdx
                        activePadBank = padIdx / 16
                        activeBottomTab = targetTab
                        triggerAutoSave()
                        val tabName = if (targetTab == 1) "SEQUENCE" else "SAMPLE"
                        Toast.makeText(context, "Carregado no ${padSymbolLabel(padIdx)} ($tabName)", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure { err ->
                    Toast.makeText(context, "Erro ao carregar: ${err.message}", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            val usedIndices = timelineTracks.filter { it.isLoaded }.map { it.trackIndex }.toSet()
            val slotIdx = (0 until NativeEngine.MAX_TIMELINE_TRACKS).firstOrNull { it !in usedIndices }
            if (slotIdx != null) {
                coroutineScope.launch {
                    val targetRate = if (sampleRate > 0) sampleRate else 48000
                    AudioDecoder.decodeAudioFile(file, targetRate).onSuccess { dec ->
                        if (NativeEngine.loadTimelineClip(slotIdx, dec.directBuffer, dec.frames, dec.sampleRate)) {
                            val bpmRes = SmartBpmAnalyzer.analyze(dec.directBuffer, dec.frames, dec.sampleRate, false, context)
                            NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_START_BEAT, 0f)
                            NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, bpmRes.bpm)
                            NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_GAIN, 0.90f)
                            NativeEngine.setTimelineTrackParam(slotIdx, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                            val trackCfg = TimelineTrackConfig(
                                trackIndex = slotIdx,
                                name = dec.name,
                                fileName = file.name,
                                detectedBpm = bpmRes.bpm,
                                bpmConfidence = bpmRes.confidence,
                                sourceBpm = bpmRes.bpm,
                                startBeat = 0f,
                                gain = 0.90f,
                                mute = false,
                                stretchEnabled = true,
                                isLoaded = true,
                                durationSec = dec.durationSec,
                                laneIndex = slotIdx.coerceIn(0, (timelineLanes.size - 1).coerceAtLeast(7)),
                                waveformPeaks = dec.waveform.toList(),
                                sampleId = dec.sampleId
                            )
                            timelineTracks = (timelineTracks.filterNot { it.trackIndex == slotIdx } + trackCfg).sortedBy { it.trackIndex }
                            triggerAutoSave()
                            activeBottomTab = 3
                            Toast.makeText(context, "Carregado na Timeline (Faixa ${slotIdx + 1})", Toast.LENGTH_SHORT).show()
                        } else {
                            val msg = "Falha ao carregar clip na Timeline."
                            aux.importStatusMessage = msg
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    }.onFailure { err ->
                        val msg = "Erro ao enviar p/ Timeline: ${err.message ?: "formato não suportado"}"
                        aux.importStatusMessage = msg
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                }
            } else {
                Toast.makeText(context, "Limite da Timeline atingido", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Local Video -> WAV Extraction Launcher (for IMPORT tab)
    val videoImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val dest = aux.pendingImportVideoDest
            val targetPad = selectedPadIndex
            coroutineScope.launch {
                aux.importBusy = true
                aux.importProgress = 0.05f
                aux.importStatusMessage = "Extraindo áudio do vídeo..."
                val res = withContext(Dispatchers.IO) {
                    MediaVideoImportHelper.extractAudioToWav(context, uri) { p ->
                        aux.importProgress = p
                    }
                }
                aux.importBusy = false
                res.onSuccess { wavFile ->
                    aux.importProgress = 1f
                    aux.importStatusMessage = "Extraído: ${wavFile.name}"
                    loadImportedFileToDestination(wavFile, dest, targetPad)
                }.onFailure { err ->
                    aux.importProgress = 0f
                    aux.importStatusMessage = err.message ?: "Erro ao extrair áudio"
                }
            }
        }
    }

    // Runtime RECORD_AUDIO permission launcher for Empty Pad MIC Quick-Record
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pIdx = aux.quickRecTargetPad ?: selectedPadIndex
        if (granted) {
            val res = aux.quickMicRecorder.startRecording(if (sampleRate > 0) sampleRate else 48000)
            if (res.isSuccess) {
                aux.isQuickMicRecActive = true
                Toast.makeText(context, "Gravando MIC no Pad ${pIdx + 1}...", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, res.exceptionOrNull()?.message ?: "Erro no microfone", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "Permissão de microfone negada", Toast.LENGTH_SHORT).show()
        }
    }

    // Async BPM & Key badge analysis for visible browser entries
    LaunchedEffect(browserEntries) {
        val audioEntries = browserEntries.filter { it.fileType == BrowserFileType.AUDIO }.take(24)
        withContext(Dispatchers.IO) {
            audioEntries.forEach { entry ->
                val k = SampleInfoAnalyzer.entryKey(entry)
                if (aux.browserSampleBadges.containsKey(k)) return@forEach
                val badge = SampleInfoAnalyzer.getCached(k)
                    ?: SampleInfoAnalyzer.parseFilenameBadge(entry.name)
                    ?: SampleInfoAnalyzer.analyzeEntry(context, entry)
                if (badge != null) {
                    withContext(Dispatchers.Main) {
                        aux.browserSampleBadges[k] = badge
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
            val targetDacRate = if (newInfo.isUsbDac) {
                com.example.audio.AudioRouteClassifier.selectBitPerfectSampleRate(
                    newInfo.supportedSampleRates,
                    newInfo.sampleRate
                )
            } else 0
            val activeBitPerfect = latestBitPerfectUsbEnabled && newInfo.isUsbDac
            NativeEngine.setBitPerfectMode(activeBitPerfect, targetDacRate)
            val streamRate = if (activeBitPerfect && targetDacRate > 0) targetDacRate else newInfo.sampleRate
            NativeEngine.setAudioDefaults(streamRate, newInfo.framesPerBurst)
            if (shouldReopenStream && isEngineRunning && NativeEngine.isAvailable) {
                coroutineScope.launch(Dispatchers.IO) {
                    val reopened = NativeEngine.restartStream(streamRate, newInfo.framesPerBurst)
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
            val targetDacRate = if (liveRouteInfo.isUsbDac) {
                com.example.audio.AudioRouteClassifier.selectBitPerfectSampleRate(
                    liveRouteInfo.supportedSampleRates,
                    liveRouteInfo.sampleRate
                )
            } else 0
            val activeBitPerfect = bitPerfectUsbEnabled && liveRouteInfo.isUsbDac
            NativeEngine.setBitPerfectMode(activeBitPerfect, targetDacRate)
            val streamRate = if (activeBitPerfect && targetDacRate > 0) targetDacRate else liveRouteInfo.sampleRate
            NativeEngine.setAudioDefaults(streamRate, liveRouteInfo.framesPerBurst)
        }
        onDispose {
            routeMonitor.stop()
        }
    }

    // Koala-style fast startup: check disk, start engine & load saved project in parallel with phase timing logs
    LaunchedEffect(autoStartEngine) {
        val tLaunch = android.os.SystemClock.elapsedRealtime()
        val minSplashMs = 550L
        try {
            val hasSaved = if (autoStartEngine) withContext(Dispatchers.IO) { ProjectManager.hasSavedProject(context) } else false
            val initialRate = if (sampleRate > 0) sampleRate else 48000
            android.util.Log.d("StartupPerf", "check_saved_ms=${android.os.SystemClock.elapsedRealtime() - tLaunch} hasSaved=$hasSaved")

            if (autoStartEngine && hasSaved) {
                val defaultDir = withContext(Dispatchers.IO) { ProjectManager.getDefaultProjectDir(context) }
                val isHeavy = withContext(Dispatchers.IO) { ProjectManager.isHeavyProject(defaultDir) }
                // Koala-style instant reopen: show loading progress HUD immediately ONLY for heavy projects;
                // light projects stay on the clean centered ZamPLER splash unless loading exceeds 1.2s.
                val spinnerJob = if (isHeavy) {
                    isProjectLoading = true
                    projectLoadingProgress = 0.08f
                    projectLoadingText = "Restoring heavy project..."
                    null
                } else {
                    launch {
                        delay(1200L)
                        projectLoadingProgress = 0.35f
                        projectLoadingText = "Restoring project..."
                        isProjectLoading = true
                    }
                }
                val (started, loadRes) = kotlinx.coroutines.coroutineScope {
                    val startDef = async(Dispatchers.IO) {
                        if (NativeEngine.isAvailable) {
                            val tEng = android.os.SystemClock.elapsedRealtime()
                            val (hwRate, hwBurst) = routeMonitor.queryHardwareConfig()
                            NativeEngine.setAudioDefaults(hwRate, hwBurst)
                            val ok = NativeEngine.start()
                            android.util.Log.d("StartupPerf", "engine_start_ms=${android.os.SystemClock.elapsedRealtime() - tEng} ok=$ok")
                            ok
                        } else false
                    }
                    val loadDef = async(Dispatchers.IO) {
                        ProjectManager.loadProject(
                            context = context,
                            projectDir = defaultDir,
                            targetSampleRate = initialRate,
                            onProgress = { prog, text ->
                                if (isProjectLoading) {
                                    projectLoadingProgress = prog
                                    projectLoadingText = text
                                }
                            },
                            onMetadataReady = { partialData ->
                                coroutineScope.launch(Dispatchers.Main.immediate) {
                                    android.util.Log.d("StartupPerf", "metadata_ui_applied_ms=${android.os.SystemClock.elapsedRealtime() - tLaunch}")
                                    applyLoadedProjectData(partialData, null)
                                }
                            }
                        )
                    }
                    Pair(startDef.await(), loadDef.await())
                }
                val peaksMap = withContext(Dispatchers.IO) {
                    val data = loadRes.getOrNull() ?: return@withContext emptyMap()
                    if (!NativeEngine.isAvailable) return@withContext emptyMap()
                    buildMap(data.pads.size) {
                        for (p in data.pads) {
                            if (p.isLoaded && p.waveformPeaks.isEmpty()) {
                                val pk = NativeEngine.getWaveformPeaks(p.padIndex, 48)
                                if (pk != null && pk.isNotEmpty()) put(p.padIndex, pk)
                            }
                        }
                    }
                }
                spinnerJob?.cancel()
                isEngineRunning = started
                if (started) {
                    sampleRate = NativeEngine.getSampleRate()
                    bufferSize = NativeEngine.getBufferSize()
                }
                loadRes.onSuccess { data ->
                    applyLoadedProjectData(data, peaksMap)
                }
                isProjectLoading = false
                android.util.Log.d("StartupPerf", "startup_complete_ms=${android.os.SystemClock.elapsedRealtime() - tLaunch}")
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
            val elapsedMs = android.os.SystemClock.elapsedRealtime() - tLaunch
            if (elapsedMs < minSplashMs) {
                delay(minSplashMs - elapsedMs)
            }
        } finally {
            isProjectLoading = false
            showStartupSplash = false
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
        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_BYPASS_MASTER_FX, if (t.bypassMasterFx) 1f else 0f)
        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_MIXER_CH, (t.mixerTrack - 1).toFloat())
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

    val consolidateTimelineClipAction: (TimelinePatternClip, ConsolidationMode) -> Unit = { clip, mode ->
        val opts = MasterTimelineCommitter.resolveConsolidationOptions(mode)
        TimelineArrangementSync.syncToNative(
            patternBank = patternBank,
            patternClips = timelinePatternClips,
            lanes = timelineLanes,
            audioTracks = timelineTracks,
            automationClips = timelineAutomationClips
        )
        val sr = sampleRate.coerceAtLeast(48000)
        val targetSlot = timelineTracks.firstOrNull { !it.isLoaded }?.trackIndex
            ?: (NativeEngine.MAX_TIMELINE_TRACKS - 1)
        val isDirectMaster = (mode == ConsolidationMode.WITH_MASTER_FX)
        coroutineScope.launch {
            val outDir = ProjectManager.getDefaultProjectDir(context).apply { mkdirs() }
            val fileName = "consolidated_p${clip.patternIndex + 1}_${clip.clipId.take(6)}.wav"
            val outFile = File(outDir, fileName)
            val renderedOk = withContext(Dispatchers.IO) {
                NativeEngine.renderPatternToFile(
                    slotIdx = clip.patternIndex,
                    filePath = outFile.absolutePath,
                    format = NativeEngine.RENDER_FMT_WAV16,
                    includeInsertsAndSends = opts.includeInserts || opts.includeSends,
                    includeMasterFx = opts.includeMasterFx,
                    targetSampleRate = sr,
                    tailSeconds = 0.0f
                )
            }
            if (!renderedOk || !outFile.exists()) {
                Toast.makeText(context, "Pattern P${clip.patternIndex + 1} vazia ou falha ao consolidar", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val decodedRes = withContext(Dispatchers.IO) {
                AudioDecoder.decodeAudioFile(outFile, sr)
            }
            decodedRes.onSuccess { dec ->
                NativeEngine.loadTimelineClip(targetSlot, dec.directBuffer, dec.frames, dec.sampleRate)
                val durSec = (dec.frames.toFloat() / dec.sampleRate.toFloat()).coerceAtLeast(0.1f)
                val updatedTrack = (timelineTracks.firstOrNull { it.trackIndex == targetSlot }
                    ?: TimelineTrackConfig(trackIndex = targetSlot)).copy(
                    name = if (clip.customName.isNotBlank()) clip.customName else "P${clip.patternIndex + 1} (${mode.name})",
                    fileName = fileName,
                    detectedBpm = projectBpm,
                    sourceBpm = projectBpm,
                    startBeat = clip.startBeat,
                    lengthBeats = clip.lengthBeats,
                    gain = 1.0f,
                    pan = 0.0f,
                    mute = false,
                    solo = false,
                    stretchEnabled = false,
                    isLoaded = true,
                    durationSec = durSec,
                    laneIndex = clip.laneIndex,
                    trimStartNorm = 0f,
                    trimEndNorm = 1f,
                    unrouted = true,
                    bypassMasterFx = isDirectMaster,
                    sampleId = "tl_$targetSlot",
                    waveformPeaks = dec.waveform.toList()
                )
                timelineTracks = timelineTracks.map { if (it.trackIndex == targetSlot) updatedTrack else it }
                timelinePatternClips = timelinePatternClips.map { if (it.clipId == clip.clipId) it.copy(mute = true) else it }
                syncTrackToNative(updatedTrack)
                TimelineArrangementSync.syncToNative(
                    patternBank = patternBank,
                    patternClips = timelinePatternClips,
                    lanes = timelineLanes,
                    audioTracks = timelineTracks,
                    automationClips = timelineAutomationClips
                )
                triggerAutoSave()
                val label = if (isDirectMaster) "DIRETO (Master baked • sem canal)" else "SEM CANAL (Canal FX baked)"
                Toast.makeText(context, "Consolidado na Timeline: $label", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Erro ao carregar áudio consolidado: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val consolidatePatternToPadAction: (Int, ConsolidationMode, Int, Boolean) -> Unit = { slotIdx, mode, rawPadIdx, cutTail ->
        val opts = MasterTimelineCommitter.resolveConsolidationOptions(mode)
        TimelineArrangementSync.syncToNative(
            patternBank = patternBank,
            patternClips = timelinePatternClips,
            lanes = timelineLanes,
            audioTracks = timelineTracks,
            automationClips = timelineAutomationClips
        )
        val sr = sampleRate.coerceAtLeast(48000)
        val targetPadIdx = rawPadIdx.coerceIn(0, NativeEngine.NUM_PADS - 1)
        coroutineScope.launch {
            val existingBefore = pads[targetPadIdx] ?: PadUiModel(targetPadIdx)
            val forceLoop = cutTail || existingBefore.mode == PadMode.LOOP
            val bounceResult = withContext(Dispatchers.IO) {
                NativeEngine.consolidatePatternToPadWithMipmap(
                    slotIdx = slotIdx,
                    targetPadIdx = targetPadIdx,
                    includeInsertsAndSends = opts.includeInserts || opts.includeSends,
                    includeMasterFx = opts.includeMasterFx,
                    targetSampleRate = sr,
                    tailMs = if (cutTail) 0f else 250f,
                    maxTailFlushMs = if (cutTail) 0f else 2000f,
                    preserveLoopMode = forceLoop
                )
            }
            if (bounceResult != null && bounceResult.frames > 0) {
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
                    name = "P${slotIdx + 1} (${if (cutTail) "LOOP" else mode.name})",
                    durationSec = durSec,
                    waveform = bounceResult.peaks256,
                    mode = if (forceLoop) PadMode.LOOP else existing.mode,
                    waveformVersion = existing.waveformVersion + 1
                )
                selectedPadIndex = targetPadIdx
                triggerAutoSave()
                val loopTag = if (cutTail) " • LOOP EXATO" else " • COM TAIL"
                val msg = "P${slotIdx + 1} (${mode.name})$loopTag -> ${padSymbolLabel(targetPadIdx)}"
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
                consolidatePatternToPadAction(slotIdx, mode, dest.padIndex, true)
            }
        }
    }

    val commitCapturedPerformance: (com.example.audio.MasterEventLog) -> Unit = { capturedLog ->
        val shouldCommitNotes = playbackSongMode
        val hasNotesToCommit = shouldCommitNotes && capturedLog.noteEvents.isNotEmpty()
        val hasAutoToCommit = capturedLog.automationEvents.isNotEmpty()
        if (hasNotesToCommit || hasAutoToCommit) {
            val activeRecQuant = NativeEngine.getRecQuantizeMode()
            val commitRes = MasterTimelineCommitter.commitEventsToTimeline(
                patternBank = patternBank,
                preferredPatternIndex = activePatternIndex,
                timelinePatternClips = timelinePatternClips,
                timelineAutomationClips = timelineAutomationClips,
                timelineLanes = timelineLanes,
                log = capturedLog,
                autoQuantize = activeRecQuant != NativeEngine.REC_QUANT_FREE,
                originBeat = liveRecStartBeat,
                quantizeMode = activeRecQuant,
                commitNotes = shouldCommitNotes,
                snapBeatsOverride = null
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
            val msg = if (shouldCommitNotes) {
                "Gravado na Timeline: ${capturedLog.noteEvents.size} MIDI • ${capturedLog.automationEvents.size} Auto"
            } else {
                "Pattern loop gravado • ${capturedLog.automationEvents.size} Auto salvas"
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val startLiveRecordNow: () -> Unit = {
        NativeEngine.setRecording(true)
        seqIsRecording = true
        liveRecStartBeat = if (NativeEngine.isPlaying()) NativeEngine.getTimelinePlayheadBeat().coerceAtLeast(0f) else timelinePlayheadBeat.coerceAtLeast(0f)
        liveRecordedNotes = emptyList()
        liveRecordedAutomations = emptyList()
        lastLiveRecVersion = -1
        if (!masterCaptureSession.isRecording) {
            masterCaptureSession.start(
                cfg = masterRecorderConfig,
                projectBpm = projectBpm,
                startBeat = liveRecStartBeat,
                playheadBeatSupplier = {
                    if (NativeEngine.isPlaying()) NativeEngine.getTimelinePlayheadBeat() else -1f
                }
            )
        }
    }

    val launchWithOptionalCountIn: (Boolean, () -> Unit) -> Unit = { useCountIn, onReady ->
        if (!useCountIn) {
            onReady()
        } else {
            recCountdownJob?.cancel()
            recCountdownJob = coroutineScope.launch {
                try {
                    for (sec in 3 downTo 1) {
                        recCountdownSec = sec
                        delay(1000L)
                    }
                    recCountdownSec = 0
                    onReady()
                } finally {
                    recCountdownSec = 0
                }
            }
        }
    }

    val handleToggleLiveRecord: () -> Unit = {
        if (recCountdownSec > 0) {
            recCountdownJob?.cancel()
            recCountdownSec = 0
            Toast.makeText(context, "Contagem cancelada", Toast.LENGTH_SHORT).show()
        } else if (!seqIsRecording) {
            launchWithOptionalCountIn(recCountIn3sEnabled || masterRecorderConfig.countIn3s) {
                startLiveRecordNow()
            }
        } else {
            NativeEngine.setRecording(false)
            seqIsRecording = false
            if (masterCaptureSession.isRecording && !isMasterRecording) {
                val log = masterCaptureSession.stop()
                liveRecordedNotes = emptyList()
                liveRecordedAutomations = emptyList()
                commitCapturedPerformance(log)
            }
        }
    }

    val startMasterRecNow: (MasterRecorderConfig) -> Unit = { cfg ->
        masterRecorderConfig = cfg
        liveRecStartBeat = if (NativeEngine.isPlaying()) NativeEngine.getTimelinePlayheadBeat().coerceAtLeast(0f) else timelinePlayheadBeat.coerceAtLeast(0f)
        liveRecordedNotes = emptyList()
        liveRecordedAutomations = emptyList()
        lastLiveRecVersion = -1
        masterCaptureSession.start(
            cfg = cfg,
            projectBpm = projectBpm,
            startBeat = liveRecStartBeat,
            playheadBeatSupplier = {
                if (NativeEngine.isPlaying()) NativeEngine.getTimelinePlayheadBeat() else -1f
            }
        )
        isMasterRecording = true
        seqIsRecording = true
        NativeEngine.setRecording(true)
        NativeEngine.startMasterRecording(masterTempRawFile.absolutePath, cfg.recordMasterBus)
        Toast.makeText(context, "M-REC ativo: gravando Master, MIDI & Automações ao vivo", Toast.LENGTH_SHORT).show()
    }

    val handleStartMasterRec: (MasterRecorderConfig) -> Unit = { cfg ->
        if (recCountdownSec > 0) {
            recCountdownJob?.cancel()
            recCountdownSec = 0
        }
        masterRecorderConfig = cfg
        if (cfg.countIn3s != recCountIn3sEnabled) {
            recCountIn3sEnabled = cfg.countIn3s
            themeStore.saveRecCountIn3sEnabled(cfg.countIn3s)
        }
        launchWithOptionalCountIn(cfg.countIn3s || recCountIn3sEnabled) {
            startMasterRecNow(cfg)
        }
    }

    val handleStopMasterRecAndExport: (MasterExportFormat) -> Unit = { fmt ->
        masterExportFormat = fmt
        isMasterRecording = false
        seqIsRecording = false
        NativeEngine.setRecording(false)
        val capturedLog = masterCaptureSession.stop()
        val activeRecQuant = NativeEngine.getRecQuantizeMode()
        val commitToTimeline = playbackSongMode
        val commitRes = MasterTimelineCommitter.commitEventsToTimeline(
            patternBank = patternBank,
            preferredPatternIndex = activePatternIndex,
            timelinePatternClips = timelinePatternClips,
            timelineAutomationClips = timelineAutomationClips,
            timelineLanes = timelineLanes,
            log = capturedLog,
            autoQuantize = activeRecQuant != NativeEngine.REC_QUANT_FREE && masterRecorderConfig.autoQuantizeEvents,
            originBeat = liveRecStartBeat,
            quantizeMode = activeRecQuant,
            commitNotes = commitToTimeline,
            snapBeatsOverride = null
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
                    val cutForLoop = masterRecorderConfig.consolidateTarget == com.example.audio.MasterConsolidateTarget.PADS
                    ok = NativeEngine.renderOfflineToFileEx(
                        filePath = outFile.absolutePath,
                        mode = if (commitRes.updatedPatternClips.isNotEmpty()) NativeEngine.RENDER_MODE_TIMELINE else NativeEngine.RENDER_MODE_PATTERN,
                        format = fmt.nativeFmt,
                        targetSampleRate = sr,
                        interpolationMode = NativeEngine.INTERP_SINC512,
                        oversampleFactor = 1,
                        tailMode = if (cutForLoop) NativeEngine.TAIL_CUT else NativeEngine.TAIL_LEAVE,
                        tailSeconds = if (cutForLoop) 0.0f else 1.0f,
                        ditherEnabled = true,
                        normalize = true,
                        includeMasterFx = true,
                        repeatCount = 1
                    )
                }
                ok
            }
            val target = masterRecorderConfig.consolidateTarget
            if (exported && outFile.exists() && target != com.example.audio.MasterConsolidateTarget.NONE) {
                val dest = if (target == com.example.audio.MasterConsolidateTarget.TIMELINE) {
                    MediaImportDestination.TIMELINE
                } else {
                    MediaImportDestination.PAD_EDITOR
                }
                val targetPad = (0 until NativeEngine.NUM_PADS).firstOrNull { pads[it]?.isLoaded != true } ?: selectedPadIndex
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    loadImportedFileToDestination(outFile, dest, targetPad)
                }
            } else if (exported && outFile.exists() && masterRecorderConfig.recordMasterBus) {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    recordSongFinishPrompt = RecordSongFinishPrompt(outFile.absolutePath, outFile.name)
                }
            }
            val msg = if (exported && outFile.exists()) {
                val suffix = if (target != com.example.audio.MasterConsolidateTarget.NONE) " → ${target.label}" else ""
                "Record Song salvo: Exports/${outFile.name}$suffix"
            } else {
                if (commitToTimeline) "Eventos & automações gravados na Timeline!" else "Pattern isolado salvo (use SEND TO TL para Timeline)."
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
                        val dstSlotObj = patternBank.getOrElse(target.index) { PatternSlotConfig(target.index) }
                        if (srcSlot != null) {
                            if (dstSlotObj.notes.isEmpty()) {
                                val cloned = srcSlot.copy(
                                    index = target.index,
                                    notes = srcSlot.notes.map { it.copy() }
                                )
                                commitPatternSlot(target.index, cloned, true)
                                selectPatternSlot(target.index)
                                Toast.makeText(context, "P${srcIdx + 1} -> P${target.index + 1}", Toast.LENGTH_SHORT).show()
                            } else {
                                patternDropPrompt = PatternDropPrompt(srcIdx, target.index)
                            }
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
                        withContext(Dispatchers.IO) {
                            NativeEngine.loadAndPlayPreview(dec.directBuffer, dec.frames, dec.sampleRate, previewLoop)
                        }
                        activePreviewName = entry.name
                        previewProgressNorm = 0f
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
                        withContext(Dispatchers.IO) {
                            NativeEngine.loadAndPlayPreview(dec.directBuffer, dec.frames, dec.sampleRate, previewLoop)
                        }
                        activePreviewName = "${entry.name} (${"%.0f".format(parsed.detectedBpm)} BPM)"
                        previewProgressNorm = 0f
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
                    val laneIdx = (targetInsert?.second ?: slotIdx).coerceIn(0, (timelineLanes.size - 1).coerceAtLeast(7))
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
                hoverTab == 1 -> {
                    loadBrowserEntryToPad(entry, selectedPadIndex, false)
                    activeBottomTab = 1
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
                val hyperFocusNow = com.example.core.PerformanceScheduler.isHyperFocusEnabled()
                val autoClipsSnap = timelineAutomationClips
                val prevPatVer = lastPatternVersion
                val activePatIdxSnap = activePatternIndex
                val activeTabSnap = activeBottomTab
                val pianoRollOpenSnap = showPianoRoll
                val settingsOpenSnap = showSettingsDialog
                val needPeakMeter = activeTabSnap == 2
                val needSeqPlayhead = activeTabSnap == 1 || pianoRollOpenSnap
                val needPadMask = (activeTabSnap == 0 || activeTabSnap == 1) && !pianoRollOpenSnap
                val needTimelineBeat = activeTabSnap == 3 || playbackSongMode || (seqIsRecording && activeTabSnap == 1)
                val needPatternPoll = !heavyGestureNow && (!hyperFocusNow || activeTabSnap == 1 || pianoRollOpenSnap || seqIsRecording)
                val needAutoEval = !heavyGestureNow && autoClipsSnap.isNotEmpty()
                val doSlowPoll = !heavyGestureNow && (slowTick % 8 == 0)
                val doPreviewPoll = (slowTick % 4 == 0) && (!hyperFocusNow || activeTabSnap == 4 || isPreviewPlaying)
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
                    val padMaskNow = if (needPadMask) NativeEngine.getActivePadPlaybackMask() else 0L
                    val stepF = if (engPlay && needSeqPlayhead) NativeEngine.getPlayheadStepFloat() else -1f
                    val beatNow = if (engPlay && needTimelineBeat) NativeEngine.getTimelinePlayheadBeat() else timelinePlayheadBeat
                    val activePatLenBeatsSnap = (patternBank.getOrElse(activePatIdxSnap) { PatternSlotConfig(activePatIdxSnap) }.lengthSteps / 4f).coerceAtLeast(1f)
                    val shouldEvalAutoNow = needAutoEval && com.example.core.PerformanceScheduler.shouldPollAutomation(engPlay, true)
                    val autoMap = if (shouldEvalAutoNow) {
                        val evalBeat = if (playbackSongMode) beatNow else (stepF.coerceAtLeast(0f) * 0.25f)
                        evaluateAutomationClipsMap(
                            clips = autoClipsSnap,
                            beat = evalBeat,
                            activePatternIndex = activePatIdxSnap,
                            isSongMode = playbackSongMode,
                            patternLengthBeats = activePatLenBeatsSnap
                        )
                    } else null

                    val patVer = if (needPatternPoll) NativeEngine.getPatternVersion() else prevPatVer
                    val capturedNotes = if (needPatternPoll && patVer != prevPatVer) PatternBankUtils.captureEngineNotes() else null

                    val prevPlayNow = if (doPreviewPoll) NativeEngine.isPreviewPlaying() else isPreviewPlaying
                    val prevNorm = if (doPreviewPoll && prevPlayNow) NativeEngine.getPreviewPositionNorm() else -1f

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
                        bpmVal = bpm,
                        padPlaybackMask = padMaskNow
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
                if (padPlaybackMask != snap.padPlaybackMask) padPlaybackMask = snap.padPlaybackMask

                if (snap.playing) {
                    val stepDeadband = if (pianoRollOpenSnap) 0.008f else 0.02f
                    if (snap.stepFloat >= 0f && abs(seqPlayheadFloat - snap.stepFloat) > stepDeadband) {
                        seqPlayheadFloat = snap.stepFloat
                    }
                    if (needTimelineBeat && abs(timelinePlayheadBeat - snap.beat) > 0.01f) {
                        timelinePlayheadBeat = snap.beat
                    }
                    if (snap.autos != null) {
                        val cur = liveAutomationValues
                        val changed = cur.size != snap.autos.size || snap.autos.any { (k, v) ->
                            val prevV = cur[k]
                            prevV == null || abs(prevV - v) > 0.015f
                        }
                        if (changed) {
                            liveAutomationValues = snap.autos
                        }
                    } else if (!heavyGestureNow && liveAutomationValues.isNotEmpty()) {
                        liveAutomationValues = emptyMap()
                    }
                } else {
                    if (abs(timelinePlayheadBeat - snap.beat) > 0.01f) timelinePlayheadBeat = snap.beat
                    if (liveAutomationValues.isNotEmpty()) liveAutomationValues = emptyMap()
                }

                if (snap.notes != null && snap.patVersion != lastPatternVersion) {
                    lastPatternVersion = snap.patVersion
                    if (activePatIdxSnap in patternBank.indices) {
                        val updated = patternBank.toMutableList()
                        updated[activePatIdxSnap] = updated[activePatIdxSnap].copy(index = activePatIdxSnap, notes = snap.notes)
                        patternBank = updated
                    }
                }

                if (isPreviewPlaying != snap.prevPlaying) isPreviewPlaying = snap.prevPlaying
                if (snap.prevPos >= 0f && abs(previewProgressNorm - snap.prevPos) > 0.02f) {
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
        LocalLiveAutomationValues provides liveAutomationValues,
        LocalGraphicsSettings provides aux.graphicsSettings
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(visuals.bgPrimary)
            .xperiaChromeBackdrop(visuals.isSkeuomorphic)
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
                paused = hyperFocusEnabled || com.example.core.PerformanceScheduler.shouldPauseAnimatedBackground(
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
                        recQuantizeMode = aux.recQuantizeMode,
                        onSelectRecQuantizeMode = { q ->
                            aux.recQuantizeMode = q
                            aux.themePrefsStore.saveRecQuantizeMode(q)
                            NativeEngine.setRecQuantizeMode(q)
                            masterRecorderConfig = masterRecorderConfig.copy(autoQuantizeEvents = q != NativeEngine.REC_QUANT_FREE)
                        },
                        onUpdateMasterRecorderConfig = { cfg ->
    masterRecorderConfig = cfg
    if (cfg.countIn3s != recCountIn3sEnabled) {
        recCountIn3sEnabled = cfg.countIn3s
        themeStore.saveRecCountIn3sEnabled(cfg.countIn3s)
    }
},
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
                        peakLevel = peakLevel,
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
                        canUndo = seqUndoStack.isNotEmpty() || (commandHistoryVersion >= 0 && commandHistory.canUndo),
                        canRedo = seqRedoStack.isNotEmpty() || (commandHistoryVersion >= 0 && commandHistory.canRedo),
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
                                val next = toggleSnapForTab(modularLayoutState, activeLayoutTab)
                                modularLayoutState = next
                                modularLayoutStore.save(next)
                            },
                            onToggleVectorscope = {
                                val next = toggleVectorscopeWidget(modularLayoutState)
                                modularLayoutState = next
                                modularLayoutStore.save(next)
                            },
                            onToggleOscilloscope = {
                                val next = toggleOscilloscopeWidget(modularLayoutState)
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
                                        playheadTick = seqPlayheadFloat.toDouble() * 2.0,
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
                                        val prevUi = pads[idx]
                                        NativeEngine.clearPad(idx)
                                        NativeEngine.resetPadEq(idx)
                                        pads[idx] = PadUiModel(idx, isLoaded = false, name = "EMPTY")
                                        if (prevUi != null && prevUi.isLoaded) {
                                            commandHistory.push(
                                                com.example.core.LambdaUndoCommand(
                                                    label = "Clear Pad ${padSymbolLabel(idx)}",
                                                    undoAction = { pads[idx] = prevUi },
                                                    redoAction = {
                                                        NativeEngine.clearPad(idx)
                                                        pads[idx] = PadUiModel(idx, isLoaded = false, name = "EMPTY")
                                                    }
                                                )
                                            )
                                            commandHistoryVersion = commandHistory.version
                                        }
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
                                    },
                                    isCopyArmActive = effectiveCopyMode,
                                    isMultiDeleteActive = deletePadMode,
                                    multiDeleteCount = deleteSelectedPads.size,
                                    onToggleCopyArm = {
                                        copyPadMode = !copyPadMode
                                        if (copyPadMode) {
                                            deletePadMode = false
                                            deleteSelectedPads = emptySet()
                                        }
                                    },
                                    onToggleMultiDelete = {
                                        deletePadMode = !deletePadMode
                                        if (deletePadMode) {
                                            copyPadMode = false
                                            copyHoldActive = false
                                        } else {
                                            deleteSelectedPads = emptySet()
                                        }
                                    },
                                    onConfirmMultiDelete = {
                                        deleteSelectedPads.forEach { dIdx ->
                                            NativeEngine.clearPad(dIdx)
                                            NativeEngine.resetPadEq(dIdx)
                                            pads[dIdx] = PadUiModel(dIdx, isLoaded = false, name = "EMPTY")
                                        }
                                        deleteSelectedPads = emptySet()
                                        deletePadMode = false
                                        triggerAutoSave()
                                    }
                                )
                                }
                            }
                            val bankBarSlot: @Composable () -> Unit = {
                                EditableBankBarModule(
                                    panelId = ModularPanelId.BANK_BAR,
                                    layoutState = modularLayoutState,
                                    isEditMode = layoutEditMode,
                                    snapEnabled = modularLayoutState.snapEnabled,
                                    activeBank = activePadBank,
                                    loadedCounts = loadedCountsPerBank,
                                    highlightedBank = dragHighlightedBank,
                                    onBankBoundsChanged = { b, rect -> bankTabBounds[b] = rect },
                                    onSelectBank = { b ->
                                        activePadBank = b
                                        if (selectedPadIndex / 16 != b) selectedPadIndex = b * 16
                                    },
                                    onUpdateLayout = { next ->
                                        modularLayoutState = next
                                        modularLayoutStore.save(next)
                                    }
                                )
                            }
                            val padGridOnlySlot: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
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
                                            onEmptyPadLongPress = { emptyIdx ->
                                                selectedPadIndex = emptyIdx
                                                aux.quickRecTargetPad = emptyIdx
                                            },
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
                                            },
                                            activePlaybackMask = padPlaybackMask
                                        )
                                }
                            }

                            SamplePanelsContainer(
                                layoutState = modularLayoutState,
                                isEditMode = layoutEditMode,
                                onUpdateLayout = { next, syncPadsOnTop ->
                                    modularLayoutState = next
                                    if (syncPadsOnTop) {
                                        layoutPadsOnTop = next.padsOnTop
                                        layoutPrefs.edit().putBoolean("pads_on_top", next.padsOnTop).apply()
                                    }
                                    modularLayoutStore.save(next)
                                },
                                editorSlot = editorSlot,
                                bankBarSlot = bankBarSlot,
                                padGridOnlySlot = padGridOnlySlot
                            )
                        }
                        1 -> {
                            // SEQUENCE: Koala Transport + "Casinha" Pattern Blocks + PlayStation Bank + 4x4 Pad Grid
                            val loadedCountsPerBank = IntArray(4) { b ->
                                (b * 16 until (b + 1) * 16).count { pads[it]?.isLoaded == true }
                            }
                            val activeSlot = patternBank.getOrElse(activePatternIndex) { PatternSlotConfig(activePatternIndex) }
                            val seqSpec = modularLayoutState.specFor(ModularPanelId.SEQ_GRID)
                            val seqPadsSpec = modularLayoutState.specFor(ModularPanelId.SEQ_PADS)
                            val seqSnap = modularLayoutState.snapEnabledFor(WorkspaceLayoutTab.SEQUENCE)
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
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(visuals.accentSecondary.copy(alpha = 0.16f))
                                            .border(1.dp, visuals.accentSecondary, RoundedCornerShape(6.dp))
                                            .clickable { sendActivePatternToTimeline() }
                                            .padding(horizontal = 10.dp)
                                            .testTag("seq_send_to_timeline_btn"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "SEND TO TIMELINE",
                                            fontFamily = visuals.titleFont,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 9.sp,
                                            color = visuals.accentSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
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
                                    onUpdateMasterRecorderConfig = { cfg ->
    masterRecorderConfig = cfg
    if (cfg.countIn3s != recCountIn3sEnabled) {
        recCountIn3sEnabled = cfg.countIn3s
        themeStore.saveRecCountIn3sEnabled(cfg.countIn3s)
    }
},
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
                                    playheadBeat = if (playbackSongMode) timelinePlayheadBeat else (seqPlayheadFloat * 0.25f),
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
                                    snapEnabled = seqSnap,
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

                            EditableBankBarModule(
                                panelId = ModularPanelId.SEQ_BANK_BAR,
                                layoutState = modularLayoutState,
                                isEditMode = layoutEditMode,
                                snapEnabled = modularLayoutState.snapEnabledFor(WorkspaceLayoutTab.SEQUENCE),
                                activeBank = activePadBank,
                                loadedCounts = loadedCountsPerBank,
                                highlightedBank = dragHighlightedBank,
                                onBankBoundsChanged = { b, rect -> bankTabBounds[b] = rect },
                                onSelectBank = { b ->
                                    activePadBank = b
                                    if (selectedPadIndex / 16 != b) selectedPadIndex = b * 16
                                },
                                onUpdateLayout = { next ->
                                    modularLayoutState = next
                                    modularLayoutStore.save(next)
                                }
                            )

                            MagneticEditableModule(
                                panelId = ModularPanelId.SEQ_PADS,
                                spec = seqPadsSpec,
                                isEditMode = layoutEditMode,
                                snapEnabled = seqSnap,
                                canSwapVertical = false,
                                onSetSize = { w, h ->
                                    val next = setModularPanelSize(modularLayoutState, ModularPanelId.SEQ_PADS, w, h)
                                    modularLayoutState = next
                                    modularLayoutStore.save(next)
                                },
                                onSwapOrder = {},
                                onSetFreeOffset = { ox, oy ->
                                    val next = setModularPanelFreeOffset(modularLayoutState, ModularPanelId.SEQ_PADS, ox, oy)
                                    modularLayoutState = next
                                    modularLayoutStore.save(next)
                                },
                                modifier = seqPadsModifier
                            ) {
                                Column(modifier = Modifier.fillMaxSize()) {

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
                                            padSlotOrder = modularLayoutState.padSlotOrderFor(WorkspaceLayoutTab.SEQUENCE),
                                            padSizes = modularLayoutState.padSizesFor(WorkspaceLayoutTab.SEQUENCE),
                                            onPadEditReorder = { srcPad, dstSlot ->
                                                val next = reorderPadMagneticSlotForTab(modularLayoutState, WorkspaceLayoutTab.SEQUENCE, activePadBank * 16, srcPad, dstSlot)
                                                modularLayoutState = next
                                                modularLayoutStore.save(next)
                                            },
                                            onPadEditResize = { pIdx, newScale ->
                                                val next = resizePadInLayoutForTab(modularLayoutState, WorkspaceLayoutTab.SEQUENCE, pIdx, newScale)
                                                modularLayoutState = next
                                                modularLayoutStore.save(next)
                                            },
                                            activePlaybackMask = padPlaybackMask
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
                                playheadBeat = timelinePlayheadBeat,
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
                                    syncTrackToNative(updated)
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
                                    val removed = timelinePatternClips.firstOrNull { it.clipId == clipId }
                                    timelinePatternClips = timelinePatternClips.filterNot { it.clipId == clipId }
                                    if (removed != null) {
                                        commandHistory.push(
                                            com.example.core.LambdaUndoCommand(
                                                label = "Delete Pattern Clip",
                                                undoAction = { timelinePatternClips = timelinePatternClips + removed },
                                                redoAction = { timelinePatternClips = timelinePatternClips.filterNot { it.clipId == clipId } }
                                            )
                                        )
                                        commandHistoryVersion = commandHistory.version
                                    }
                                    triggerAutoSave()
                                },
                                onMakePatternClipUnique = handleMakePatternClipUnique,
                                onConsolidatePatternClip = { clip ->
                                    timelineConsolidateClipPrompt = clip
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
                                mixerChannels = mixerChannels,
                                onSnapModeChanged = { snap, pxPerBeat ->
                                    val qMode = MasterTimelineCommitter.timelineSnapToRecQuantMode(snap, pxPerBeat)
                                    timelineSnapBeats = if (snap == com.example.ui.components.TimelineSnap.NONE) 0f else MasterTimelineCommitter.recQuantModeToSnapBeats(qMode)
                                },
                                onAddLane = {
                                    val nextIdx = timelineLanes.size
                                    timelineLanes = timelineLanes + com.example.project.TimelineLaneConfig(
                                        laneIndex = nextIdx,
                                        name = "TRACK ${nextIdx + 1}",
                                        colorIndex = nextIdx % 8
                                    )
                                    triggerAutoSave()
                                },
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
                                favoriteKeys = aux.browserFavoriteKeys,
                                onToggleFavorite = { cat, key ->
                                    aux.browserFavStore.toggleFavorite(cat, key)
                                    aux.browserFavoriteKeys = aux.browserFavStore.allFavoriteKeys()
                                },
                                sampleBadges = aux.browserSampleBadges,
                                modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                        5 -> {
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
                                onPickWallpaper = {
                                    wallpaperPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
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
                                materialYouEnabled = materialYouEnabled,
                                materialYouSeed = extractedMaterialSeed,
                                onToggleMaterialYou = { enabled ->
                                    materialYouEnabled = enabled
                                    themeStore.saveMaterialYouEnabled(enabled)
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
                                customRenderDirLabel = aux.customRenderDirLabel,
                                onPickRenderFolder = { renderFolderPickerLauncher.launch(null) },
                                onClearRenderFolder = {
                                    aux.customRenderTreeUri = null
                                    aux.customRenderDirLabel = null
                                    aux.renderFolderPrefs.edit().remove("render_tree_uri").remove("render_tree_label").apply()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                        else -> {
                            ImportMediaTabContainer(
                                aux = aux,
                                context = context,
                                coroutineScope = coroutineScope,
                                selectedPadIndex = selectedPadIndex,
                                videoImportLauncher = videoImportLauncher,
                                onLoadFileToDestination = loadImportedFileToDestination,
                                onStartAudioDrag = { file, rootPos ->
                                    val dragEntry = BrowserEntry(
                                        name = file.name,
                                        fileType = BrowserFileType.AUDIO,
                                        extensionLabel = file.extension.uppercase().ifBlank { "WAV" },
                                        sizeBytes = file.length(),
                                        mimeType = "audio/*",
                                        uri = null,
                                        localFile = file
                                    )
                                    handleBrowserAudioDragStart(dragEntry, rootPos)
                                },
                                onAudioDragMove = handleBrowserAudioDragMove,
                                onAudioDragEnd = handleBrowserAudioDragEnd,
                                onAudioDragCancel = clearBrowserAudioDrag,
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
                if (activeBottomTab in 2..6) {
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
                                    onUpdateMasterRecorderConfig = { cfg ->
    masterRecorderConfig = cfg
    if (cfg.countIn3s != recCountIn3sEnabled) {
        recCountIn3sEnabled = cfg.countIn3s
        themeStore.saveRecCountIn3sEnabled(cfg.countIn3s)
    }
},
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
                                    peakLevel = peakLevel,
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
                                playheadBeat = timelinePlayheadBeat,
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
                                    syncTrackToNative(updated)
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
                                    timelineConsolidateClipPrompt = clip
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
                                mixerChannels = mixerChannels,
                                onSnapModeChanged = { snap, pxPerBeat ->
                                    val qMode = MasterTimelineCommitter.timelineSnapToRecQuantMode(snap, pxPerBeat)
                                    timelineSnapBeats = if (snap == com.example.ui.components.TimelineSnap.NONE) 0f else MasterTimelineCommitter.recQuantModeToSnapBeats(qMode)
                                },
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
                                favoriteKeys = aux.browserFavoriteKeys,
                                onToggleFavorite = { cat, key ->
                                    aux.browserFavStore.toggleFavorite(cat, key)
                                    aux.browserFavoriteKeys = aux.browserFavStore.allFavoriteKeys()
                                },
                                sampleBadges = aux.browserSampleBadges,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        } else if (activeBottomTab == 5) {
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
                                onPickWallpaper = {
                                    wallpaperPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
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
                                materialYouEnabled = materialYouEnabled,
                                materialYouSeed = extractedMaterialSeed,
                                onToggleMaterialYou = { enabled ->
                                    materialYouEnabled = enabled
                                    themeStore.saveMaterialYouEnabled(enabled)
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
                                customRenderDirLabel = aux.customRenderDirLabel,
                                onPickRenderFolder = { renderFolderPickerLauncher.launch(null) },
                                onClearRenderFolder = {
                                    aux.customRenderTreeUri = null
                                    aux.customRenderDirLabel = null
                                    aux.renderFolderPrefs.edit().remove("render_tree_uri").remove("render_tree_label").apply()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        } else {
                            ImportMediaTabContainer(
                                aux = aux,
                                context = context,
                                coroutineScope = coroutineScope,
                                selectedPadIndex = selectedPadIndex,
                                videoImportLauncher = videoImportLauncher,
                                onLoadFileToDestination = loadImportedFileToDestination,
                                onStartAudioDrag = { file, rootPos ->
                                    val dragEntry = BrowserEntry(
                                        name = file.name,
                                        fileType = BrowserFileType.AUDIO,
                                        extensionLabel = file.extension.uppercase().ifBlank { "WAV" },
                                        sizeBytes = file.length(),
                                        mimeType = "audio/*",
                                        uri = null,
                                        localFile = file
                                    )
                                    handleBrowserAudioDragStart(dragEntry, rootPos)
                                },
                                onAudioDragMove = handleBrowserAudioDragMove,
                                onAudioDragEnd = handleBrowserAudioDragEnd,
                                onAudioDragCancel = clearBrowserAudioDrag,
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
                                recQuantizeMode = aux.recQuantizeMode,
                                onSelectRecQuantizeMode = { q ->
                                    aux.recQuantizeMode = q
                                    aux.themePrefsStore.saveRecQuantizeMode(q)
                                    NativeEngine.setRecQuantizeMode(q)
                                    masterRecorderConfig = masterRecorderConfig.copy(autoQuantizeEvents = q != NativeEngine.REC_QUANT_FREE)
                                },
                                onUpdateMasterRecorderConfig = { cfg ->
    masterRecorderConfig = cfg
    if (cfg.countIn3s != recCountIn3sEnabled) {
        recCountIn3sEnabled = cfg.countIn3s
        themeStore.saveRecCountIn3sEnabled(cfg.countIn3s)
    }
},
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
                                peakLevel = peakLevel,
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
                                        },
                                        isCopyArmActive = effectiveCopyMode,
                                        isMultiDeleteActive = deletePadMode,
                                        multiDeleteCount = deleteSelectedPads.size,
                                        onToggleCopyArm = {
                                            copyPadMode = !copyPadMode
                                            if (copyPadMode) {
                                                deletePadMode = false
                                                deleteSelectedPads = emptySet()
                                            }
                                        },
                                        onToggleMultiDelete = {
                                            deletePadMode = !deletePadMode
                                            if (deletePadMode) {
                                                copyPadMode = false
                                                copyHoldActive = false
                                            } else {
                                                deleteSelectedPads = emptySet()
                                            }
                                        },
                                        onConfirmMultiDelete = {
                                            deleteSelectedPads.forEach { dIdx ->
                                                NativeEngine.clearPad(dIdx)
                                                NativeEngine.resetPadEq(dIdx)
                                                pads[dIdx] = PadUiModel(dIdx, isLoaded = false, name = "EMPTY")
                                            }
                                            deleteSelectedPads = emptySet()
                                            deletePadMode = false
                                            triggerAutoSave()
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
                                        onUpdateMasterRecorderConfig = { cfg ->
    masterRecorderConfig = cfg
    if (cfg.countIn3s != recCountIn3sEnabled) {
        recCountIn3sEnabled = cfg.countIn3s
        themeStore.saveRecCountIn3sEnabled(cfg.countIn3s)
    }
},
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
                                        playheadBeat = if (playbackSongMode) timelinePlayheadBeat else (seqPlayheadFloat * 0.25f),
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
                                    onEmptyPadLongPress = { emptyIdx ->
                                        selectedPadIndex = emptyIdx
                                        aux.quickRecTargetPad = emptyIdx
                                    },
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
                                    },
                                    activePlaybackMask = padPlaybackMask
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
                        recQuantizeMode = aux.recQuantizeMode,
                        onSelectRecQuantizeMode = { q ->
                            aux.recQuantizeMode = q
                            aux.themePrefsStore.saveRecQuantizeMode(q)
                            NativeEngine.setRecQuantizeMode(q)
                            masterRecorderConfig = masterRecorderConfig.copy(autoQuantizeEvents = q != NativeEngine.REC_QUANT_FREE)
                        },
                        onUpdateMasterRecorderConfig = { cfg ->
    masterRecorderConfig = cfg
    if (cfg.countIn3s != recCountIn3sEnabled) {
        recCountIn3sEnabled = cfg.countIn3s
        themeStore.saveRecCountIn3sEnabled(cfg.countIn3s)
    }
},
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
                        peakLevel = peakLevel,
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

            // Empty Pad Long-Press Quick-Record Popup (MIC vs MAIN/CANAL)
            aux.quickRecTargetPad?.let { targetIdx ->
                EmptyPadQuickRecordDialog(
                    targetIdx = targetIdx,
                    padLabel = padSymbolLabel(targetIdx),
                    aux = aux,
                    context = context,
                    sampleRate = sampleRate,
                    coroutineScope = coroutineScope,
                    micPermissionLauncher = micPermissionLauncher,
                    onLoadFileToPad = { wav, idx ->
                        loadImportedFileToDestination(wav, MediaImportDestination.PAD_EDITOR, idx)
                    }
                )
            }

            // ACTION_SEND Share Receiver Prompt Dialog
            pendingShareIntent?.let { shared ->
                SharedIntentPromptDialog(
                    shared = shared,
                    context = context,
                    selectedPadIndex = selectedPadIndex,
                    coroutineScope = coroutineScope,
                    onDismiss = { MainActivity.sharedIntentFlow.value = null },
                    onOpenImportTab = { activeBottomTab = 6 },
                    onLoadFileToDestination = loadImportedFileToDestination,
                    onShareUrlToImport = { rawText -> aux.pendingSharedUrl = rawText }
                )
            }

            PadSamplerFloatingOverlays(
                showPadActionBar = showPadActionBar,
                copyPadMode = copyPadMode,
                copyHoldActive = copyHoldActive,
                deletePadMode = deletePadMode,
                deleteSelectedPads = deleteSelectedPads,
                effectiveCopyMode = effectiveCopyMode,
                layoutEditMode = layoutEditMode,
                modularLayoutState = modularLayoutState,
                viewportWidthPx = viewportWidthPx,
                viewportHeightPx = viewportHeightPx,
                activeBottomTab = activeBottomTab,
                recCountdownSec = recCountdownSec,
                onDismissActionBar = { showPadActionBar = false },
                onSetCopyPadMode = { copyPadMode = it },
                onSetCopyHoldActive = { copyHoldActive = it },
                onSetDeletePadMode = { deletePadMode = it },
                onSetDeleteSelectedPads = { deleteSelectedPads = it },
                onBatchDeleteSelectedPads = handleBatchDeleteSelectedPads,
                onCancelCountdown = {
                    recCountdownJob?.cancel()
                    recCountdownSec = 0
                },
                onUpdateLayoutState = { next ->
                    modularLayoutState = next
                    modularLayoutStore.save(next)
                },
                graphicsSettings = aux.graphicsSettings
            )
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
            playheadStepFloat = seqPlayheadFloat,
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
            onPickWallpaper = {
                wallpaperPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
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
            iconOnlyUiEnabled = iconOnlyUiEnabled,
            onToggleIconOnlyUi = { enabled ->
                iconOnlyUiEnabled = enabled
                themeStore.saveIconOnlyUiEnabled(enabled)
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
                    val targetDacRate = if (audioRouteInfo.isUsbDac) {
                        com.example.audio.AudioRouteClassifier.selectBitPerfectSampleRate(
                            audioRouteInfo.supportedSampleRates,
                            hwRate
                        )
                    } else 0
                    val activeBitPerfect = bitPerfectUsbEnabled && audioRouteInfo.isUsbDac
                    NativeEngine.setBitPerfectMode(activeBitPerfect, targetDacRate)
                    NativeEngine.setAudioDefaults(
                        if (activeBitPerfect && targetDacRate > 0) targetDacRate else hwRate,
                        hwBurst
                    )
                    isEngineRunning = NativeEngine.start()
                }
            },
            bitPerfectUsbEnabled = bitPerfectUsbEnabled,
            isUsbDacConnected = audioRouteInfo.isUsbDac,
            usbSupportedRates = audioRouteInfo.supportedSampleRates,
            onToggleBitPerfectUsb = { enabled ->
                bitPerfectUsbEnabled = enabled
                themeStore.saveBitPerfectUsbEnabled(enabled)
                val targetDacRate = if (audioRouteInfo.isUsbDac) {
                    com.example.audio.AudioRouteClassifier.selectBitPerfectSampleRate(
                        audioRouteInfo.supportedSampleRates,
                        audioRouteInfo.sampleRate
                    )
                } else 0
                val activeBitPerfect = enabled && audioRouteInfo.isUsbDac
                NativeEngine.setBitPerfectMode(activeBitPerfect, targetDacRate)
                val streamRate = if (activeBitPerfect && targetDacRate > 0) targetDacRate else sampleRate
                NativeEngine.setAudioDefaults(streamRate, audioRouteInfo.framesPerBurst)
                if (isEngineRunning && NativeEngine.isAvailable) {
                    coroutineScope.launch(Dispatchers.IO) {
                        val reopened = NativeEngine.restartStream(streamRate, audioRouteInfo.framesPerBurst)
                        if (reopened) {
                            sampleRate = NativeEngine.getSampleRate()
                            bufferSize = NativeEngine.getBufferSize()
                        }
                        isEngineRunning = NativeEngine.isRunning()
                    }
                }
            },
            smartDisableEnabled = smartDisableEnabled,
            onToggleSmartDisable = { enabled ->
                smartDisableEnabled = enabled
                themeStore.saveSmartDisableEnabled(enabled)
                NativeEngine.setSmartDisableEnabled(enabled)
            },
            hyperFocusEnabled = hyperFocusEnabled,
            onToggleHyperFocus = { enabled ->
                hyperFocusEnabled = enabled
                themeStore.saveHyperFocusEnabled(enabled)
                com.example.core.PerformanceScheduler.setHyperFocusEnabled(enabled)
                NativeEngine.setSmartHyperFocusEnabled(enabled)
            },
            materialYouEnabled = materialYouEnabled,
            materialYouSeed = extractedMaterialSeed,
            onToggleMaterialYou = { enabled ->
                materialYouEnabled = enabled
                themeStore.saveMaterialYouEnabled(enabled)
            },
            recCountIn3sEnabled = recCountIn3sEnabled,
            onToggleRecCountIn3s = { enabled ->
                recCountIn3sEnabled = enabled
                themeStore.saveRecCountIn3sEnabled(enabled)
                masterRecorderConfig = masterRecorderConfig.copy(countIn3s = enabled)
            },
            graphicsSettings = aux.graphicsSettings,
            graphicsCapabilities = aux.graphicsCapabilities ?: inspectGraphicsCapabilities(context, hostActivity?.window),
            onUpdateGraphicsSettings = { next ->
                aux.graphicsSettings = next
                aux.graphicsStore.save(next)
                com.example.core.PerformanceScheduler.setLowPowerTheme(
                    themeStyle.isLowPower || next.qualityTier == VisualQualityTier.PERFORMANCE || next.reduceShadowsAndGlows
                )
            },
            inAppRecConfig = inAppRecConfig,
            inAppRecState = inAppRecState,
            onUpdateInAppRecConfig = { next ->
                if (next.captureEngine != inAppRecConfig.captureEngine) {
                    com.example.media.InAppScreenRecorder.saveCaptureEngine(context, next.captureEngine)
                }
                inAppRecConfig = next
            },
            onToggleInAppRecord = {
                if (inAppRecState.isRecording) {
                    inAppRecorder.stop()
                } else if (inAppRecConfig.captureEngine == com.example.media.RecCaptureEngine.GPU_PROJECTION) {
                    recProjectionLauncher.launch(inAppRecorder.createProjectionIntent())
                } else {
                    inAppRecorder.startPixelCopySurface(hostActivity?.window, inAppRecConfig)
                }
            },
            onPickInAppRecFolder = { recFolderPickerLauncher.launch(null) },
            onClearInAppRecFolder = {
                com.example.media.InAppScreenRecorder.clearOutputFolder(context)
                inAppRecConfig = inAppRecConfig.copy(outputTreeUri = null, outputDirLabel = null)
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

    // Koala Mix / Add to end / Swap / Cancel Drop Dialog
    padDropPrompt?.let { prompt ->
        val srcPad = pads[prompt.sourcePadIndex] ?: PadUiModel(prompt.sourcePadIndex)
        val dstPad = pads[prompt.targetPadIndex] ?: PadUiModel(prompt.targetPadIndex)
        KoalaPadDropDialog(
            prompt = prompt,
            sourceName = srcPad.name,
            targetName = dstPad.name,
            onMix = {
                padDropPrompt = null
                if (NativeEngine.mergePads(prompt.sourcePadIndex, prompt.targetPadIndex)) {
                    com.example.audio.WaveformMipmapEngine.invalidateSample("pad_${prompt.targetPadIndex}")
                    val mergedPeaks = NativeEngine.getWaveformPeaks(prompt.targetPadIndex, 48) ?: dstPad.waveform
                    val mergedDur = (NativeEngine.getPadFrames(prompt.targetPadIndex).toFloat() / sampleRate.coerceAtLeast(48000).toFloat())
                        .coerceAtLeast(max(srcPad.durationSec, dstPad.durationSec))
                    pads[prompt.targetPadIndex] = dstPad.copy(
                        isLoaded = true,
                        name = "${srcPad.name}+${dstPad.name}".take(14),
                        durationSec = mergedDur,
                        waveform = mergedPeaks,
                        waveformVersion = dstPad.waveformVersion + 1
                    )
                    selectedPadIndex = prompt.targetPadIndex
                    triggerAutoSave()
                }
            },
            onAddToEnd = {
                padDropPrompt = null
                if (NativeEngine.appendPadToEnd(prompt.sourcePadIndex, prompt.targetPadIndex)) {
                    com.example.audio.WaveformMipmapEngine.invalidateSample("pad_${prompt.targetPadIndex}")
                    val appPeaks = NativeEngine.getWaveformPeaks(prompt.targetPadIndex, 48) ?: dstPad.waveform
                    val appDur = (NativeEngine.getPadFrames(prompt.targetPadIndex).toFloat() / sampleRate.coerceAtLeast(48000).toFloat())
                        .coerceAtLeast(dstPad.durationSec + srcPad.durationSec)
                    pads[prompt.targetPadIndex] = dstPad.copy(
                        isLoaded = true,
                        name = "${dstPad.name}>${srcPad.name}".take(14),
                        durationSec = appDur,
                        waveform = appPeaks,
                        waveformVersion = dstPad.waveformVersion + 1
                    )
                    selectedPadIndex = prompt.targetPadIndex
                    triggerAutoSave()
                }
            },
            onSwap = {
                padDropPrompt = null
                if (NativeEngine.swapPads(prompt.sourcePadIndex, prompt.targetPadIndex)) {
                    com.example.audio.WaveformMipmapEngine.invalidateSample("pad_${prompt.sourcePadIndex}")
                    com.example.audio.WaveformMipmapEngine.invalidateSample("pad_${prompt.targetPadIndex}")
                    pads[prompt.targetPadIndex] = srcPad.copy(index = prompt.targetPadIndex, waveformVersion = srcPad.waveformVersion + 1)
                    pads[prompt.sourcePadIndex] = dstPad.copy(index = prompt.sourcePadIndex, waveformVersion = dstPad.waveformVersion + 1)
                    selectedPadIndex = prompt.targetPadIndex
                    triggerAutoSave()
                }
            },
            onCopy = {
                padDropPrompt = null
                if (NativeEngine.copyPad(prompt.sourcePadIndex, prompt.targetPadIndex)) {
                    com.example.audio.WaveformMipmapEngine.invalidateSample("pad_${prompt.targetPadIndex}")
                    pads[prompt.targetPadIndex] = srcPad.copy(index = prompt.targetPadIndex, waveformVersion = dstPad.waveformVersion + 1)
                    selectedPadIndex = prompt.targetPadIndex
                    triggerAutoSave()
                }
            },
            onDismiss = { padDropPrompt = null }
        )
    }

    // Koala Mix / Add to end / Swap / Cancel Pattern Drop Dialog
    patternDropPrompt?.let { prompt ->
        val srcSlot = patternBank.getOrElse(prompt.sourceSlotIndex) { PatternSlotConfig(prompt.sourceSlotIndex) }
        val dstSlot = patternBank.getOrElse(prompt.targetSlotIndex) { PatternSlotConfig(prompt.targetSlotIndex) }
        KoalaPatternDropDialog(
            sourceIndex = prompt.sourceSlotIndex,
            targetIndex = prompt.targetSlotIndex,
            sourceLabel = "${srcSlot.notes.size}n • ${PatternBankUtils.barLabelForLength(srcSlot.lengthSteps)}",
            targetLabel = "${dstSlot.notes.size}n • ${PatternBankUtils.barLabelForLength(dstSlot.lengthSteps)}",
            onMix = {
                patternDropPrompt = null
                val mixed = PatternBankUtils.mixPatternSlots(srcSlot, dstSlot)
                commitPatternSlot(prompt.targetSlotIndex, mixed, true)
                selectPatternSlot(prompt.targetSlotIndex)
                Toast.makeText(context, "P${prompt.sourceSlotIndex + 1} + P${prompt.targetSlotIndex + 1} (MIX)", Toast.LENGTH_SHORT).show()
            },
            onAddToEnd = {
                patternDropPrompt = null
                val appended = PatternBankUtils.appendPatternSlot(srcSlot, dstSlot)
                commitPatternSlot(prompt.targetSlotIndex, appended, true)
                selectPatternSlot(prompt.targetSlotIndex)
                Toast.makeText(
                    context,
                    "P${prompt.sourceSlotIndex + 1} no final de P${prompt.targetSlotIndex + 1} (${PatternBankUtils.barLabelForLength(appended.lengthSteps)})",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onSwap = {
                patternDropPrompt = null
                val newSrc = dstSlot.copy(index = prompt.sourceSlotIndex, notes = dstSlot.notes.map { it.copy() })
                val newDst = srcSlot.copy(index = prompt.targetSlotIndex, notes = srcSlot.notes.map { it.copy() })
                commitPatternSlot(prompt.sourceSlotIndex, newSrc, true)
                commitPatternSlot(prompt.targetSlotIndex, newDst, false)
                selectPatternSlot(prompt.targetSlotIndex)
                Toast.makeText(context, "Swap P${prompt.sourceSlotIndex + 1} ⇄ P${prompt.targetSlotIndex + 1}", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { patternDropPrompt = null }
        )
    }

    // Record Song Post-Capture Destination Popup (Pad / Timeline / Keep Export)
    recordSongFinishPrompt?.let { prompt ->
        RecordSongFinishDialog(
            fileName = prompt.fileName,
            onSendToPad = {
                recordSongFinishPrompt = null
                val f = File(prompt.filePath)
                if (f.exists()) {
                    val targetPad = (0 until NativeEngine.NUM_PADS).firstOrNull { pads[it]?.isLoaded != true } ?: selectedPadIndex
                    loadImportedFileToDestination(f, MediaImportDestination.PAD_EDITOR, targetPad)
                }
            },
            onSendToTimeline = {
                recordSongFinishPrompt = null
                val f = File(prompt.filePath)
                if (f.exists()) {
                    loadImportedFileToDestination(f, MediaImportDestination.TIMELINE, selectedPadIndex)
                }
            },
            onDismiss = { recordSongFinishPrompt = null }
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
            browserDragHoverTab == 1 -> "-> SEQUENCE (PAD ${selectedPadIndex + 1})"
            browserDragHoverTab == 0 -> "-> SAMPLE PAD"
            else -> entry.name.take(18)
        }
        val accent = when {
            browserDragTargetPad != null || browserDragHoverTab == 0 || browserDragHoverTab == 1 -> visuals.accentPrimary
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

    // Pattern-to-Pad Drop Consolidation Dark Glass Popup (Exact Loop Cut vs FX Tail)
    patternConsolidatePrompt?.let { prompt ->
        DarkGlassPopupDialog(
            title = "Consolidar \"P${prompt.sourceSlotIndex + 1}\" no ${padSymbolLabel(prompt.targetPadIndex)}",
            subtitle = "Loop exato corta a cauda no fim do loop para repetir sem sobra",
            accentColor = visuals.accentPrimary,
            testTag = "pat_consolidate_popup",
            onDismiss = { patternConsolidatePrompt = null }
        ) {
            DarkGlassActionRow(
                label = "RAW • LOOP EXATO (sem cauda)",
                icon = Icons.Default.MusicNote,
                tint = visuals.statusWarning,
                testTag = "pat_consolidate_raw",
                onClick = {
                    patternConsolidatePrompt = null
                    consolidatePatternToPadAction(
                        prompt.sourceSlotIndex,
                        ConsolidationMode.RAW,
                        prompt.targetPadIndex,
                        true
                    )
                }
            )
            DarkGlassActionRow(
                label = "WITH FX • LOOP EXATO (sem cauda)",
                icon = Icons.Default.Tune,
                tint = visuals.statusPositive,
                testTag = "pat_consolidate_fx",
                onClick = {
                    patternConsolidatePrompt = null
                    consolidatePatternToPadAction(
                        prompt.sourceSlotIndex,
                        ConsolidationMode.WITH_FX,
                        prompt.targetPadIndex,
                        true
                    )
                }
            )
            DarkGlassActionRow(
                label = "WITH FX • COM CAUDA (tail)",
                icon = Icons.Default.GraphicEq,
                tint = visuals.accentSecondary,
                testTag = "pat_consolidate_fx_tail",
                onClick = {
                    patternConsolidatePrompt = null
                    consolidatePatternToPadAction(
                        prompt.sourceSlotIndex,
                        ConsolidationMode.WITH_FX,
                        prompt.targetPadIndex,
                        false
                    )
                }
            )
        }
    }

    // Timeline Consolidate Pattern Clip -> Unrouted Waveform (with Channel FX or Channel+Master FX)
    timelineConsolidateClipPrompt?.let { clip ->
        DarkGlassPopupDialog(
            title = "Consolidar \"P${clip.patternIndex + 1}\" na Timeline",
            subtitle = "Renderiza a waveform com FX e deixa sem canal (zero reprocessamento)",
            accentColor = visuals.statusPositive,
            testTag = "tl_consolidate_popup",
            onDismiss = { timelineConsolidateClipPrompt = null }
        ) {
            DarkGlassActionRow(
                label = "CANAL FX (SEM CANAL DEPOIS)",
                icon = Icons.Default.Tune,
                tint = visuals.statusPositive,
                testTag = "tl_consolidate_channel_fx",
                onClick = {
                    timelineConsolidateClipPrompt = null
                    consolidateTimelineClipAction(clip, ConsolidationMode.WITH_FX)
                }
            )
            DarkGlassActionRow(
                label = "CANAL + MASTER FX (DIRETO / SEM CANAL)",
                icon = Icons.Default.Download,
                tint = visuals.accentPrimary,
                testTag = "tl_consolidate_master_fx",
                onClick = {
                    timelineConsolidateClipPrompt = null
                    consolidateTimelineClipAction(clip, ConsolidationMode.WITH_MASTER_FX)
                }
            )
            DarkGlassActionRow(
                label = "RAW (SEM EFEITOS)",
                icon = Icons.Default.MusicNote,
                tint = visuals.statusWarning,
                testTag = "tl_consolidate_raw",
                onClick = {
                    timelineConsolidateClipPrompt = null
                    consolidateTimelineClipAction(clip, ConsolidationMode.RAW)
                }
            )
            DarkGlassActionRow(
                label = "ENVIAR PARA O PAD (${padSymbolLabel(selectedPadIndex)})",
                icon = Icons.Default.Upload,
                tint = visuals.textSecondary,
                testTag = "tl_consolidate_to_pad",
                onClick = {
                    timelineConsolidateClipPrompt = null
                    renderPatternAction(clip.patternIndex, ConsolidationMode.WITH_FX, RenderDestination.Pad(selectedPadIndex))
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

    // FL Studio-style dead-center floating ZamPLER Startup Splash & Project Restore Overlay
    ZamplerStartupSplashOverlay(
        visible = showStartupSplash || isProjectLoading,
        progress = if (isProjectLoading) projectLoadingProgress else null,
        statusText = if (isProjectLoading) projectLoadingText else ""
    )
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
    recQuantizeMode: Int = NativeEngine.REC_QUANT_FREE,
    onSelectRecQuantizeMode: (Int) -> Unit = {},
    onUpdateMasterRecorderConfig: (MasterRecorderConfig) -> Unit = {},
    onSelectMasterExportFormat: (MasterExportFormat) -> Unit = {},
    onStartMasterRecWithConfig: (MasterRecorderConfig, MasterExportFormat) -> Unit = { _, _ -> },
    onToggleMasterRec: () -> Unit = {},
    activeVoices: Int,
    latencyMs: Float,
    xrunCount: Int,
    peakLevel: Float,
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
            .xperiaSkeuomorphicBevel(
                enabled = visuals.isSkeuomorphic,
                cornerRadius = visuals.cornerRadiusDp,
                glossAlpha = 0.16f
            )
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
                                                    scaleX = peakLevel.coerceIn(0f, 1f)
                                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                                }
                                                .background(
                                                    if (peakLevel > 0.92f) visuals.accentRecord
                                                    else if (peakLevel > 0.70f) visuals.statusWarning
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
                                    if (visuals.iconOnlyUi) {
                                        Icon(
                                            imageVector = if (playbackSongMode) Icons.AutoMirrored.Filled.QueueMusic else Icons.Filled.Repeat,
                                            contentDescription = if (playbackSongMode) "Modo Song" else "Modo Pattern",
                                            tint = if (playbackSongMode) visuals.onAccentSecondary else visuals.onAccentPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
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
                                            // Metronome toggle inside BPM popup
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .sizeIn(minHeight = 48.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (metronomeEnabled) visuals.accentPrimary else visuals.bgPanelDeep)
                                                    .border(1.dp, visuals.accentPrimary, RoundedCornerShape(6.dp))
                                                    .clickable { onToggleMetronome() }
                                                    .testTag("bpm_popup_metronome_btn"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = if (metronomeEnabled) "METRONOME: ON" else "METRONOME: OFF",
                                                    fontFamily = visuals.bodyFont,
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 10.sp,
                                                    color = if (metronomeEnabled) visuals.onAccentPrimary else visuals.accentPrimary
                                                )
                                            }
                                            // Koala Launch Quantize selector inside BPM popup
                                            Text(
                                                text = "LAUNCH QUANTIZE",
                                                fontFamily = visuals.bodyFont,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 8.sp,
                                                color = visuals.textSecondary
                                            )
                                            var localQuantize by remember { mutableStateOf(KoalaLaunchQuantize.OFF) }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                KoalaLaunchQuantize.entries.forEach { q ->
                                                    val active = localQuantize == q
                                                    Box(
                                                        modifier = Modifier
                                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                                            .clip(RoundedCornerShape(5.dp))
                                                            .background(if (active) visuals.accentSecondary else visuals.bgPanelDeep)
                                                            .border(1.dp, if (active) visuals.accentSecondary else visuals.borderColor, RoundedCornerShape(5.dp))
                                                            .clickable { localQuantize = q }
                                                            .padding(horizontal = 6.dp)
                                                            .testTag("bpm_popup_q_${q.name.lowercase()}"),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = q.label,
                                                            fontFamily = visuals.bodyFont,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 8.sp,
                                                            color = if (active) Color.Black else visuals.textPrimary,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                            // Shared REC MODE (FREE vs QUANTIZE) preset across Pattern & Timeline
                                            Text(
                                                text = "REC MODE (PATTERN / TIMELINE)",
                                                fontFamily = visuals.bodyFont,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 8.sp,
                                                color = visuals.textSecondary
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                listOf(
                                                    NativeEngine.REC_QUANT_FREE to "FREE",
                                                    NativeEngine.REC_QUANT_1_32 to "1/32",
                                                    NativeEngine.REC_QUANT_1_16 to "1/16",
                                                    NativeEngine.REC_QUANT_1_8 to "1/8",
                                                    NativeEngine.REC_QUANT_1_4 to "1/4",
                                                    NativeEngine.REC_QUANT_1_2 to "1/2",
                                                    NativeEngine.REC_QUANT_BAR to "BAR"
                                                ).forEach { (qMode, qLabel) ->
                                                    val active = recQuantizeMode == qMode
                                                    Box(
                                                        modifier = Modifier
                                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                                            .clip(RoundedCornerShape(5.dp))
                                                            .background(if (active) visuals.accentPrimary else visuals.bgPanelDeep)
                                                            .border(1.dp, if (active) visuals.accentPrimary else visuals.borderColor, RoundedCornerShape(5.dp))
                                                            .clickable { onSelectRecQuantizeMode(qMode) }
                                                            .padding(horizontal = 6.dp)
                                                            .testTag("bpm_popup_rec_mode_$qMode"),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = qLabel,
                                                            fontFamily = visuals.bodyFont,
                                                            fontWeight = FontWeight.Black,
                                                            fontSize = 8.sp,
                                                            color = if (active) visuals.onAccentPrimary else visuals.textPrimary,
                                                            maxLines = 1
                                                        )
                                                    }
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
                                                    onDoubleTap = { onShowMrecConfigPopup(true) },
                                                    onLongPress = { onShowMrecConfigPopup(true) }
                                                )
                                            }
                                            .padding(horizontal = if (isUltraNarrow) 4.dp else 6.dp)
                                            .testTag("top_bar_mrec_btn"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (visuals.iconOnlyUi) {
                                            Icon(
                                                imageVector = if (isMasterRecording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord,
                                                contentDescription = if (isMasterRecording) "Parar gravação master" else "Gravar master (Record Song)",
                                                tint = if (isMasterRecording) Color.White else visuals.accentRecord,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Text(
                                                text = if (isMasterRecording) "STOP" else "M-REC",
                                                fontFamily = visuals.bodyFont,
                                                fontWeight = FontWeight.Black,
                                                fontSize = if (isUltraNarrow) 7.sp else 8.sp,
                                                color = if (isMasterRecording) Color.White else visuals.accentRecord,
                                                maxLines = 1
                                            )
                                        }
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
                                                text = "M-REC / RECORD SONG (2x TAP)",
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
                                                Triple("AUTO-QUANTIZAR", localCfg.autoQuantizeEvents) { v: Boolean -> localCfg = localCfg.copy(autoQuantizeEvents = v) },
                                                Triple("COUNT-IN 3s (FL)", localCfg.countIn3s) { v: Boolean -> localCfg = localCfg.copy(countIn3s = v) }
                                            ).forEach { (label, checked, setter) ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .sizeIn(minHeight = 48.dp)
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
                                            Text(
                                                text = "REC MODE (FREE / QUANTIZE)",
                                                fontFamily = visuals.titleFont,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp,
                                                color = visuals.textSecondary
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                listOf(
                                                    listOf(
                                                        NativeEngine.REC_QUANT_FREE to "FREE",
                                                        NativeEngine.REC_QUANT_1_2 to "1/2",
                                                        NativeEngine.REC_QUANT_1_4 to "1/4",
                                                        NativeEngine.REC_QUANT_BAR to "BAR"
                                                    ),
                                                    listOf(
                                                        NativeEngine.REC_QUANT_1_8 to "1/8",
                                                        NativeEngine.REC_QUANT_1_16 to "1/16",
                                                        NativeEngine.REC_QUANT_1_32 to "1/32"
                                                    )
                                                ).forEach { rowItems ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        rowItems.forEach { (qMode, qLabel) ->
                                                            val selected = recQuantizeMode == qMode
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
                                                                        onSelectRecQuantizeMode(qMode)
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
                                                            .sizeIn(minHeight = 48.dp)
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
                                            Text(
                                                text = "CONSOLIDAR ÁUDIO APÓS REC (HOLD)",
                                                fontFamily = visuals.titleFont,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp,
                                                color = visuals.textSecondary
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                com.example.audio.MasterConsolidateTarget.entries.forEach { target ->
                                                    val sel = localCfg.consolidateTarget == target
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp)
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(if (sel) visuals.accentSecondary else visuals.bgPanelDeep)
                                                            .border(1.dp, if (sel) visuals.textPrimary else visuals.borderColor, RoundedCornerShape(6.dp))
                                                            .clickable {
                                                                localCfg = localCfg.copy(consolidateTarget = target)
                                                                onUpdateMasterRecorderConfig(localCfg)
                                                            }
                                                            .testTag("mrec_consolidate_${target.name.lowercase()}"),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = target.label,
                                                            fontFamily = visuals.titleFont,
                                                            fontWeight = FontWeight.Black,
                                                            fontSize = 9.sp,
                                                            color = if (sel) visuals.onAccentPrimary else visuals.textPrimary
                                                        )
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
                                                    val targetId = visibleScrollableIds.getOrNull(dst)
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
                                                    val nearest = visibleScrollableIds.indices.minByOrNull { vi ->
                                                        val r = itemRects[visibleScrollableIds[vi]]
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
        val compactTabs = maxWidth < 460.dp
        val needScroll = maxWidth < 296.dp
        val labelsById = if (compactTabs) {
            mapOf(
                0 to "SMPL",
                1 to "SEQ",
                2 to "MIX",
                3 to "TIME",
                4 to "FILE",
                5 to "DAW",
                6 to "IMP"
            )
        } else {
            mapOf(
                0 to "SAMPLE",
                1 to "SEQUENCE",
                2 to "MIXER",
                3 to "TIMELINE",
                4 to "BROWSER",
                5 to "MIXDOWN",
                6 to "IMPORT"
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
                    5 -> "tab_mixdown"
                    else -> "tab_import"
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
                        if (visuals.iconOnlyUi) {
                            Icon(
                                imageVector = when (idx) {
                                    0 -> Icons.Filled.GraphicEq
                                    1 -> Icons.Filled.GridOn
                                    2 -> Icons.Filled.Tune
                                    3 -> Icons.Filled.ViewTimeline
                                    4 -> Icons.Filled.FolderOpen
                                    5 -> Icons.Filled.LibraryMusic
                                    else -> Icons.Filled.Download
                                },
                                contentDescription = label,
                                tint = if (selected) Color.White else visuals.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        } else {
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

@Composable
private fun EditableBankBarModule(
    panelId: ModularPanelId,
    layoutState: ModularLayoutState,
    isEditMode: Boolean,
    snapEnabled: Boolean,
    activeBank: Int,
    loadedCounts: IntArray,
    highlightedBank: Int?,
    onBankBoundsChanged: (Int, Rect) -> Unit,
    onSelectBank: (Int) -> Unit,
    onUpdateLayout: (ModularLayoutState) -> Unit
) {
    MagneticEditableModule(
        panelId = panelId,
        spec = layoutState.specFor(panelId),
        isEditMode = isEditMode,
        snapEnabled = snapEnabled,
        canSwapVertical = false,
        fillHeight = false,
        compactSideHandle = true,
        onSetSize = { w, h -> onUpdateLayout(setModularPanelSize(layoutState, panelId, w, h)) },
        onSwapOrder = {},
        onSetFreeOffset = { ox, oy -> onUpdateLayout(setModularPanelFreeOffset(layoutState, panelId, ox, oy)) },
        modifier = Modifier.fillMaxWidth()
    ) {
        PlayStationBankBar(
            activeBank = activeBank,
            loadedCounts = loadedCounts,
            highlightedBank = highlightedBank,
            onBankBoundsChanged = onBankBoundsChanged,
            onSelectBank = onSelectBank
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SamplePanelsContainer(
    layoutState: ModularLayoutState,
    isEditMode: Boolean,
    onUpdateLayout: (ModularLayoutState, Boolean) -> Unit,
    editorSlot: @Composable () -> Unit,
    bankBarSlot: @Composable () -> Unit,
    padGridOnlySlot: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val padsSpec = layoutState.specFor(ModularPanelId.PADS)
    val editorSpec = layoutState.specFor(ModularPanelId.EDITOR)
    val padsWeight = padsSpec.heightWeight.coerceIn(0.50f, 1.80f)
    val editorWeight = editorSpec.heightWeight.coerceIn(0.50f, 1.80f)
    val swapSampleOrder: () -> Unit = {
        onUpdateLayout(swapWorkspaceTopPanels(layoutState, WorkspaceLayoutTab.SAMPLE), true)
    }
    val moveSampleModule2D: (ModularPanelId, Float, Float, Float) -> Unit = { pId, dx, dy, thr ->
        onUpdateLayout(applySampleModuleDrop(layoutState, pId, dx, dy, thr), true)
    }
    val editorModule: @Composable (Modifier) -> Unit = { mod ->
        MagneticEditableModule(
            panelId = ModularPanelId.EDITOR,
            spec = editorSpec,
            isEditMode = isEditMode,
            snapEnabled = layoutState.snapEnabled,
            canSwapVertical = true,
            onSetSize = { w, h -> onUpdateLayout(setModularPanelSize(layoutState, ModularPanelId.EDITOR, w, h), false) },
            onSwapOrder = swapSampleOrder,
            onMove2D = { dx, dy, thr -> moveSampleModule2D(ModularPanelId.EDITOR, dx, dy, thr) },
            onSetFreeOffset = { ox, oy -> onUpdateLayout(setModularPanelFreeOffset(layoutState, ModularPanelId.EDITOR, ox, oy), false) },
            modifier = mod
        ) { editorSlot() }
    }
    val padsModule: @Composable (Modifier) -> Unit = { mod ->
        MagneticEditableModule(
            panelId = ModularPanelId.PADS,
            spec = padsSpec,
            isEditMode = isEditMode,
            snapEnabled = layoutState.snapEnabled,
            canSwapVertical = true,
            onSetSize = { w, h -> onUpdateLayout(setModularPanelSize(layoutState, ModularPanelId.PADS, w, h), false) },
            onSwapOrder = swapSampleOrder,
            onMove2D = { dx, dy, thr -> moveSampleModule2D(ModularPanelId.PADS, dx, dy, thr) },
            onSetFreeOffset = { ox, oy -> onUpdateLayout(setModularPanelFreeOffset(layoutState, ModularPanelId.PADS, ox, oy), false) },
            modifier = mod
        ) { Column(modifier = Modifier.fillMaxSize()) { padGridOnlySlot() } }
    }

    if (layoutState.sampleSideBySide) {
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
            val orderedIdsSample = layoutState.panelsForWorkspace(WorkspaceLayoutTab.SAMPLE).map { it.id }
            orderedIdsSample.forEach { pid ->
                if (pid == ModularPanelId.PADS) {
                    Column(
                        modifier = padsRowMod,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        bankBarSlot()
                        padsModule(Modifier.fillMaxWidth().weight(1f))
                    }
                } else {
                    editorModule(editorRowMod)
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
        if (layoutState.padsOnTop) {
            bankBarSlot()
            padsModule(padsModifier)
            editorModule(editorModifier)
        } else {
            editorModule(editorModifier)
            bankBarSlot()
            padsModule(padsModifier)
        }
    }
}

@Composable
private fun RecordSongFinishDialog(
    fileName: String,
    onSendToPad: () -> Unit,
    onSendToTimeline: () -> Unit,
    onDismiss: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    DarkGlassPopupDialog(
        title = "Record Song finalizado",
        subtitle = "Exports/$fileName • escolha onde jogar o áudio",
        accentColor = visuals.accentRecord,
        testTag = "record_song_finish_popup",
        onDismiss = onDismiss
    ) {
        DarkGlassActionRow(
            label = "ENVIAR PARA PAD",
            icon = Icons.Default.MusicNote,
            tint = visuals.accentPrimary,
            testTag = "record_song_to_pad",
            onClick = onSendToPad
        )
        DarkGlassActionRow(
            label = "ENVIAR PARA TIMELINE",
            icon = Icons.Default.GraphicEq,
            tint = visuals.statusPositive,
            testTag = "record_song_to_timeline",
            onClick = onSendToTimeline
        )
        DarkGlassActionRow(
            label = "MANTER SÓ EM EXPORTS",
            icon = Icons.Default.Close,
            tint = visuals.textSecondary,
            testTag = "record_song_keep_export",
            onClick = onDismiss
        )
    }
}


