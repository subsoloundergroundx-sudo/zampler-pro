package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.LinearScale
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.PadMode
import com.example.PadUiModel
import com.example.project.AutomationTargetType
import com.example.project.PadEqConfig
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private val STRETCH_BAR_OPTIONS: List<Pair<Float, String>> = listOf(
    1f to "1/4",
    2f to "1/2",
    4f to "1 BAR",
    8f to "2 BARS",
    16f to "4 BARS",
    32f to "8 BARS",
    64f to "16 BARS"
)

enum class SmartStretchMode(val id: String, val label: String, val hint: String) {
    RESAMPLE("resample", "RESAMPLE", "Pitch tracks tempo"),
    STRETCH("stretch", "STRETCH", "Lock pitch, warp time"),
    AUTO_BEAT("auto_beat", "AUTO-BEAT", "Snap to nearest bar"),
    GRANULAR("granular", "GRANULAR", "Smooth micro-grain")
}

fun suggestSmartStretchBeats(durationSec: Float, bpm: Float): Float {
    if (durationSec <= 0.01f || bpm <= 10f) return 4f
    val rawBeats = durationSec * (bpm / 60f)
    val candidates = floatArrayOf(1f, 2f, 4f, 8f, 16f, 32f, 64f)
    return candidates.minByOrNull { abs(it - rawBeats) } ?: 4f
}

private fun stretchBeatsLabel(beats: Float): String {
    return STRETCH_BAR_OPTIONS.minByOrNull { abs(it.first - beats) }?.second ?: "4 BARS"
}

@Composable
fun PadInlineEditor(
    pad: PadUiModel,
    bpm: Float,
    isEngineRunning: Boolean,
    isCompactHeight: Boolean,
    onUpdatePad: (PadUiModel) -> Unit,
    onRequestFullWaveEdit: (Int) -> Unit,
    onRequestImportAudio: (Int) -> Unit,
    onDeletePad: (Int) -> Unit,
    onTogglePianoMode: (Int) -> Unit = {},
    onClonePad: (Int) -> Unit = {},
    onRemoveAudio: (Int) -> Unit = {},
    isCopyArmActive: Boolean = false,
    isMultiDeleteActive: Boolean = false,
    multiDeleteCount: Int = 0,
    onToggleCopyArm: (() -> Unit)? = null,
    onToggleMultiDelete: (() -> Unit)? = null,
    onConfirmMultiDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    val autoCreator = LocalAutomationCreator.current
    // 0 = SAMPLE (Waveform + Stretch), 1 = MIX (3-Band EQ + Bus Router), 2 = PAD (Settings/Actions)
    var inlineTab by remember { mutableIntStateOf(0) }
    val boxHeight = if (isCompactHeight) 160.dp else 184.dp
    val corner = v.cornerRadiusDp.coerceAtLeast(4.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pad_inline_editor"),
        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 4.dp else 6.dp)
    ) {
        // Harmonic Themed Rounded/Metro Card + Vertical Right Tabs (SAMPLE / MIX)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(boxHeight)
                .clip(RoundedCornerShape(corner))
                .background(v.editorAccent)
                .padding(start = 5.dp, top = 5.dp, bottom = 5.dp, end = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (inlineTab) {
                    0 -> InlineSampleEditorPane(
                        pad = pad,
                        bpm = bpm,
                        isEngineRunning = isEngineRunning,
                        isCompact = isCompactHeight,
                        onUpdatePad = onUpdatePad,
                        onRequestFullWaveEdit = { onRequestFullWaveEdit(pad.index) },
                        onRequestImportAudio = { onRequestImportAudio(pad.index) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                    1 -> InlineMixEqPane(
                        pad = pad,
                        onUpdatePad = onUpdatePad,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                    else -> InlinePadSettingsPane(
                        pad = pad,
                        onTogglePianoMode = { onTogglePianoMode(pad.index) },
                        onOpenWaveEditor = {
                            if (pad.isLoaded) onRequestFullWaveEdit(pad.index)
                            else onRequestImportAudio(pad.index)
                        },
                        onClonePad = { onClonePad(pad.index) },
                        onRemoveAudio = { onRemoveAudio(pad.index) },
                        onDeletePad = { onDeletePad(pad.index) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }

            // Right-edge Vertical Tabs (48dp wide touch targets, 3 tabs >= 48dp tall each)
            Column(
                modifier = Modifier
                    .width(51.dp)
                    .fillMaxHeight()
                    .padding(start = 3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                VerticalEditorTab(
                    label = "SAMPLE",
                    selected = inlineTab == 0,
                    testTag = "inline_tab_sample",
                    onClick = { inlineTab = 0 },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                VerticalEditorTab(
                    label = "MIX",
                    selected = inlineTab == 1,
                    testTag = "inline_tab_mix",
                    onClick = { inlineTab = 1 },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                VerticalEditorTab(
                    label = "PAD",
                    selected = inlineTab == 2,
                    testTag = "inline_tab_pad",
                    onClick = { inlineTab = 2 },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }

        // Bottom Centered Square Sliders Row: wraps cleanly into 2 rows on narrow / high-DPI screens
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stackActionsRow = maxWidth < 360.dp
            val useIcons = v.iconOnlyUi || maxWidth < 320.dp

            val slidersContent: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                SquarePadSlider(
                    keyId = "${pad.index}_vol",
                    label = "VOL",
                    valueText = { val pct = (it * 100f).roundToInt(); "$pct%" },
                    valueRange = 0.0f..1.5f,
                    initial = pad.gain,
                    defaultValue = 0.9f,
                    stepSize = 0.05f,
                    bipolar = false,
                    testTag = "inline_knob_vol",
                    onDragValue = { valNext -> NativeEngine.setPadGain(pad.index, valNext) },
                    onCommitValue = { valNext ->
                        NativeEngine.setPadGain(pad.index, valNext)
                        onUpdatePad(pad.copy(gain = valNext))
                    },
                    automationKey = AutomationParamKey(AutomationTargetType.PAD_GAIN, targetId = pad.index),
                    onCreateAutomation = autoCreator?.let { creator ->
                        {
                            creator(
                                AutomationTargetSpec(
                                    label = "PAD ${pad.index + 1} VOL",
                                    targetType = AutomationTargetType.PAD_GAIN,
                                    targetId = pad.index,
                                    minValue = 0.0f,
                                    maxValue = 1.5f,
                                    currentValue = pad.gain
                                )
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                SquarePadSlider(
                    keyId = "${pad.index}_pitch",
                    label = "PITCH",
                    valueText = {
                        val s = it.roundToInt()
                        if (s > 0) "+${s}st" else "${s}st"
                    },
                    valueRange = -24.0f..24.0f,
                    initial = pad.pitchSemitones,
                    defaultValue = 0.0f,
                    stepSize = 1.0f,
                    bipolar = true,
                    testTag = "inline_knob_pitch",
                    onDragValue = { valNext -> NativeEngine.setPadPitch(pad.index, valNext) },
                    onCommitValue = { valNext ->
                        NativeEngine.setPadPitch(pad.index, valNext)
                        onUpdatePad(pad.copy(pitchSemitones = valNext))
                    },
                    automationKey = AutomationParamKey(AutomationTargetType.PAD_PITCH, targetId = pad.index),
                    onCreateAutomation = autoCreator?.let { creator ->
                        {
                            creator(
                                AutomationTargetSpec(
                                    label = "PAD ${pad.index + 1} PITCH",
                                    targetType = AutomationTargetType.PAD_PITCH,
                                    targetId = pad.index,
                                    minValue = -24.0f,
                                    maxValue = 24.0f,
                                    currentValue = pad.pitchSemitones
                                )
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                SquarePadSlider(
                    keyId = "${pad.index}_pan",
                    label = "PAN",
                    valueText = {
                        val p = (it * 100f).roundToInt()
                        when {
                            p < -2 -> "L${-p}"
                            p > 2 -> "R$p"
                            else -> "C"
                        }
                    },
                    valueRange = -1.0f..1.0f,
                    initial = pad.pan,
                    defaultValue = 0.0f,
                    stepSize = 0.1f,
                    bipolar = true,
                    testTag = "inline_knob_pan",
                    onDragValue = { valNext -> NativeEngine.setPadPan(pad.index, valNext) },
                    onCommitValue = { valNext ->
                        NativeEngine.setPadPan(pad.index, valNext)
                        onUpdatePad(pad.copy(pan = valNext))
                    },
                    automationKey = AutomationParamKey(AutomationTargetType.PAD_PAN, targetId = pad.index),
                    onCreateAutomation = autoCreator?.let { creator ->
                        {
                            creator(
                                AutomationTargetSpec(
                                    label = "PAD ${pad.index + 1} PAN",
                                    targetType = AutomationTargetType.PAD_PAN,
                                    targetId = pad.index,
                                    minValue = -1.0f,
                                    maxValue = 1.0f,
                                    currentValue = pad.pan
                                )
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            val actionButtons: @Composable (Boolean) -> Unit = { expand ->
                Row(
                    modifier = if (expand) Modifier.fillMaxWidth() else Modifier,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .then(if (expand) Modifier.weight(1f) else Modifier.sizeIn(minWidth = 48.dp))
                            .height(48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(v.editorAccent)
                            .clickable {
                                if (pad.isLoaded) onRequestFullWaveEdit(pad.index)
                                else onRequestImportAudio(pad.index)
                            }
                            .padding(horizontal = if (useIcons) 4.dp else 8.dp)
                            .testTag("inline_edit_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (useIcons) {
                            Icon(
                                imageVector = if (pad.isLoaded) Icons.Filled.Edit else Icons.Filled.FileOpen,
                                contentDescription = if (pad.isLoaded) "Editar sample" else "Carregar sample",
                                tint = v.editorControlText,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text(
                                text = if (pad.isLoaded) "EDIT" else "LOAD",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = v.editorControlText,
                                maxLines = 1
                            )
                        }
                    }

                    if (onToggleCopyArm != null) {
                        Box(
                            modifier = Modifier
                                .then(if (expand) Modifier.weight(1f) else Modifier.sizeIn(minWidth = 48.dp))
                                .height(48.dp)
                                .clip(RoundedCornerShape(v.cornerRadiusDp))
                                .background(if (isCopyArmActive) v.editorAccent else v.editorControlSurface)
                                .border(
                                    width = if (isCopyArmActive) 1.dp else 0.dp,
                                    color = if (isCopyArmActive) Color.White else Color.Transparent,
                                    shape = RoundedCornerShape(v.cornerRadiusDp)
                                )
                                .clickable { onToggleCopyArm() }
                                .padding(horizontal = if (useIcons) 4.dp else 8.dp)
                                .testTag("inline_copy_pad_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (useIcons) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = if (isCopyArmActive) "Copiar pad ativo" else "Copiar pad",
                                    tint = if (isCopyArmActive) v.editorControlText else v.editorSecondaryAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text(
                                    text = if (isCopyArmActive) "COPY•" else "COPY",
                                    fontFamily = v.bodyFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = if (isCopyArmActive) v.editorControlText else v.editorSecondaryAccent,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .then(if (expand) Modifier.weight(1f) else Modifier.sizeIn(minWidth = 48.dp))
                            .height(48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(if (isMultiDeleteActive) v.accentRecord else v.editorControlSurface)
                            .clickable {
                                if (onToggleMultiDelete != null) {
                                    if (isMultiDeleteActive && multiDeleteCount > 0 && onConfirmMultiDelete != null) {
                                        onConfirmMultiDelete()
                                    } else {
                                        onToggleMultiDelete()
                                    }
                                } else if (pad.isLoaded) {
                                    onDeletePad(pad.index)
                                }
                            }
                            .padding(horizontal = if (useIcons) 4.dp else 8.dp)
                            .testTag("inline_delete_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (useIcons && !(isMultiDeleteActive && multiDeleteCount > 0)) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = if (isMultiDeleteActive) "Selecionar pads para apagar" else "Apagar pad",
                                tint = when {
                                    isMultiDeleteActive -> Color.White
                                    pad.isLoaded -> v.editorSecondaryAccent
                                    else -> v.textSecondary
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text(
                                text = when {
                                    isMultiDeleteActive && multiDeleteCount > 0 -> "DEL($multiDeleteCount)"
                                    isMultiDeleteActive -> "SEL"
                                    else -> "DEL"
                                },
                                fontFamily = v.bodyFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = when {
                                    isMultiDeleteActive -> Color.White
                                    pad.isLoaded -> v.editorSecondaryAccent
                                    else -> v.textSecondary
                                },
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (stackActionsRow) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        content = slidersContent
                    )
                    actionButtons(true)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    slidersContent()
                    actionButtons(false)
                }
            }
        }
    }
}

/**
 * Centered Square Slider:
 *  [-] on the left, centered acronym (VOL/PITCH/PAN) + numeric readout in the middle, [+] on the right.
 * Supports smooth horizontal slide, tap - / + stepping, double-tap reset, and long-press Automation Clip creation.
 */
@Composable
private fun SquarePadSlider(
    keyId: String,
    label: String,
    valueText: (Float) -> String,
    valueRange: ClosedFloatingPointRange<Float>,
    initial: Float,
    defaultValue: Float,
    stepSize: Float,
    bipolar: Boolean,
    testTag: String,
    onDragValue: (Float) -> Unit,
    onCommitValue: (Float) -> Unit,
    onCreateAutomation: (() -> Unit)?,
    automationKey: AutomationParamKey? = null,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    val liveAuto = LocalLiveAutomationValues.current
    var localValue by remember(keyId, initial) {
        mutableFloatStateOf(initial.coerceIn(valueRange.start, valueRange.endInclusive))
    }
    val displayValue = automationKey?.let { liveAuto[it] }?.coerceIn(valueRange.start, valueRange.endInclusive) ?: localValue
    val dragHolder = remember(keyId) { floatArrayOf(localValue) }
    SideEffect { dragHolder[0] = localValue }

    val density = LocalDensity.current
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val norm = ((displayValue - valueRange.start) / span).coerceIn(0f, 1f)
    val shape = RoundedCornerShape(v.cornerRadiusDp)

    Box(
        modifier = modifier
            .height(48.dp)
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(shape)
            .background(v.editorBg)
            .border(1.dp, v.editorBorder, shape)
            .pointerInput(keyId, valueRange) {
                val tapSlopPx = with(density) { 8.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    var curVal = dragHolder[0]
                    var moved = false
                    var totalDx = 0f

                    while (true) {
                        val evt = awaitPointerEvent()
                        val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                        if (ch.pressed) {
                            val d = ch.positionChange()
                            totalDx += abs(d.x)
                            if (totalDx > tapSlopPx || abs(d.x) > 1.5f) {
                                moved = true
                                ch.consume()
                                val deltaDp = (d.x - d.y * 0.25f) / density.density
                                val next = (curVal + (deltaDp / 96f) * span)
                                    .coerceIn(valueRange.start, valueRange.endInclusive)
                                if (next != curVal) {
                                    curVal = next
                                    dragHolder[0] = next
                                    localValue = next
                                    onDragValue(next)
                                }
                            }
                        } else {
                            if (moved) {
                                onCommitValue(curVal)
                            } else {
                                // Single tap on left 28% nudges (-), right 28% nudges (+)
                                val frac = down.position.x / w
                                if (frac < 0.28f) {
                                    val stepped = (curVal - stepSize).coerceIn(valueRange.start, valueRange.endInclusive)
                                    dragHolder[0] = stepped
                                    localValue = stepped
                                    onDragValue(stepped)
                                    onCommitValue(stepped)
                                } else if (frac > 0.72f) {
                                    val stepped = (curVal + stepSize).coerceIn(valueRange.start, valueRange.endInclusive)
                                    dragHolder[0] = stepped
                                    localValue = stepped
                                    onDragValue(stepped)
                                    onCommitValue(stepped)
                                }
                            }
                            break
                        }
                    }
                }
            }
            .pointerInput(keyId, defaultValue, onCreateAutomation) {
                detectTapGestures(
                    onDoubleTap = {
                        dragHolder[0] = defaultValue
                        localValue = defaultValue
                        onDragValue(defaultValue)
                        onCommitValue(defaultValue)
                    },
                    onLongPress = {
                        onCreateAutomation?.invoke()
                    }
                )
            }
            .testTag(testTag)
    ) {
        // Horizontal fill indicator
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (bipolar) {
                val centerX = w * 0.5f
                val fillX = norm * w
                val left = minOf(centerX, fillX)
                val barW = abs(fillX - centerX)
                drawRect(
                    color = v.editorAccent.copy(alpha = 0.26f),
                    topLeft = Offset(left, 0f),
                    size = Size(barW, h)
                )
                drawLine(
                    color = v.editorAccent.copy(alpha = 0.5f),
                    start = Offset(centerX, 0f),
                    end = Offset(centerX, h),
                    strokeWidth = 1.dp.toPx()
                )
                drawRect(
                    color = v.editorAccent,
                    topLeft = Offset(fillX - 1.dp.toPx(), h - 3.dp.toPx()),
                    size = Size(2.dp.toPx(), 3.dp.toPx())
                )
            } else {
                drawRect(
                    color = v.editorAccent.copy(alpha = 0.24f),
                    topLeft = Offset(0f, 0f),
                    size = Size(w * norm, h)
                )
                drawRect(
                    color = v.editorAccent,
                    topLeft = Offset(0f, h - 3.dp.toPx()),
                    size = Size(w * norm, 3.dp.toPx())
                )
            }
        }

        // [-]  [ACRONYM / VALUE]  [+]
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "−",
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = v.editorAccent
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = label,
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = v.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
                Text(
                    text = valueText(displayValue),
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = v.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
            Text(
                text = "+",
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = v.editorAccent
            )
        }
    }
}

@Composable
private fun VerticalEditorTab(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    val bg = if (selected) v.editorAccent else v.editorTabInactive
    val fg = if (selected) v.editorControlText else Color.White.copy(alpha = 0.85f)
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp))
            .background(bg)
            .clickable { onClick() }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = HelveticaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 8.sp,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun InlinePadSettingsPane(
    pad: PadUiModel,
    onTogglePianoMode: () -> Unit,
    onOpenWaveEditor: () -> Unit,
    onClonePad: () -> Unit,
    onRemoveAudio: () -> Unit,
    onDeletePad: () -> Unit,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(3.dp)))
            .background(v.editorWaveformBg)
            .border(1.dp, v.editorBorder, RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(3.dp)))
            .padding(6.dp)
            .testTag("inline_pad_settings_pane"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PAD ${pad.index + 1} • ${if (pad.isLoaded) pad.name else "EMPTY"}",
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = v.textPrimary,
                maxLines = 1
            )
            Text(
                text = if (pad.isLoaded) "%.2fs".format(pad.durationSec) else "NO AUDIO",
                fontFamily = HelveticaFontFamily,
                fontSize = 8.sp,
                color = v.textSecondary,
                maxLines = 1
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PadSettingActionChip(
                label = if (pad.midiKeyboardMode) "PIANO: ON" else "PIANO MODE",
                accent = if (pad.midiKeyboardMode) v.statusPositive else v.editorSecondaryAccent,
                active = pad.midiKeyboardMode,
                testTag = "inline_pad_piano_toggle",
                onClick = onTogglePianoMode,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            PadSettingActionChip(
                label = if (pad.isLoaded) "OPEN WAVE" else "LOAD AUDIO",
                accent = v.editorAccent,
                active = false,
                testTag = "inline_pad_open_editor",
                onClick = onOpenWaveEditor,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PadSettingActionChip(
                label = "CLONE",
                accent = v.accentPrimary,
                active = false,
                testTag = "inline_pad_clone",
                onClick = onClonePad,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            PadSettingActionChip(
                label = "CLEAR",
                accent = v.statusWarning,
                active = false,
                testTag = "inline_pad_remove_audio",
                onClick = onRemoveAudio,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            PadSettingActionChip(
                label = "DELETE",
                accent = v.accentRecord,
                active = false,
                testTag = "inline_pad_delete",
                onClick = onDeletePad,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
    }
}

@Composable
private fun PadSettingActionChip(
    label: String,
    accent: Color,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    val activeFg = if ((0.299f * accent.red + 0.587f * accent.green + 0.114f * accent.blue) > 0.48f) {
        Color(0xFF0E1014)
    } else Color.White
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(3.dp)))
            .background(if (active) accent else v.editorTabInactive)
            .border(1.dp, accent.copy(alpha = if (active) 1f else 0.7f), RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(3.dp)))
            .clickable { onClick() }
            .padding(horizontal = 4.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = v.bodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 8.sp,
            color = if (active) activeFg else v.textPrimary,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

private fun fetchDetailedWaveform(padIndex: Int): FloatArray? {
    val detailed = NativeEngine.getWaveformDetail(padIndex, 1024)
    if (detailed != null && detailed.isNotEmpty()) return detailed
    return NativeEngine.getWaveformPeaks(padIndex, 1024)
}

@Composable
private fun InlineSampleEditorPane(
    pad: PadUiModel,
    bpm: Float,
    isEngineRunning: Boolean,
    isCompact: Boolean,
    onUpdatePad: (PadUiModel) -> Unit,
    onRequestFullWaveEdit: () -> Unit,
    onRequestImportAudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    val scope = rememberCoroutineScope()
    var peaks by remember(pad.index, pad.isLoaded) { mutableStateOf(pad.waveform) }
    var totalFrames by remember(pad.index, pad.isLoaded) { mutableIntStateOf(0) }
    var startNorm by remember(pad.index, pad.isLoaded) { mutableFloatStateOf(0f) }
    var endNorm by remember(pad.index, pad.isLoaded) { mutableFloatStateOf(1f) }
    var playhead by remember { mutableFloatStateOf(-1f) }

    var showBarsMenu by remember { mutableStateOf(false) }
    var showCutMenu by remember { mutableStateOf(false) }
    var showToolsMenu by remember { mutableStateOf(false) }
    var showSidechainPopup by remember { mutableStateOf(false) }
    var smartStretchMode by remember(pad.index) {
        mutableStateOf(if (pad.stretchEnabled) SmartStretchMode.STRETCH else SmartStretchMode.RESAMPLE)
    }

    // Koala-style pinch-to-zoom & pan state (1x..256x, reveals individual sample dots when zoomed tightly)
    var zoomLevel by remember(pad.index, pad.isLoaded) { mutableFloatStateOf(1f) }
    var viewOffsetNorm by remember(pad.index, pad.isLoaded) { mutableFloatStateOf(0f) }
    var zoomedSamples by remember(pad.index, pad.isLoaded) { mutableStateOf<FloatArray?>(null) }

    // Per-pad mini sidechain active badge & GR readout
    var scActive by remember(pad.index) { mutableStateOf(false) }
    var scGr by remember(pad.index) { mutableFloatStateOf(0f) }

    LaunchedEffect(pad.index, showSidechainPopup, isEngineRunning) {
        while (isActive) {
            if (NativeEngine.isAvailable) {
                val mask = NativeEngine.getPadSidechainMask(pad.index)
                val p = NativeEngine.getPadSidechainParams(pad.index)
                scActive = (mask != 0L && (p[0] > 0.01f || p[2] > 0.01f)) || p[3] > 0.01f
                scGr = p[4].coerceIn(0f, 1f)
            }
            delay(if (scActive) 80L else 350L)
        }
    }

    LaunchedEffect(pad.index, pad.isLoaded, totalFrames, zoomLevel, viewOffsetNorm) {
        if (pad.isLoaded && NativeEngine.isAvailable && totalFrames > 0 && zoomLevel > 1.05f) {
            delay(35L)
            val visSpan = (1f / zoomLevel).coerceIn(0.002f, 1f)
            val startF = (viewOffsetNorm.coerceIn(0f, 1f - visSpan) * totalFrames).toInt()
            val frameCount = (visSpan * totalFrames).toInt().coerceAtLeast(16)
            val outPts = frameCount.coerceAtMost(512).coerceAtLeast(32)
            val data = withContext(Dispatchers.Default) {
                NativeEngine.getWaveformSamplesRange(pad.index, startF, frameCount, outPts)
            }
            zoomedSamples = data
        } else {
            zoomedSamples = null
        }
    }

    LaunchedEffect(pad.index, pad.isLoaded, pad.durationSec, pad.waveformVersion) {
        if (pad.isLoaded) {
            if (pad.waveform.isNotEmpty()) {
                peaks = pad.waveform
            }
            if (NativeEngine.isAvailable) {
                val frames = NativeEngine.getPadFrames(pad.index).coerceAtLeast(1)
                totalFrames = frames
                val sF = NativeEngine.getPadStartFrame(pad.index)
                val eF = NativeEngine.getPadEndFrame(pad.index).let { if (it <= sF) frames else it }
                startNorm = (sF.toFloat() / frames.toFloat()).coerceIn(0f, 0.95f)
                endNorm = (eF.toFloat() / frames.toFloat()).coerceIn((startNorm + 0.02f).coerceAtMost(1f), 1f)
                val hiRes = withContext(Dispatchers.Default) {
                    fetchDetailedWaveform(pad.index)
                }
                if (hiRes != null && hiRes.isNotEmpty()) {
                    peaks = hiRes
                }
            }
        } else {
            totalFrames = 0
            startNorm = 0f
            endNorm = 1f
            peaks = pad.waveform
        }
    }

    LaunchedEffect(pad.index, isEngineRunning, pad.isLoaded) {
        while (isActive) {
            val nextPh = if (pad.isLoaded && isEngineRunning) NativeEngine.getPadPlayhead(pad.index) else -1f
            if (abs(nextPh - playhead) > 0.002f || (nextPh < 0f && playhead >= 0f)) {
                playhead = nextPh
            }
            delay(if (nextPh >= 0f) 16L else 48L)
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(6.dp))
                .background(v.editorWaveformBg)
                .border(1.dp, Color.Black.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
        ) {
            if (!pad.isLoaded) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 24.dp)
                        .clickable { onRequestImportAudio() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "PAD %02d EMPTY • TAP TO LOAD SAMPLE".format(pad.index + 1),
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = v.editorAccent
                    )
                }
            } else {
                // Cached Koala-style ultra-detailed waveform + 2-finger pinch-to-zoom revealing individual sample dots!
                val visSpanNow = (1f / zoomLevel).coerceIn(0.002f, 1f)
                val viewStartNow = viewOffsetNorm.coerceIn(0f, (1f - visSpanNow).coerceAtLeast(0f))
                val viewEndNow = (viewStartNow + visSpanNow).coerceIn(viewStartNow + 0.001f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(pad.index, totalFrames) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val curVis0 = (1f / zoomLevel).coerceIn(0.002f, 1f)
                                val curOff0 = viewOffsetNorm.coerceIn(0f, (1f - curVis0).coerceAtLeast(0f))
                                val touchNorm = (curOff0 + (down.position.x / w).coerceIn(0f, 1f) * curVis0).coerceIn(0f, 1f)
                                val distStart = abs(touchNorm - startNorm)
                                val distEnd = abs(touchNorm - endNorm)
                                val draggingStart = distStart <= distEnd

                                var curStart = startNorm
                                var curEnd = endNorm
                                var didPinch = false

                                while (true) {
                                    val evt = awaitPointerEvent()
                                    val pressedCount = evt.changes.count { it.pressed }
                                    if (pressedCount >= 2) {
                                        didPinch = true
                                        val zoomDelta = evt.calculateZoom()
                                        val panDelta = evt.calculatePan()
                                        val nextZoom = (zoomLevel * zoomDelta).coerceIn(1f, 256f)
                                        val oldVis = (1f / zoomLevel).coerceIn(0.002f, 1f)
                                        val nextVis = (1f / nextZoom).coerceIn(0.002f, 1f)
                                        val panNorm = -(panDelta.x / w) * nextVis
                                        val centerNorm = viewOffsetNorm + oldVis * 0.5f
                                        zoomLevel = nextZoom
                                        viewOffsetNorm = (centerNorm - nextVis * 0.5f + panNorm)
                                            .coerceIn(0f, (1f - nextVis).coerceAtLeast(0f))
                                        evt.changes.forEach { it.consume() }
                                        continue
                                    }
                                    if (didPinch) {
                                        if (pressedCount == 0) break
                                        continue
                                    }
                                    val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                                    if (ch.pressed) {
                                        val curVis = (1f / zoomLevel).coerceIn(0.002f, 1f)
                                        val dx = (ch.positionChange().x / w) * curVis
                                        if (dx != 0f) {
                                            ch.consume()
                                            if (draggingStart) {
                                                curStart = (curStart + dx).coerceIn(0f, (curEnd - 0.01f).coerceAtLeast(0f))
                                                startNorm = curStart
                                            } else {
                                                curEnd = (curEnd + dx).coerceIn((curStart + 0.01f).coerceAtMost(1f), 1f)
                                                endNorm = curEnd
                                            }
                                            if (totalFrames > 0) {
                                                val sf = (curStart * totalFrames).toInt()
                                                val ef = (curEnd * totalFrames).toInt().coerceAtLeast(sf + 64)
                                                NativeEngine.setPadBounds(pad.index, sf, ef)
                                            }
                                        }
                                    } else {
                                        break
                                    }
                                }
                            }
                        }
                        .drawWithCache {
                            val w = size.width
                            val h = size.height
                            val midY = h * 0.5f
                            val ampScale = h * 0.455f
                            val zSamples = zoomedSamples
                            val detailSamples = if (zoomLevel > 1.05f && zSamples != null && zSamples.size >= 8) zSamples else null
                            val isZoomedDetail = detailSamples != null
                            // Keep waveform silky smooth like Koala without cluttering sample dots
                            val showSampleDots = false

                            val arr = peaks
                            val isDetailRms = arr.size >= 300 && (arr.size % 3 == 0)
                            val isMinMax = !isDetailRms && arr.size >= 100
                            val cols = when {
                                isDetailRms -> arr.size / 3
                                isMinMax -> arr.size / 2
                                else -> arr.size
                            }

                            val peakPath = Path()
                            val rmsPath = Path()
                            val zoomLinePath = Path()
                            val pxCols = if (!isZoomedDetail && cols > 0 && w >= 4f) {
                                cols.coerceAtMost(w.toInt().coerceIn(64, 1400))
                            } else 0

                            val spikeX = if (pxCols > 0) FloatArray(pxCols) else FloatArray(0)
                            val spikeTop = if (pxCols > 0) FloatArray(pxCols) else FloatArray(0)
                            val spikeBot = if (pxCols > 0) FloatArray(pxCols) else FloatArray(0)
                            var spikeCount = 0

                            if (detailSamples != null) {
                                val stepX = w / (detailSamples.size - 1).coerceAtLeast(1).toFloat()
                                zoomLinePath.moveTo(0f, midY - detailSamples[0].coerceIn(-1f, 1f) * ampScale)
                                for (i in 1 until detailSamples.size) {
                                    zoomLinePath.lineTo(i * stepX, midY - detailSamples[i].coerceIn(-1f, 1f) * ampScale)
                                }
                            } else if (pxCols > 1) {
                                val stepX = w / (pxCols - 1).toFloat()
                                val minArr = FloatArray(pxCols)
                                val maxArr = FloatArray(pxCols)
                                val rmsArr = FloatArray(pxCols)

                                for (px in 0 until pxCols) {
                                    val c0 = (px * cols) / pxCols
                                    val c1 = (((px + 1) * cols) / pxCols).coerceAtLeast(c0 + 1).coerceAtMost(cols)
                                    var bMin = 0f
                                    var bMax = 0f
                                    var bRms = 0f
                                    for (c in c0 until c1) {
                                        when {
                                            isDetailRms -> {
                                                val mn = arr[c * 3].coerceIn(-1f, 0f)
                                                val mx = arr[c * 3 + 1].coerceIn(0f, 1f)
                                                val rm = arr[c * 3 + 2].coerceIn(0f, 1f)
                                                if (mn < bMin) bMin = mn
                                                if (mx > bMax) bMax = mx
                                                if (rm > bRms) bRms = rm
                                            }
                                            isMinMax -> {
                                                val mn = arr[c * 2].coerceIn(-1f, 0f)
                                                val mx = arr[c * 2 + 1].coerceIn(0f, 1f)
                                                if (mn < bMin) bMin = mn
                                                if (mx > bMax) bMax = mx
                                                val est = (mx - mn) * 0.30f
                                                if (est > bRms) bRms = est
                                            }
                                            else -> {
                                                val a = abs(arr[c]).coerceIn(0f, 1f)
                                                if (-a < bMin) bMin = -a
                                                if (a > bMax) bMax = a
                                                val est = a * 0.56f
                                                if (est > bRms) bRms = est
                                            }
                                        }
                                    }
                                    minArr[px] = bMin
                                    maxArr[px] = bMax
                                    rmsArr[px] = bRms.coerceAtMost(maxOf(-bMin, bMax))
                                }

                                peakPath.moveTo(0f, midY - maxArr[0] * ampScale)
                                for (px in 1 until pxCols) {
                                    peakPath.lineTo(px * stepX, midY - maxArr[px] * ampScale)
                                }
                                for (px in pxCols - 1 downTo 0) {
                                    peakPath.lineTo(px * stepX, midY - minArr[px] * ampScale)
                                }
                                peakPath.close()

                                rmsPath.moveTo(0f, midY - rmsArr[0] * ampScale)
                                for (px in 1 until pxCols) {
                                    rmsPath.lineTo(px * stepX, midY - rmsArr[px] * ampScale)
                                }
                                for (px in pxCols - 1 downTo 0) {
                                    rmsPath.lineTo(px * stepX, midY + rmsArr[px] * ampScale)
                                }
                                rmsPath.close()

                                for (px in 0 until pxCols) {
                                    val peakSpan = maxArr[px] - minArr[px]
                                    if (peakSpan > rmsArr[px] * 2.15f + 0.03f) {
                                        spikeX[spikeCount] = px * stepX
                                        spikeTop[spikeCount] = midY - maxArr[px] * ampScale
                                        spikeBot[spikeCount] = midY - minArr[px] * ampScale
                                        spikeCount++
                                    }
                                }
                            }

                            val strokePeak = Stroke(width = 1.dp.toPx())
                            val strokeZoom = Stroke(width = 1.6.dp.toPx())
                            val dotRadiusPx = 2.6.dp.toPx()
                            val hairlinePx = 1.dp.toPx()
                            val accent = v.editorAccent
                            val secAccent = v.editorSecondaryAccent
                            val peakDimFill = accent.copy(alpha = 0.16f)
                            val rmsDimFill = accent.copy(alpha = 0.30f)
                            val peakActiveFill = accent.copy(alpha = 0.42f)
                            val peakContourColor = accent.copy(alpha = 0.88f)
                            val spikeColor = accent.copy(alpha = 0.72f)
                            val centerLineColor = Color.White.copy(alpha = 0.18f)
                            val coreHighlightColor = Color.White.copy(alpha = 0.22f)
                            val trimTint = secAccent.copy(alpha = 0.16f)
                            val trimLinePx = 2.dp.toPx()
                            val barLinePx = 1.25.dp.toPx()
                            val beatLinePx = 0.75.dp.toPx()
                            val capW = 8.dp.toPx()
                            val capH = 4.dp.toPx()

                            onDrawBehind {
                                val startX = ((startNorm - viewStartNow) / visSpanNow) * w
                                val endX = ((endNorm - viewStartNow) / visSpanNow) * w
                                val visTrimLeft = startX.coerceIn(0f, w)
                                val visTrimRight = endX.coerceIn(visTrimLeft, w)
                                val trimW = (visTrimRight - visTrimLeft).coerceAtLeast(0f)

                                drawLine(
                                    color = centerLineColor,
                                    start = Offset(0f, midY),
                                    end = Offset(w, midY),
                                    strokeWidth = 0.75.dp.toPx()
                                )

                                if (trimW > 0f) {
                                    drawRect(
                                        color = trimTint,
                                        topLeft = Offset(visTrimLeft, 0f),
                                        size = Size(trimW, h)
                                    )
                                }

                                if (detailSamples != null) {
                                    drawPath(zoomLinePath, color = accent.copy(alpha = 0.35f), style = strokeZoom)
                                    if (trimW > 0f) {
                                        clipRect(left = visTrimLeft, top = 0f, right = visTrimRight, bottom = h) {
                                            drawPath(zoomLinePath, color = accent, style = strokeZoom)
                                            if (showSampleDots) {
                                                val stepX = w / (detailSamples.size - 1).coerceAtLeast(1).toFloat()
                                                // Subsample dot stride only if >140 dots so each Koala dot stays crisp & readable
                                                val stride = (detailSamples.size / 140).coerceAtLeast(1)
                                                var i = 0
                                                while (i < detailSamples.size) {
                                                    val dx = i * stepX
                                                    val dy = midY - detailSamples[i].coerceIn(-1f, 1f) * ampScale
                                                    drawCircle(Color.White, radius = dotRadiusPx, center = Offset(dx, dy))
                                                    drawCircle(accent, radius = dotRadiusPx * 0.65f, center = Offset(dx, dy))
                                                    i += stride
                                                }
                                            }
                                        }
                                    }
                                } else if (pxCols > 1) {
                                    drawPath(peakPath, color = peakDimFill)
                                    drawPath(rmsPath, color = rmsDimFill)

                                    clipRect(left = visTrimLeft, top = 0f, right = visTrimRight, bottom = h) {
                                        drawPath(peakPath, color = peakActiveFill)
                                        drawPath(peakPath, color = peakContourColor, style = strokePeak)
                                        drawPath(rmsPath, color = accent)
                                        for (i in 0 until spikeCount) {
                                            val sx = spikeX[i]
                                            if (sx in visTrimLeft..visTrimRight) {
                                                drawLine(
                                                    color = spikeColor,
                                                    start = Offset(sx, spikeTop[i]),
                                                    end = Offset(sx, spikeBot[i]),
                                                    strokeWidth = hairlinePx
                                                )
                                            }
                                        }
                                        drawLine(
                                            color = coreHighlightColor,
                                            start = Offset(visTrimLeft, midY),
                                            end = Offset(visTrimRight, midY),
                                            strokeWidth = 1.dp.toPx()
                                        )
                                    }
                                }

                                // Beat / bar grid lines inside trim region
                                val numGridLines = pad.stretchBeats.toInt().coerceIn(2, 16)
                                val fullTrimW = (endX - startX).coerceAtLeast(1f)
                                for (g in 1 until numGridLines) {
                                    val gx = startX + (g.toFloat() / numGridLines.toFloat()) * fullTrimW
                                    if (gx in 0f..w) {
                                        val isBarLine = (g % 4 == 0)
                                        drawLine(
                                            color = if (isBarLine) Color.White.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.12f),
                                            start = Offset(gx, 0f),
                                            end = Offset(gx, h),
                                            strokeWidth = if (isBarLine) barLinePx else beatLinePx
                                        )
                                    }
                                }

                                if (startX in 0f..w) {
                                    drawLine(secAccent, Offset(startX, 0f), Offset(startX, h), strokeWidth = trimLinePx)
                                    drawRect(secAccent, Offset(startX, 0f), Size(capW, capH))
                                    drawRect(secAccent, Offset(startX, h - capH), Size(capW, capH))
                                }
                                if (endX in 0f..w) {
                                    drawLine(secAccent, Offset(endX, 0f), Offset(endX, h), strokeWidth = trimLinePx)
                                    drawRect(secAccent, Offset((endX - capW).coerceAtLeast(0f), 0f), Size(capW, capH))
                                    drawRect(secAccent, Offset((endX - capW).coerceAtLeast(0f), h - capH), Size(capW, capH))
                                }
                            }
                        }
                )
                if (zoomLevel > 1.05f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .border(1.dp, v.editorAccent.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                            .clickable {
                                zoomLevel = 1f
                                viewOffsetNorm = 0f
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("inline_zoom_reset_chip")
                    ) {
                        Text(
                            text = if (zoomLevel >= 24f) "${zoomLevel.toInt()}x • PTS  ↺" else "${zoomLevel.toInt()}x  ↺",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = v.editorAccent
                        )
                    }
                }
                // Isolated sibling Canvas for playhead mapped to zoomed viewport
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val ph = playhead
                    if (ph in viewStartNow..viewEndNow) {
                        val px = ((ph - viewStartNow) / visSpanNow) * size.width
                        drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), strokeWidth = 2.dp.toPx())
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = "%02d %s".format(pad.index + 1, pad.name.take(9)),
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1
                )

                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(v.editorSecondaryAccent)
                            .clickable { showBarsMenu = true }
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .testTag("inline_stretch_bars_btn"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stretchBeatsLabel(pad.stretchBeats),
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isCompact) 8.sp else 9.sp,
                            color = Color.White
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Stretch Bars",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showBarsMenu,
                        onDismissRequest = { showBarsMenu = false },
                        containerColor = v.bgPanel
                    ) {
                        SmartStretchMode.entries.forEach { sm ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${sm.label} • ${sm.hint}",
                                        fontFamily = v.bodyFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        color = if (smartStretchMode == sm) v.accentPrimary else v.textPrimary
                                    )
                                },
                                onClick = {
                                    smartStretchMode = sm
                                    when (sm) {
                                        SmartStretchMode.RESAMPLE -> {
                                            NativeEngine.setPadStretchEnabled(pad.index, false)
                                            onUpdatePad(pad.copy(stretchEnabled = false))
                                        }
                                        SmartStretchMode.AUTO_BEAT -> {
                                            val autoBeats = suggestSmartStretchBeats(pad.durationSec, bpm)
                                            NativeEngine.setPadStretchBeats(pad.index, autoBeats)
                                            NativeEngine.setPadStretchEnabled(pad.index, true)
                                            onUpdatePad(pad.copy(stretchBeats = autoBeats, stretchEnabled = true))
                                        }
                                        SmartStretchMode.STRETCH, SmartStretchMode.GRANULAR -> {
                                            NativeEngine.setPadStretchEnabled(pad.index, true)
                                            onUpdatePad(pad.copy(stretchEnabled = true))
                                        }
                                    }
                                    showBarsMenu = false
                                }
                            )
                        }
                        STRETCH_BAR_OPTIONS.forEach { (beats, title) ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "$title (${bpm.toInt()} BPM)",
                                        fontFamily = v.bodyFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = if (abs(pad.stretchBeats - beats) < 0.1f) v.editorAccent else v.textPrimary
                                    )
                                },
                                onClick = {
                                    showBarsMenu = false
                                    NativeEngine.setPadStretchBeats(pad.index, beats)
                                    if (!pad.stretchEnabled) {
                                        NativeEngine.setPadStretchEnabled(pad.index, true)
                                    }
                                    smartStretchMode = SmartStretchMode.STRETCH
                                    onUpdatePad(pad.copy(stretchBeats = beats, stretchEnabled = true))
                                }
                            )
                        }
                    }
                }

                Text(
                    text = if (pad.mixerChannel >= 0) "CH${pad.mixerChannel + 1}" else "MAIN",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = v.editorAccent
                )
            }
        }

        // Horizontally scrollable Bottom Button Strip: [MODE] [STRETCH] [SC] [TOOLS]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val nextMode = when (pad.mode) {
                PadMode.ONE_SHOT -> PadMode.GATE
                PadMode.GATE -> PadMode.LOOP
                PadMode.LOOP -> PadMode.ONE_SHOT
            }
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 58.dp)
                    .minimumInteractiveComponentSize()
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.editorControlSurface)
                    .clickable {
                        NativeEngine.setPadMode(pad.index, nextMode)
                        onUpdatePad(pad.copy(mode = nextMode))
                    }
                    .padding(horizontal = 8.dp)
                    .testTag("inline_mode_btn"),
                contentAlignment = Alignment.Center
            ) {
                if (v.iconOnlyUi) {
                    Icon(
                        imageVector = when (pad.mode) {
                            PadMode.ONE_SHOT -> Icons.Filled.PlayArrow
                            PadMode.GATE -> Icons.Filled.TouchApp
                            PadMode.LOOP -> Icons.Filled.Loop
                        },
                        contentDescription = when (pad.mode) {
                            PadMode.ONE_SHOT -> "Modo 1-Shot"
                            PadMode.GATE -> "Modo Gate"
                            PadMode.LOOP -> "Modo Loop"
                        },
                        tint = v.editorSecondaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(
                        text = when (pad.mode) {
                            PadMode.ONE_SHOT -> "1-SHOT"
                            PadMode.GATE -> "GATE"
                            PadMode.LOOP -> "LOOP"
                        },
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = v.editorSecondaryAccent,
                        maxLines = 1
                    )
                }
            }

            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 68.dp)
                    .minimumInteractiveComponentSize()
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (pad.stretchEnabled) v.editorSecondaryAccent else v.editorControlSurface)
                    .clickable {
                        val modes = SmartStretchMode.entries
                        val nextModeEnum = modes[(modes.indexOf(smartStretchMode) + 1) % modes.size]
                        smartStretchMode = nextModeEnum
                        when (nextModeEnum) {
                            SmartStretchMode.RESAMPLE -> {
                                NativeEngine.setPadStretchEnabled(pad.index, false)
                                onUpdatePad(pad.copy(stretchEnabled = false))
                            }
                            SmartStretchMode.AUTO_BEAT -> {
                                val autoBeats = suggestSmartStretchBeats(pad.durationSec, bpm)
                                NativeEngine.setPadStretchBeats(pad.index, autoBeats)
                                NativeEngine.setPadStretchEnabled(pad.index, true)
                                onUpdatePad(pad.copy(stretchBeats = autoBeats, stretchEnabled = true))
                            }
                            SmartStretchMode.STRETCH, SmartStretchMode.GRANULAR -> {
                                NativeEngine.setPadStretchEnabled(pad.index, true)
                                onUpdatePad(pad.copy(stretchEnabled = true))
                            }
                        }
                    }
                    .padding(horizontal = 8.dp)
                    .testTag("inline_stretch_btn"),
                contentAlignment = Alignment.Center
            ) {
                if (v.iconOnlyUi) {
                    Icon(
                        imageVector = Icons.Filled.LinearScale,
                        contentDescription = if (pad.stretchEnabled) "Stretch ${smartStretchMode.label}" else "Stretch desligado",
                        tint = if (pad.stretchEnabled) Color.White else v.editorSecondaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(
                        text = if (pad.stretchEnabled) smartStretchMode.label else "STRETCH",
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = if (pad.stretchEnabled) Color.White else v.editorSecondaryAccent,
                        maxLines = 1
                    )
                }
            }

            // CUT (Koala Choke Group: OFF or 1..10)
            Box(modifier = Modifier.sizeIn(minWidth = 56.dp).fillMaxHeight()) {
                val cutActive = pad.chokeGroup in 1..10
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (cutActive) v.editorAccent.copy(alpha = 0.25f) else v.editorControlSurface)
                        .border(
                            width = if (cutActive) 1.dp else 0.dp,
                            color = if (cutActive) v.editorAccent else Color.Transparent,
                            shape = RoundedCornerShape(v.cornerRadiusDp)
                        )
                        .clickable { showCutMenu = true }
                        .padding(horizontal = 8.dp)
                        .testTag("inline_cut_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    if (v.iconOnlyUi && !cutActive) {
                        Icon(
                            imageVector = Icons.Filled.ContentCut,
                            contentDescription = "Grupo de corte desligado",
                            tint = v.editorSecondaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = if (cutActive) "CUT ${pad.chokeGroup}" else "CUT OFF",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = if (cutActive) v.editorAccent else v.editorSecondaryAccent,
                            maxLines = 1
                        )
                    }
                }

                DropdownMenu(
                    expanded = showCutMenu,
                    onDismissRequest = { showCutMenu = false },
                    containerColor = v.bgPopup
                ) {
                    DropdownMenuItem(
                        text = { Text("CUT OFF", fontFamily = v.bodyFont, fontSize = 11.sp, color = if (!cutActive) v.editorAccent else v.textPrimary) },
                        onClick = {
                            showCutMenu = false
                            NativeEngine.setPadChoke(pad.index, -1)
                            onUpdatePad(pad.copy(chokeGroup = -1))
                        }
                    )
                    for (group in 1..10) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "CUT $group",
                                    fontFamily = v.bodyFont,
                                    fontSize = 11.sp,
                                    color = if (pad.chokeGroup == group) v.editorAccent else v.textPrimary
                                )
                            },
                            onClick = {
                                showCutMenu = false
                                NativeEngine.setPadChoke(pad.index, group)
                                onUpdatePad(pad.copy(chokeGroup = group))
                            }
                        )
                    }
                }
            }

            // Per-Pad Mini Sidechain button (Duck + Mask + Adaptive Gullfoss EQ)
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 54.dp)
                    .minimumInteractiveComponentSize()
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (scActive) v.editorAccent.copy(alpha = 0.22f) else v.editorControlSurface)
                    .border(
                        width = if (scActive) 1.dp else 0.dp,
                        color = if (scActive) v.editorAccent else Color.Transparent,
                        shape = RoundedCornerShape(v.cornerRadiusDp)
                    )
                    .clickable { showSidechainPopup = true }
                    .padding(horizontal = 8.dp)
                    .testTag("inline_sc_btn"),
                contentAlignment = Alignment.Center
            ) {
                if (v.iconOnlyUi && scGr <= 0.04f) {
                    Icon(
                        imageVector = Icons.Filled.Compress,
                        contentDescription = if (scActive) "Sidechain ativo" else "Sidechain",
                        tint = if (scActive) v.editorAccent else v.editorSecondaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(
                        text = if (scGr > 0.04f) "SC ${(scGr * 100).toInt()}" else if (scActive) "SC •" else "SC",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = if (scActive) v.editorAccent else v.editorSecondaryAccent,
                        maxLines = 1
                    )
                }
            }

            Box(modifier = Modifier.sizeIn(minWidth = 58.dp).fillMaxHeight()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.editorControlSurface)
                        .clickable { showToolsMenu = true }
                        .padding(horizontal = 8.dp)
                        .testTag("inline_tools_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    if (v.iconOnlyUi) {
                        Icon(
                            imageVector = Icons.Filled.Build,
                            contentDescription = "Ferramentas do sample",
                            tint = v.editorSecondaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = "TOOLS",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = v.editorSecondaryAccent,
                            maxLines = 1
                        )
                    }
                }

                DropdownMenu(
                    expanded = showToolsMenu,
                    onDismissRequest = { showToolsMenu = false },
                    containerColor = v.bgPopup
                ) {
                    DropdownMenuItem(
                        text = { Text("FULL WAVE EDITOR", fontFamily = v.bodyFont, fontSize = 11.sp, color = v.editorAccent) },
                        onClick = {
                            showToolsMenu = false
                            onRequestFullWaveEdit()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("NORMALIZE", fontFamily = v.bodyFont, fontSize = 11.sp, color = v.textPrimary) },
                        onClick = {
                            showToolsMenu = false
                            scope.launch(Dispatchers.Default) {
                                if (NativeEngine.normalizeSample(pad.index)) {
                                    val newWf = fetchDetailedWaveform(pad.index)
                                    val thumbWf = NativeEngine.getWaveformPeaks(pad.index, 64)
                                    withContext(Dispatchers.Main) {
                                        if (newWf != null) peaks = newWf
                                        onUpdatePad(pad.copy(waveform = thumbWf ?: pad.waveform))
                                    }
                                }
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("REVERSE", fontFamily = v.bodyFont, fontSize = 11.sp, color = v.textPrimary) },
                        onClick = {
                            showToolsMenu = false
                            scope.launch(Dispatchers.Default) {
                                if (NativeEngine.reverseSample(pad.index)) {
                                    val newWf = fetchDetailedWaveform(pad.index)
                                    val thumbWf = NativeEngine.getWaveformPeaks(pad.index, 64)
                                    withContext(Dispatchers.Main) {
                                        if (newWf != null) peaks = newWf
                                        onUpdatePad(pad.copy(waveform = thumbWf ?: pad.waveform))
                                    }
                                }
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("FADE IN", fontFamily = v.bodyFont, fontSize = 11.sp, color = v.textPrimary) },
                        onClick = {
                            showToolsMenu = false
                            scope.launch(Dispatchers.Default) {
                                if (NativeEngine.fadeSample(pad.index, true, 2400)) {
                                    val newWf = fetchDetailedWaveform(pad.index)
                                    val thumbWf = NativeEngine.getWaveformPeaks(pad.index, 64)
                                    withContext(Dispatchers.Main) {
                                        if (newWf != null) peaks = newWf
                                        onUpdatePad(pad.copy(waveform = thumbWf ?: pad.waveform))
                                    }
                                }
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("FADE OUT", fontFamily = v.bodyFont, fontSize = 11.sp, color = v.textPrimary) },
                        onClick = {
                            showToolsMenu = false
                            scope.launch(Dispatchers.Default) {
                                if (NativeEngine.fadeSample(pad.index, false, 3600)) {
                                    val newWf = fetchDetailedWaveform(pad.index)
                                    val thumbWf = NativeEngine.getWaveformPeaks(pad.index, 64)
                                    withContext(Dispatchers.Main) {
                                        if (newWf != null) peaks = newWf
                                        onUpdatePad(pad.copy(waveform = thumbWf ?: pad.waveform))
                                    }
                                }
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("REPLACE AUDIO FILE", fontFamily = v.bodyFont, fontSize = 11.sp, color = v.editorSecondaryAccent) },
                        onClick = {
                            showToolsMenu = false
                            onRequestImportAudio()
                        }
                    )
                }
            }
        }
    }

    if (showSidechainPopup) {
        PadMiniSidechainPopup(
            targetPadIndex = pad.index,
            onStateChanged = {
                val mask = NativeEngine.getPadSidechainMask(pad.index)
                val p = NativeEngine.getPadSidechainParams(pad.index)
                scActive = (mask != 0L && (p[0] > 0.01f || p[2] > 0.01f)) || p[3] > 0.01f
            },
            onDismiss = { showSidechainPopup = false }
        )
    }
}

@Composable
private fun InlineMixEqPane(
    pad: PadUiModel,
    onUpdatePad: (PadUiModel) -> Unit,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    var eqEnabled by remember(pad.index, pad.eq.enabled) { mutableStateOf(pad.eq.enabled) }
    var lowFreq by remember(pad.index, pad.eq.lowFreq) { mutableFloatStateOf(pad.eq.lowFreq) }
    var lowGain by remember(pad.index, pad.eq.lowGainDb) { mutableFloatStateOf(pad.eq.lowGainDb) }
    var midFreq by remember(pad.index, pad.eq.midFreq) { mutableFloatStateOf(pad.eq.midFreq) }
    var midGain by remember(pad.index, pad.eq.midGainDb) { mutableFloatStateOf(pad.eq.midGainDb) }
    var midQ by remember(pad.index, pad.eq.midQ) { mutableFloatStateOf(pad.eq.midQ) }
    var highFreq by remember(pad.index, pad.eq.highFreq) { mutableFloatStateOf(pad.eq.highFreq) }
    var highGain by remember(pad.index, pad.eq.highGainDb) { mutableFloatStateOf(pad.eq.highGainDb) }

    var lowDynamic by remember(pad.index, pad.eq.lowDynamic) { mutableStateOf(pad.eq.lowDynamic) }
    var lowDynThresh by remember(pad.index, pad.eq.lowDynThresholdDb) { mutableFloatStateOf(pad.eq.lowDynThresholdDb) }
    var lowDynRange by remember(pad.index, pad.eq.lowDynRangeDb) { mutableFloatStateOf(pad.eq.lowDynRangeDb) }
    var lowMask by remember(pad.index, pad.eq.lowMask) { mutableStateOf(pad.eq.lowMask) }
    var lowMaskSens by remember(pad.index, pad.eq.lowMaskSens) { mutableFloatStateOf(pad.eq.lowMaskSens) }

    var midDynamic by remember(pad.index, pad.eq.midDynamic) { mutableStateOf(pad.eq.midDynamic) }
    var midDynThresh by remember(pad.index, pad.eq.midDynThresholdDb) { mutableFloatStateOf(pad.eq.midDynThresholdDb) }
    var midDynRange by remember(pad.index, pad.eq.midDynRangeDb) { mutableFloatStateOf(pad.eq.midDynRangeDb) }
    var midMask by remember(pad.index, pad.eq.midMask) { mutableStateOf(pad.eq.midMask) }
    var midMaskSens by remember(pad.index, pad.eq.midMaskSens) { mutableFloatStateOf(pad.eq.midMaskSens) }

    var highDynamic by remember(pad.index, pad.eq.highDynamic) { mutableStateOf(pad.eq.highDynamic) }
    var highDynThresh by remember(pad.index, pad.eq.highDynThresholdDb) { mutableFloatStateOf(pad.eq.highDynThresholdDb) }
    var highDynRange by remember(pad.index, pad.eq.highDynRangeDb) { mutableFloatStateOf(pad.eq.highDynRangeDb) }
    var highMask by remember(pad.index, pad.eq.highMask) { mutableStateOf(pad.eq.highMask) }
    var highMaskSens by remember(pad.index, pad.eq.highMaskSens) { mutableFloatStateOf(pad.eq.highMaskSens) }

    var activeBand by remember { mutableIntStateOf(1) }
    var popupBandIndex by remember { mutableStateOf<Int?>(null) }
    var showBusDropdown by remember { mutableStateOf(false) }
    var showAdsrPane by remember { mutableStateOf(false) }
    // User-added custom parametric peaking bands via double-tap (freq, gainDb, q)
    val extraBands = remember(pad.index) { mutableStateListOf<Triple<Float, Float, Float>>() }
    var activeExtraBand by remember(pad.index) { mutableIntStateOf(-1) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var lastTapX by remember { mutableFloatStateOf(-999f) }
    var lastTapY by remember { mutableFloatStateOf(-999f) }

    // Zero-allocation real-time FFT + Pro-Q 4 dynamic/mask telemetry buffers
    val telemetryRaw = remember { FloatArray(134) }
    val smoothPre = remember(pad.index) { FloatArray(64) }
    val smoothPost = remember(pad.index) { FloatArray(64) }
    val liveDynDb = remember(pad.index) { FloatArray(3) }
    val liveMaskDb = remember(pad.index) { FloatArray(3) }
    var frameTick by remember { mutableLongStateOf(0L) }
    var popupLiveDyn by remember { mutableFloatStateOf(0f) }
    var popupLiveMask by remember { mutableFloatStateOf(0f) }

    // Pre-allocated Path objects (reused every frame via .reset() -> zero GC pressure!)
    val curvePath = remember { Path() }
    val dynCurvePath = remember { Path() }
    val fillPath = remember { Path() }
    val preSpecFill = remember { Path() }
    val preSpecLine = remember { Path() }
    val postSpecFill = remember { Path() }
    val postSpecLine = remember { Path() }
    val maskCutFill = remember { Path() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }

    // Register active pad for zero-overhead C++ lock-free Pre/Post FFT monitoring
    DisposableEffect(pad.index) {
        NativeEngine.setEqMonitorPad(pad.index)
        // Push persisted Dynamic/Mask EQ params directly into C++ DSP
        NativeEngine.setPadEqDynamic(pad.index, 0, pad.eq.lowDynamic, pad.eq.lowDynThresholdDb, pad.eq.lowDynRangeDb)
        NativeEngine.setPadEqMask(pad.index, 0, pad.eq.lowMask, pad.eq.lowMaskSens)
        NativeEngine.setPadEqDynamic(pad.index, 1, pad.eq.midDynamic, pad.eq.midDynThresholdDb, pad.eq.midDynRangeDb)
        NativeEngine.setPadEqMask(pad.index, 1, pad.eq.midMask, pad.eq.midMaskSens)
        NativeEngine.setPadEqDynamic(pad.index, 2, pad.eq.highDynamic, pad.eq.highDynThresholdDb, pad.eq.highDynRangeDb)
        NativeEngine.setPadEqMask(pad.index, 2, pad.eq.highMask, pad.eq.highMaskSens)
        onDispose {
            NativeEngine.setEqMonitorPad(-1)
        }
    }

    // Display-synced 60/120fps telemetry polling (invalidates ONLY Canvas draw phase!)
    // Automatically sleeps while audio is silent so idle EQ tabs burn near-zero CPU/GPU on mid-range phones.
    LaunchedEffect(pad.index) {
        if (!NativeEngine.isAvailable) return@LaunchedEffect
        var lastNanos = 0L
        var idleFrames = 0
        while (isActive) {
            if (idleFrames >= 12) {
                delay(48L)
                if (NativeEngine.readLiveEqTelemetry(telemetryRaw)) {
                    var rawEnergy = 0f
                    for (i in 0 until 134) {
                        val a = abs(telemetryRaw[i])
                        if (a > rawEnergy) rawEnergy = a
                    }
                    if (rawEnergy > 0.002f) {
                        idleFrames = 0
                        lastNanos = 0L
                    }
                }
                continue
            }
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) * 1e-9f).coerceIn(0.004f, 0.1f)
                lastNanos = nanos
                if (NativeEngine.readLiveEqTelemetry(telemetryRaw)) {
                    applySpectrumBallistics(smoothPre, telemetryRaw, 0, dt)
                    applySpectrumBallistics(smoothPost, telemetryRaw, 64, dt)
                    val meterAlpha = (1f - exp(-dt * 26f)).coerceIn(0.05f, 1f)
                    var peakEnergy = 0f
                    for (i in 0 until 64) {
                        if (smoothPre[i] > peakEnergy) peakEnergy = smoothPre[i]
                        if (smoothPost[i] > peakEnergy) peakEnergy = smoothPost[i]
                    }
                    for (b in 0..2) {
                        val targetD = telemetryRaw[128 + b]
                        val targetM = telemetryRaw[131 + b]
                        liveDynDb[b] += (targetD - liveDynDb[b]) * meterAlpha
                        liveMaskDb[b] += (targetM - liveMaskDb[b]) * meterAlpha
                        if (abs(liveDynDb[b]) > peakEnergy) peakEnergy = abs(liveDynDb[b])
                        if (abs(liveMaskDb[b]) > peakEnergy) peakEnergy = abs(liveMaskDb[b])
                    }
                    popupBandIndex?.let { bIdx ->
                        popupLiveDyn = liveDynDb[bIdx]
                        popupLiveMask = liveMaskDb[bIdx]
                    }
                    if (peakEnergy < 0.002f) {
                        idleFrames++
                    } else {
                        idleFrames = 0
                    }
                    frameTick = nanos
                } else {
                    idleFrames++
                }
            }
        }
    }

    val sr = 48000f
    val lowCoeffs = remember(lowFreq, lowGain) { computeLowShelfCoeffs(lowFreq, lowGain, 0.707f, sr) }
    val midCoeffs = remember(midFreq, midGain, midQ) { computePeakingCoeffs(midFreq, midGain, midQ, sr) }
    val highCoeffs = remember(highFreq, highGain) { computeHighShelfCoeffs(highFreq, highGain, 0.707f, sr) }

    fun pushEqCommit() {
        onUpdatePad(
            pad.copy(
                eq = PadEqConfig(
                    enabled = eqEnabled,
                    lowFreq = lowFreq,
                    lowGainDb = lowGain,
                    midFreq = midFreq,
                    midGainDb = midGain,
                    midQ = midQ,
                    highFreq = highFreq,
                    highGainDb = highGain,
                    lowDynamic = lowDynamic,
                    lowDynThresholdDb = lowDynThresh,
                    lowDynRangeDb = lowDynRange,
                    lowMask = lowMask,
                    lowMaskSens = lowMaskSens,
                    midDynamic = midDynamic,
                    midDynThresholdDb = midDynThresh,
                    midDynRangeDb = midDynRange,
                    midMask = midMask,
                    midMaskSens = midMaskSens,
                    highDynamic = highDynamic,
                    highDynThresholdDb = highDynThresh,
                    highDynRangeDb = highDynRange,
                    highMask = highMask,
                    highMaskSens = highMaskSens
                )
            )
        )
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (showAdsrPane) {
            RetroAdsrEnvelopeEditor(
                pad = pad,
                compact = true,
                onUpdatePad = onUpdatePad,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(6.dp))
                .background(v.bgPanelDeep)
                .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                .testTag("inline_eq_graph")
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(pad.index) {
                        val minF = 30f
                        val maxF = 18000f
                        val logMin = ln(minF)
                        val logMax = ln(maxF)

                        fun freqToX(f: Float, w: Float): Float =
                            ((ln(f.coerceIn(minF, maxF)) - logMin) / (logMax - logMin)) * w

                        fun gainToY(g: Float, h: Float): Float =
                            ((15f - g.coerceIn(-15f, 15f)) / 30f) * h

                        fun xToFreq(x: Float, w: Float): Float =
                            exp(logMin + (x / w).coerceIn(0f, 1f) * (logMax - logMin))

                        fun yToGain(y: Float, h: Float): Float =
                            (15f - ((y / h).coerceIn(0f, 1f) * 30f)).coerceIn(-15f, 15f)

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)

                            val lx = freqToX(lowFreq, w); val ly = gainToY(lowGain, h)
                            val mx = freqToX(midFreq, w); val my = gainToY(midGain, h)
                            val hx = freqToX(highFreq, w); val hy = gainToY(highGain, h)

                            val dL = hypotSq(down.position.x - lx, down.position.y - ly)
                            val dM = hypotSq(down.position.x - mx, down.position.y - my)
                            val dH = hypotSq(down.position.x - hx, down.position.y - hy)

                            // Check custom double-tap-created peaking bands first if tapped close
                            var pickedExtra = -1
                            var bestExtraDist = 36f * 36f
                            for (i in extraBands.indices) {
                                val b = extraBands[i]
                                val bx = freqToX(b.first, w)
                                val by = gainToY(b.second, h)
                                val d = hypotSq(down.position.x - bx, down.position.y - by)
                                if (d < bestExtraDist) {
                                    bestExtraDist = d
                                    pickedExtra = i
                                }
                            }

                            val picked = when {
                                pickedExtra >= 0 -> 100 + pickedExtra
                                dL <= dM && dL <= dH -> 0
                                dM <= dH -> 1
                                else -> 2
                            }
                            if (pickedExtra >= 0) {
                                activeExtraBand = pickedExtra
                            } else {
                                activeExtraBand = -1
                                activeBand = picked
                            }

                            val downPos = down.position
                            val downTime = down.uptimeMillis
                            var movedFar = false
                            var openedPopup = false
                            var lastSentFreq = when {
                                pickedExtra >= 0 -> extraBands[pickedExtra].first
                                picked == 0 -> lowFreq
                                picked == 1 -> midFreq
                                else -> highFreq
                            }
                            var lastSentGain = when {
                                pickedExtra >= 0 -> extraBands[pickedExtra].second
                                picked == 0 -> lowGain
                                picked == 1 -> midGain
                                else -> highGain
                            }

                            while (true) {
                                val evt = awaitPointerEvent()
                                val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                                if (ch.pressed) {
                                    val dx = ch.position.x - downPos.x
                                    val dy = ch.position.y - downPos.y
                                    val distSq = hypotSq(dx, dy)
                                    if (distSq > 64f) movedFar = true

                                    // Stationary hold on core EQ band pin (~500ms) opens Pro-Q Mini Dynamic/Mask popup
                                    if (pickedExtra < 0 && !movedFar && !openedPopup && (ch.uptimeMillis - downTime) >= 500L) {
                                        openedPopup = true
                                        popupBandIndex = picked
                                        ch.consume()
                                        continue
                                    }

                                    if (movedFar && !openedPopup) {
                                        ch.consume()
                                        val newF = xToFreq(ch.position.x, w)
                                        val newG = yToGain(ch.position.y, h)
                                        if (pickedExtra >= 0 && pickedExtra < extraBands.size) {
                                            val prevQ = extraBands[pickedExtra].third
                                            val cf = newF.coerceIn(40f, 16000f)
                                            extraBands[pickedExtra] = Triple(cf, newG, prevQ)
                                            // Drive the closest core DSP band subtly in real time for live audio response
                                            when {
                                                cf < 280f -> NativeEngine.setPadEqLow(pad.index, cf.coerceIn(30f, 450f), (lowGain + newG * 0.5f).coerceIn(-15f, 15f))
                                                cf > 3200f -> NativeEngine.setPadEqHigh(pad.index, cf.coerceIn(1500f, 16000f), (highGain + newG * 0.5f).coerceIn(-15f, 15f))
                                                else -> NativeEngine.setPadEqMid(pad.index, cf.coerceIn(120f, 6500f), (midGain + newG * 0.5f).coerceIn(-15f, 15f), midQ)
                                            }
                                        } else {
                                            when (picked) {
                                                0 -> {
                                                    val cf = newF.coerceIn(30f, 450f)
                                                    lowFreq = cf
                                                    lowGain = newG
                                                    if (abs(cf - lastSentFreq) > 0.35f || abs(newG - lastSentGain) > 0.04f) {
                                                        lastSentFreq = cf
                                                        lastSentGain = newG
                                                        NativeEngine.setPadEqLow(pad.index, cf, newG)
                                                    }
                                                }
                                                1 -> {
                                                    val cf = newF.coerceIn(120f, 6500f)
                                                    midFreq = cf
                                                    midGain = newG
                                                    if (abs(cf - lastSentFreq) > 0.35f || abs(newG - lastSentGain) > 0.04f) {
                                                        lastSentFreq = cf
                                                        lastSentGain = newG
                                                        NativeEngine.setPadEqMid(pad.index, cf, newG, midQ)
                                                    }
                                                }
                                                else -> {
                                                    val cf = newF.coerceIn(1500f, 16000f)
                                                    highFreq = cf
                                                    highGain = newG
                                                    if (abs(cf - lastSentFreq) > 0.35f || abs(newG - lastSentGain) > 0.04f) {
                                                        lastSentFreq = cf
                                                        lastSentGain = newG
                                                        NativeEngine.setPadEqHigh(pad.index, cf, newG)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    // Detect quick double-tap to CREATE a new parametric band (or DELETE custom band)
                                    val isQuickTap = !movedFar && !openedPopup && (ch.uptimeMillis - downTime) < 320L
                                    if (isQuickTap) {
                                        val sincePrev = ch.uptimeMillis - lastTapTimeMs
                                        val distPrev = hypotSq(downPos.x - lastTapX, downPos.y - lastTapY)
                                        if (sincePrev in 40L..340L && distPrev < 48f * 48f) {
                                            if (pickedExtra >= 0 && pickedExtra < extraBands.size) {
                                                extraBands.removeAt(pickedExtra)
                                                activeExtraBand = -1
                                            } else if (extraBands.size < 6) {
                                                val spawnF = xToFreq(downPos.x, w).coerceIn(40f, 16000f)
                                                val spawnG = yToGain(downPos.y, h).coerceIn(-12f, 12f)
                                                extraBands.add(Triple(spawnF, spawnG, 1.4f))
                                                activeExtraBand = extraBands.lastIndex
                                                // Engage live audio right away
                                                when {
                                                    spawnF < 280f -> NativeEngine.setPadEqLow(pad.index, spawnF.coerceIn(30f, 450f), (lowGain + spawnG * 0.5f).coerceIn(-15f, 15f))
                                                    spawnF > 3200f -> NativeEngine.setPadEqHigh(pad.index, spawnF.coerceIn(1500f, 16000f), (highGain + spawnG * 0.5f).coerceIn(-15f, 15f))
                                                    else -> NativeEngine.setPadEqMid(pad.index, spawnF.coerceIn(120f, 6500f), (midGain + spawnG * 0.5f).coerceIn(-15f, 15f), midQ)
                                                }
                                            }
                                            lastTapTimeMs = 0L
                                            break
                                        } else {
                                            lastTapTimeMs = ch.uptimeMillis
                                            lastTapX = downPos.x
                                            lastTapY = downPos.y
                                        }
                                    }

                                    // Flush final exact drag coordinates on release
                                    if (!openedPopup && movedFar && pickedExtra < 0) {
                                        when (picked) {
                                            0 -> NativeEngine.setPadEqLow(pad.index, lowFreq, lowGain)
                                            1 -> NativeEngine.setPadEqMid(pad.index, midFreq, midGain, midQ)
                                            else -> NativeEngine.setPadEqHigh(pad.index, highFreq, highGain)
                                        }
                                    }
                                    if (pickedExtra < 0 && !openedPopup && !movedFar && (ch.uptimeMillis - downTime) >= 480L) {
                                        popupBandIndex = picked
                                    } else if (!openedPopup && pickedExtra < 0) {
                                        pushEqCommit()
                                    }
                                    break
                                }
                            }
                        }
                    }
            ) {
                // Reading frameTick ONLY inside DrawScope guarantees 0% Compose tree recomposition at 60/120fps
                @Suppress("UNUSED_VARIABLE")
                val tick = frameTick

                val w = size.width
                val h = size.height
                val minF = 30f
                val maxF = 18000f
                val logMin = ln(minF)
                val logMax = ln(maxF)

                fun freqToX(f: Float): Float =
                    ((ln(f.coerceIn(minF, maxF)) - logMin) / (logMax - logMin)) * w

                fun gainToY(g: Float): Float =
                    ((15f - g.coerceIn(-15f, 15f)) / 30f) * h

                for (db in listOf(12f, 6f, 0f, -6f, -12f)) {
                    val y = gainToY(db)
                    drawLine(
                        color = if (db == 0f) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                for (freqMark in listOf(50f, 100f, 200f, 500f, 1000f, 2000f, 5000f, 10000f)) {
                    val x = freqToX(freqMark)
                    val major = (freqMark == 100f || freqMark == 1000f || freqMark == 10000f)
                    drawLine(
                        color = if (major) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val bins = smoothPre.size
                val anyMaskActive = (lowMask || midMask || highMask)
                val anyDynActive = (lowDynamic || midDynamic || highDynamic)

                // 1. Pre-EQ live ghost FFT spectrum (subtle translucent reference)
                preSpecFill.reset(); preSpecLine.reset()
                postSpecFill.reset(); postSpecLine.reset()
                maskCutFill.reset()
                preSpecFill.moveTo(0f, h)
                postSpecFill.moveTo(0f, h)
                var hasPrePostDelta = false
                for (i in 0 until bins) {
                    val px = (i.toFloat() / (bins - 1).coerceAtLeast(1)) * w
                    val preY = h - (smoothPre[i] * h * 0.90f)
                    val postY = h - (smoothPost[i] * h * 0.90f)
                    if (i == 0) {
                        preSpecLine.moveTo(px, preY)
                        postSpecLine.moveTo(px, postY)
                    } else {
                        preSpecLine.lineTo(px, preY)
                        postSpecLine.lineTo(px, postY)
                    }
                    preSpecFill.lineTo(px, preY)
                    postSpecFill.lineTo(px, postY)
                    if (smoothPre[i] - smoothPost[i] > 0.015f) hasPrePostDelta = true
                }
                preSpecFill.lineTo(w, h); preSpecFill.close()
                postSpecFill.lineTo(w, h); postSpecFill.close()

                drawPath(preSpecFill, color = Color.White.copy(alpha = 0.07f))
                drawPath(preSpecLine, color = Color.White.copy(alpha = 0.24f), style = Stroke(width = 1.dp.toPx()))

                // 2. Post-EQ live FFT spectrum (rich Pro-Q style vertical gradient fill)
                drawPath(
                    postSpecFill,
                    brush = Brush.verticalGradient(
                        0f to v.editorAccent.copy(alpha = 0.36f),
                        1f to v.editorAccent.copy(alpha = 0.03f),
                        startY = 0f,
                        endY = h
                    )
                )
                drawPath(postSpecLine, color = v.editorAccent.copy(alpha = 0.85f), style = Stroke(width = 1.4.dp.toPx()))

                // 3. Live Mask EQ / Resonance Suppression reduction shading (coral delta region)
                if ((anyMaskActive || anyDynActive) && hasPrePostDelta) {
                    maskCutFill.moveTo(0f, h - (smoothPre[0] * h * 0.90f))
                    for (i in 1 until bins) {
                        val px = (i.toFloat() / (bins - 1).coerceAtLeast(1)) * w
                        val preY = h - (smoothPre[i] * h * 0.90f)
                        maskCutFill.lineTo(px, preY)
                    }
                    for (i in bins - 1 downTo 0) {
                        val px = (i.toFloat() / (bins - 1).coerceAtLeast(1)) * w
                        val postVal = minOf(smoothPre[i], smoothPost[i])
                        val postY = h - (postVal * h * 0.90f)
                        maskCutFill.lineTo(px, postY)
                    }
                    maskCutFill.close()
                    val maskTint = if (anyMaskActive) Color(0xFFFF6B6B) else Color(0xFF4FC3F7)
                    drawPath(maskCutFill, color = maskTint.copy(alpha = 0.34f))
                }

                // 4. Static EQ Curve + Fill (Core 3 + custom double-tap peaking bands)
                val extraCoeffs = extraBands.map { (ef, eg, eq) -> computePeakingCoeffs(ef, eg, eq, sr) }
                curvePath.reset(); fillPath.reset()
                val zeroY = gainToY(0f)
                fillPath.moveTo(0f, zeroY)
                val steps = 64
                for (i in 0..steps) {
                    val t = i.toFloat() / steps.toFloat()
                    val f = exp(logMin + t * (logMax - logMin))
                    var dbTotal = if (eqEnabled) {
                        biquadMagDb(lowCoeffs, f, sr) +
                            biquadMagDb(midCoeffs, f, sr) +
                            biquadMagDb(highCoeffs, f, sr)
                    } else 0f
                    if (eqEnabled) {
                        for (ec in extraCoeffs) {
                            dbTotal += biquadMagDb(ec, f, sr)
                        }
                    }
                    val px = t * w
                    val py = gainToY(dbTotal)
                    if (i == 0) curvePath.moveTo(px, py) else curvePath.lineTo(px, py)
                    fillPath.lineTo(px, py)
                }
                fillPath.lineTo(w, zeroY); fillPath.close()

                val curveColor = if (eqEnabled) v.editorSecondaryAccent else v.textSecondary
                drawPath(fillPath, color = curveColor.copy(alpha = 0.20f))
                drawPath(curvePath, color = curveColor, style = Stroke(width = 2.dp.toPx()))

                // 5. Real-time Animated Dynamic + Mask Deflected Curve (FabFilter Pro-Q 4 style!)
                val effLowDelta = if (eqEnabled) liveDynDb[0] + liveMaskDb[0] else 0f
                val effMidDelta = if (eqEnabled) liveDynDb[1] + liveMaskDb[1] else 0f
                val effHighDelta = if (eqEnabled) liveDynDb[2] + liveMaskDb[2] else 0f
                if (eqEnabled && (abs(effLowDelta) > 0.08f || abs(effMidDelta) > 0.08f || abs(effHighDelta) > 0.08f)) {
                    val dynLowC = computeLowShelfCoeffs(lowFreq, lowGain + effLowDelta, 0.707f, sr)
                    val dynMidC = computePeakingCoeffs(midFreq, midGain + effMidDelta, midQ, sr)
                    val dynHighC = computeHighShelfCoeffs(highFreq, highGain + effHighDelta, 0.707f, sr)
                    dynCurvePath.reset()
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps.toFloat()
                        val f = exp(logMin + t * (logMax - logMin))
                        val dbDyn = biquadMagDb(dynLowC, f, sr) + biquadMagDb(dynMidC, f, sr) + biquadMagDb(dynHighC, f, sr)
                        val px = t * w
                        val py = gainToY(dbDyn)
                        if (i == 0) dynCurvePath.moveTo(px, py) else dynCurvePath.lineTo(px, py)
                    }
                    drawPath(
                        dynCurvePath,
                        color = if (anyMaskActive) Color(0xFFFF8A80) else Color(0xFF4FC3F7),
                        style = Stroke(width = 2.2.dp.toPx(), pathEffect = dashEffect)
                    )
                }

                // 6. Band Nodes + Dynamic Range Vertical Bars + Live Gliding Dots + Mask Pulse Rings
                val dynFlags = arrayOf(lowDynamic, midDynamic, highDynamic)
                val dynRanges = floatArrayOf(lowDynRange, midDynRange, highDynRange)
                val maskFlags = arrayOf(lowMask, midMask, highMask)
                val baseFreqs = floatArrayOf(lowFreq, midFreq, highFreq)
                val baseGains = floatArrayOf(lowGain, midGain, highGain)
                val liveDeltas = floatArrayOf(effLowDelta, effMidDelta, effHighDelta)

                for (idx in 0..2) {
                    val px = freqToX(baseFreqs[idx])
                    val py = gainToY(baseGains[idx])
                    val pt = Offset(px, py)
                    val isActive = idx == activeBand

                    // Dynamic EQ range indicator bar & gliding live dot (Pro-Q 4 style)
                    if (dynFlags[idx]) {
                        val rangeEndY = gainToY(baseGains[idx] + dynRanges[idx])
                        drawLine(
                            color = Color(0xFF4FC3F7).copy(alpha = 0.7f),
                            start = pt,
                            end = Offset(px, rangeEndY),
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = Color(0xFF4FC3F7),
                            start = Offset(px - 4.dp.toPx(), rangeEndY),
                            end = Offset(px + 4.dp.toPx(), rangeEndY),
                            strokeWidth = 1.6.dp.toPx()
                        )
                        drawCircle(
                            color = Color(0xFF4FC3F7),
                            radius = 11.dp.toPx(),
                            center = pt,
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                    }

                    // Mask EQ pulsing resonance ring reacting to liveMaskDb
                    if (maskFlags[idx]) {
                        val cutIntensity = (abs(liveMaskDb[idx]) / 10f).coerceIn(0f, 1f)
                        drawCircle(
                            color = Color(0xFFFF6B6B).copy(alpha = 0.35f + cutIntensity * 0.65f),
                            radius = (8f + cutIntensity * 9f).dp.toPx(),
                            center = pt,
                            style = Stroke(width = (1.4f + cutIntensity * 1.4f).dp.toPx())
                        )
                    }

                    // Animated live gain bead moving off the static pin during dynamic/mask ducking
                    if (abs(liveDeltas[idx]) > 0.08f) {
                        val liveY = gainToY(baseGains[idx] + liveDeltas[idx])
                        drawCircle(
                            color = if (liveMaskDb[idx] < -0.2f) Color(0xFFFF6B6B) else Color(0xFF4FC3F7),
                            radius = 3.8.dp.toPx(),
                            center = Offset(px, liveY)
                        )
                    }

                    drawCircle(
                        color = v.editorAccent.copy(alpha = if (isActive) 0.30f else 0.16f),
                        radius = if (isActive) 14.dp.toPx() else 10.dp.toPx(),
                        center = pt
                    )
                    drawCircle(
                        color = if (eqEnabled) v.editorAccent else v.textSecondary,
                        radius = 4.5.dp.toPx(),
                        center = pt
                    )
                }

                // 7. User-added Custom Parametric Peaking Pins (double-tap empty space to add, double-tap pin to remove)
                for (i in extraBands.indices) {
                    val b = extraBands[i]
                    val pt = Offset(freqToX(b.first), gainToY(b.second))
                    val isSel = i == activeExtraBand
                    drawCircle(
                        color = v.accentSecondary.copy(alpha = if (isSel) 0.36f else 0.20f),
                        radius = if (isSel) 13.dp.toPx() else 9.5.dp.toPx(),
                        center = pt
                    )
                    drawCircle(
                        color = v.accentSecondary,
                        radius = 4.2.dp.toPx(),
                        center = pt
                    )
                    drawCircle(
                        color = v.textPrimary,
                        radius = 1.6.dp.toPx(),
                        center = pt
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(start = 3.dp, top = 2.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("+12", "+6", "0", "-6", "-12").forEach { lbl ->
                    Text(lbl, fontFamily = HelveticaFontFamily, fontSize = 6.sp, color = Color.White.copy(alpha = 0.45f))
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("100", fontFamily = HelveticaFontFamily, fontSize = 6.sp, color = Color.White.copy(alpha = 0.45f))
                Text("1k", fontFamily = HelveticaFontFamily, fontSize = 6.sp, color = Color.White.copy(alpha = 0.45f))
                Text("10k", fontFamily = HelveticaFontFamily, fontSize = 6.sp, color = Color.White.copy(alpha = 0.45f))
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(v.editorControlSurface)
                    .clickable {
                        val nextQ = when {
                            midQ < 1.0f -> 1.4f
                            midQ < 2.5f -> 3.0f
                            midQ < 5.0f -> 6.0f
                            midQ < 8.5f -> 10.0f
                            else -> 0.7f
                        }
                        midQ = nextQ
                        NativeEngine.setPadEqMid(pad.index, midFreq, midGain, nextQ)
                        pushEqCommit()
                    }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("inline_eq_q_badge")
            ) {
                Text(
                    text = "Q: %.1f".format(midQ),
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = v.editorSecondaryAccent
                )
            }
        }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // EQ / ADSR quick sub-mode toggle (48dp touch height)
            Box(
                modifier = Modifier
                    .weight(0.75f)
                    .minimumInteractiveComponentSize()
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (showAdsrPane) Color(0xFF42F584).copy(alpha = 0.24f) else v.editorControlSurface)
                    .border(
                        1.dp,
                        if (showAdsrPane) Color(0xFF42F584) else Color.Transparent,
                        RoundedCornerShape(v.cornerRadiusDp)
                    )
                    .clickable { showAdsrPane = !showAdsrPane }
                    .testTag("inline_mix_adsr_toggle"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (showAdsrPane) "EQ 3" else "ADSR",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = if (showAdsrPane) Color(0xFF42F584) else v.editorSecondaryAccent,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (eqEnabled) v.editorSecondaryAccent else v.editorControlSurface)
                    .clickable {
                        val next = !eqEnabled
                        eqEnabled = next
                        NativeEngine.setPadEqEnabled(pad.index, next)
                        pushEqCommit()
                    }
                    .testTag("inline_eq_enabled_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (eqEnabled) "ENABLED" else "BYPASS",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = if (eqEnabled) Color.White else v.editorSecondaryAccent,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.editorControlSurface)
                    .clickable {
                        eqEnabled = true
                        lowFreq = 100f; lowGain = 0f
                        midFreq = 1000f; midGain = 0f; midQ = 1.4f
                        highFreq = 6500f; highGain = 0f
                        lowDynamic = false; lowMask = false
                        midDynamic = false; midMask = false
                        highDynamic = false; highMask = false
                        NativeEngine.resetPadEq(pad.index)
                        pushEqCommit()
                    }
                    .testTag("inline_eq_reset_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "RESET EQ",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = v.editorSecondaryAccent,
                    maxLines = 1
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.editorControlSurface)
                        .clickable { showBusDropdown = true }
                        .padding(horizontal = 6.dp)
                        .testTag("inline_bus_selector"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (pad.mixerChannel >= 0) "CH ${pad.mixerChannel + 1}" else "MAIN",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = v.editorSecondaryAccent,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = "Select Mixer Channel",
                        tint = v.editorSecondaryAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = showBusDropdown,
                    onDismissRequest = { showBusDropdown = false },
                    containerColor = v.bgPopup
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "MAIN (Direct Out)",
                                fontFamily = v.bodyFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = if (pad.mixerChannel < 0) v.editorAccent else v.textPrimary
                            )
                        },
                        onClick = {
                            showBusDropdown = false
                            NativeEngine.setPadMixerChannel(pad.index, -1)
                            onUpdatePad(pad.copy(mixerChannel = -1))
                        }
                    )
                    for (ch in 0 until NativeEngine.NUM_MIXER_CHANNELS) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "CH ${ch + 1} (Mixer Bus ${ch + 1})",
                                    fontFamily = v.bodyFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (pad.mixerChannel == ch) v.editorAccent else v.textPrimary
                                )
                            },
                            onClick = {
                                showBusDropdown = false
                                NativeEngine.setPadMixerChannel(pad.index, ch)
                                onUpdatePad(pad.copy(mixerChannel = ch))
                            }
                        )
                    }
                }
            }
        }
    }

    popupBandIndex?.let { bIdx ->
        val bandLabel = when (bIdx) { 0 -> "LOW"; 1 -> "MID"; else -> "HIGH" }
        val freq = when (bIdx) { 0 -> lowFreq; 1 -> midFreq; else -> highFreq }
        val gain = when (bIdx) { 0 -> lowGain; 1 -> midGain; else -> highGain }
        val dynOn = when (bIdx) { 0 -> lowDynamic; 1 -> midDynamic; else -> highDynamic }
        val dynTh = when (bIdx) { 0 -> lowDynThresh; 1 -> midDynThresh; else -> highDynThresh }
        val dynRg = when (bIdx) { 0 -> lowDynRange; 1 -> midDynRange; else -> highDynRange }
        val maskOn = when (bIdx) { 0 -> lowMask; 1 -> midMask; else -> highMask }
        val maskS = when (bIdx) { 0 -> lowMaskSens; 1 -> midMaskSens; else -> highMaskSens }

        ProQMiniBandPopup(
            bandLabel = bandLabel,
            freqHz = freq,
            gainDb = gain,
            dynamicEnabled = dynOn,
            thresholdDb = dynTh,
            rangeDb = dynRg,
            maskEnabled = maskOn,
            maskSensitivity = maskS,
            accentColor = v.editorAccent,
            liveDynGainDb = popupLiveDyn,
            liveMaskCutDb = popupLiveMask,
            onToggleDynamic = { next ->
                when (bIdx) { 0 -> lowDynamic = next; 1 -> midDynamic = next; else -> highDynamic = next }
                NativeEngine.setPadEqDynamic(pad.index, bIdx, next, dynTh, dynRg)
                pushEqCommit()
            },
            onChangeThreshold = { next ->
                when (bIdx) { 0 -> lowDynThresh = next; 1 -> midDynThresh = next; else -> highDynThresh = next }
                NativeEngine.setPadEqDynamic(pad.index, bIdx, dynOn, next, dynRg)
                pushEqCommit()
            },
            onChangeRange = { next ->
                when (bIdx) { 0 -> lowDynRange = next; 1 -> midDynRange = next; else -> highDynRange = next }
                NativeEngine.setPadEqDynamic(pad.index, bIdx, dynOn, dynTh, next)
                pushEqCommit()
            },
            onToggleMask = { next ->
                when (bIdx) { 0 -> lowMask = next; 1 -> midMask = next; else -> highMask = next }
                NativeEngine.setPadEqMask(pad.index, bIdx, next, maskS)
                pushEqCommit()
            },
            onChangeMaskSens = { next ->
                when (bIdx) { 0 -> lowMaskSens = next; 1 -> midMaskSens = next; else -> highMaskSens = next }
                NativeEngine.setPadEqMask(pad.index, bIdx, maskOn, next)
                pushEqCommit()
            },
            onDismiss = { popupBandIndex = null }
        )
    }
}

private fun hypotSq(dx: Float, dy: Float): Float = dx * dx + dy * dy

private data class BqCoeffs(val b0: Float, val b1: Float, val b2: Float, val a1: Float, val a2: Float)

private fun computeLowShelfCoeffs(freq: Float, gainDb: Float, q: Float, sr: Float): BqCoeffs {
    if (abs(gainDb) < 0.05f) return BqCoeffs(1f, 0f, 0f, 0f, 0f)
    val f = freq.coerceIn(20f, sr * 0.45f)
    val a = 10f.pow(gainDb * 0.025f)
    val w0 = (2.0 * PI * f / sr).toFloat()
    val cosW = cos(w0)
    val sinW = sin(w0)
    val alpha = sinW / (2f * q.coerceIn(0.3f, 4f))
    val twoSqrtAAlpha = 2f * sqrt(a) * alpha
    val na0 = (a + 1f) + (a - 1f) * cosW + twoSqrtAAlpha
    val inv = 1f / na0.coerceAtLeast(1e-6f)
    return BqCoeffs(
        b0 = a * ((a + 1f) - (a - 1f) * cosW + twoSqrtAAlpha) * inv,
        b1 = 2f * a * ((a - 1f) - (a + 1f) * cosW) * inv,
        b2 = a * ((a + 1f) - (a - 1f) * cosW - twoSqrtAAlpha) * inv,
        a1 = -2f * ((a - 1f) + (a + 1f) * cosW) * inv,
        a2 = ((a + 1f) + (a - 1f) * cosW - twoSqrtAAlpha) * inv
    )
}

private fun computePeakingCoeffs(freq: Float, gainDb: Float, q: Float, sr: Float): BqCoeffs {
    if (abs(gainDb) < 0.05f) return BqCoeffs(1f, 0f, 0f, 0f, 0f)
    val f = freq.coerceIn(20f, sr * 0.45f)
    val a = 10f.pow(gainDb * 0.025f)
    val w0 = (2.0 * PI * f / sr).toFloat()
    val cosW = cos(w0)
    val sinW = sin(w0)
    val alpha = sinW / (2f * q.coerceIn(0.3f, 16f))
    val na0 = 1f + alpha / a
    val inv = 1f / na0.coerceAtLeast(1e-6f)
    return BqCoeffs(
        b0 = (1f + alpha * a) * inv,
        b1 = (-2f * cosW) * inv,
        b2 = (1f - alpha * a) * inv,
        a1 = (-2f * cosW) * inv,
        a2 = (1f - alpha / a) * inv
    )
}

private fun computeHighShelfCoeffs(freq: Float, gainDb: Float, q: Float, sr: Float): BqCoeffs {
    if (abs(gainDb) < 0.05f) return BqCoeffs(1f, 0f, 0f, 0f, 0f)
    val f = freq.coerceIn(20f, sr * 0.45f)
    val a = 10f.pow(gainDb * 0.025f)
    val w0 = (2.0 * PI * f / sr).toFloat()
    val cosW = cos(w0)
    val sinW = sin(w0)
    val alpha = sinW / (2f * q.coerceIn(0.3f, 4f))
    val twoSqrtAAlpha = 2f * sqrt(a) * alpha
    val na0 = (a + 1f) - (a - 1f) * cosW + twoSqrtAAlpha
    val inv = 1f / na0.coerceAtLeast(1e-6f)
    return BqCoeffs(
        b0 = a * ((a + 1f) + (a - 1f) * cosW + twoSqrtAAlpha) * inv,
        b1 = -2f * a * ((a - 1f) + (a + 1f) * cosW) * inv,
        b2 = a * ((a + 1f) + (a - 1f) * cosW - twoSqrtAAlpha) * inv,
        a1 = 2f * ((a - 1f) - (a + 1f) * cosW) * inv,
        a2 = ((a + 1f) - (a - 1f) * cosW - twoSqrtAAlpha) * inv
    )
}

private fun biquadMagDb(c: BqCoeffs, freq: Float, sr: Float): Float {
    val w = (2.0 * PI * freq / sr).toFloat()
    val cosW = cos(w)
    val sinW = sin(w)
    val cos2W = cos(2f * w)
    val sin2W = sin(2f * w)
    val numR = c.b0 + c.b1 * cosW + c.b2 * cos2W
    val numI = -c.b1 * sinW - c.b2 * sin2W
    val denR = 1f + c.a1 * cosW + c.a2 * cos2W
    val denI = -c.a1 * sinW - c.a2 * sin2W
    val numSq = (numR * numR + numI * numI).coerceAtLeast(1e-12f)
    val denSq = (denR * denR + denI * denI).coerceAtLeast(1e-12f)
    return (10f * log10(numSq / denSq)).coerceIn(-24f, 24f)
}
