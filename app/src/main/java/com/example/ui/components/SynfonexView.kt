package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.project.AutomationTargetType
import com.example.ui.theme.LocalPadForgeVisuals
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

private val SxAccent = Color(0xFF22C55E) // Calm, objective studio green

/**
 * Clean, flat, objective inline 3-oscillator wavetable synthesizer panel.
 * Every continuous parameter uses ParamSlider with AutomationTargetType.SYNFONEX_PARAM,
 * giving full long-press access to Automation Clips and the global XYZ Dynamic Pad popup.
 */
@Composable
fun SynfonexView(
    padIndex: Int,
    presetId: Int,
    isRecording: Boolean,
    isSongMode: Boolean,
    playheadTick: () -> Double,
    onPresetChanged: (Int) -> Unit,
    onOpenPianoMode: (Int) -> Unit,
    onRemoveSynfonex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    val corner = v.cornerRadiusDp.coerceAtLeast(4.dp)

    var selectedTab by remember(padIndex) { mutableIntStateOf(0) } // 0 = OSC, 1 = FILT/ENV, 2 = XY
    var currentPreset by remember(padIndex, presetId) { mutableIntStateOf(presetId) }
    var showPresetMenu by remember { mutableStateOf(false) }
    var armPattern by remember(padIndex) { mutableStateOf(true) }
    var armTimeline by remember(padIndex) { mutableStateOf(isSongMode) }

    var osc1Pos by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_OSC1_MORPH, 0.0f)) }
    var osc1Lvl by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_OSC1_LEVEL, 0.7f)) }
    var osc1Pit by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_OSC1_PITCH, 0.0f)) }
    var osc1On by remember(padIndex, currentPreset) { mutableStateOf(readSx(padIndex, NativeEngine.SX_OSC1_ACTIVE, 1f) > 0.5f) }

    var osc2Pos by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_OSC2_MORPH, 0.25f)) }
    var osc2Lvl by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_OSC2_LEVEL, 0.35f)) }
    var osc2Pit by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_OSC2_PITCH, 0.0f)) }
    var osc2On by remember(padIndex, currentPreset) { mutableStateOf(readSx(padIndex, NativeEngine.SX_OSC2_ACTIVE, 1f) > 0.5f) }

    var osc3Pos by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_OSC3_MORPH, 0.5f)) }
    var osc3Lvl by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_OSC3_LEVEL, 0.0f)) }
    var osc3Pit by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_OSC3_PITCH, 0.0f)) }
    var osc3On by remember(padIndex, currentPreset) { mutableStateOf(readSx(padIndex, NativeEngine.SX_OSC3_ACTIVE, 0f) > 0.5f) }

    var cutoff by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_FILTER_CUTOFF, 0.85f)) }
    var res by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_FILTER_RES, 0.12f)) }
    var drive by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_DRIVE, 0.08f)) }
    var atkMs by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_ATTACK_MS, 8f).coerceIn(1f, 2000f)) }
    var decMs by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_DECAY_MS, 220f).coerceIn(5f, 3000f)) }
    var sus by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_SUSTAIN, 0.72f).coerceIn(0f, 1f)) }
    var relMs by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_RELEASE_MS, 180f).coerceIn(5f, 3000f)) }

    var xyzX by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_XYZ_X, 0.25f)) }
    var xyzY by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_XYZ_Y, 0.78f)) }
    var xyzZ by remember(padIndex, currentPreset) { mutableFloatStateOf(readSx(padIndex, NativeEngine.SX_XYZ_Z, 0.15f)) }

    fun pushAutoIfArmed(paramId: Int, value: Float) {
        NativeEngine.setSynfonexParam(padIndex, paramId, value)
        if (isRecording) {
            if (armPattern) {
                NativeEngine.pushSynfonexAutoEvent(padIndex, paramId, playheadTick(), value, NativeEngine.SX_SCOPE_PATTERN)
            }
            if (armTimeline) {
                NativeEngine.pushSynfonexAutoEvent(padIndex, paramId, playheadTick(), value, NativeEngine.SX_SCOPE_TIMELINE)
            }
        }
    }

    fun sxSpec(
        label: String,
        paramId: Int,
        range: ClosedFloatingPointRange<Float>,
        value: Float
    ): AutomationTargetSpec = AutomationTargetSpec(
        label = "SX $label",
        targetType = AutomationTargetType.SYNFONEX_PARAM,
        targetId = padIndex,
        targetSubId = 0,
        targetParamId = paramId,
        minValue = range.start,
        maxValue = range.endInclusive,
        currentValue = value,
        colorHex = 0xFF22C55EL
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(corner))
            .background(v.bgSurface)
            .border(1.dp, v.borderColor, RoundedCornerShape(corner))
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("synfonex_inline_view"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Header: Clean title, Preset dropdown pill, Play, Piano, Remove
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "SYNFONEX",
                fontFamily = v.titleFont,
                fontWeight = FontWeight.Black,
                fontSize = 10.sp,
                color = SxAccent,
                modifier = Modifier.padding(end = 2.dp)
            )

            Box {
                val presetName = NativeEngine.SYNFONEX_PRESET_NAMES.getOrElse(currentPreset) { "INIT" }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 72.dp, minHeight = 40.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(v.bgPrimary)
                        .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                        .clickable { showPresetMenu = true }
                        .padding(horizontal = 8.dp)
                        .testTag("synfonex_preset_dropdown"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$presetName ▾",
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = v.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DropdownMenu(
                    expanded = showPresetMenu,
                    onDismissRequest = { showPresetMenu = false },
                    containerColor = v.bgPopup
                ) {
                    NativeEngine.SYNFONEX_PRESET_NAMES.forEachIndexed { idx, pName ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = pName,
                                    fontFamily = v.bodyFont,
                                    fontWeight = if (currentPreset == idx) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 11.sp,
                                    color = if (currentPreset == idx) SxAccent else v.textPrimary
                                )
                            },
                            onClick = {
                                showPresetMenu = false
                                currentPreset = idx
                                NativeEngine.loadSynfonexPreset(padIndex, idx)
                                onPresetChanged(idx)
                            },
                            modifier = Modifier.testTag("synfonex_preset_$idx")
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgPrimary)
                    .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { NativeEngine.triggerPad(padIndex, 0.92f) }
                    .testTag("synfonex_audition_btn")
                    .semantics { contentDescription = "Audition Synfonex pad" },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = SxAccent, modifier = Modifier.size(18.dp))
            }

            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgPrimary)
                    .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { onOpenPianoMode(padIndex) }
                    .testTag("synfonex_piano_btn")
                    .semantics { contentDescription = "Play Synfonex chromatically" },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Piano, contentDescription = null, tint = v.textPrimary, modifier = Modifier.size(16.dp))
            }

            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgPrimary)
                    .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { onRemoveSynfonex(padIndex) }
                    .testTag("synfonex_remove_btn")
                    .semantics { contentDescription = "Remove Synfonex from pad" },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Close, contentDescription = null, tint = v.accentRecord, modifier = Modifier.size(16.dp))
            }
        }

        // Segmented objective tab bar: OSC | FILT/ENV | XY
        val tabLabels = listOf("OSC", "FILT / ENV", "XY")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(v.bgPrimary)
                .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabLabels.forEachIndexed { idx, label ->
                val active = selectedTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (active) v.accentPrimary else Color.Transparent)
                        .clickable { selectedTab = idx }
                        .testTag("synfonex_tab_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (active) v.onAccentPrimary else v.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Tab Content
        when (selectedTab) {
            0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    SynfonexOscRow(
                        label = "OSC 1",
                        active = osc1On,
                        morph = osc1Pos,
                        level = osc1Lvl,
                        pitch = osc1Pit,
                        morphSpec = sxSpec("OSC1 WT", NativeEngine.SX_OSC1_MORPH, 0f..1f, osc1Pos),
                        levelSpec = sxSpec("OSC1 LVL", NativeEngine.SX_OSC1_LEVEL, 0f..1f, osc1Lvl),
                        pitchSpec = sxSpec("OSC1 ST", NativeEngine.SX_OSC1_PITCH, -24f..24f, osc1Pit),
                        onToggle = {
                            osc1On = !osc1On
                            pushAutoIfArmed(NativeEngine.SX_OSC1_ACTIVE, if (osc1On) 1f else 0f)
                        },
                        onMorphChange = {
                            osc1Pos = it
                            pushAutoIfArmed(NativeEngine.SX_OSC1_MORPH, it)
                        },
                        onLevelChange = {
                            osc1Lvl = it
                            pushAutoIfArmed(NativeEngine.SX_OSC1_LEVEL, it)
                        },
                        onPitchChange = {
                            osc1Pit = it
                            pushAutoIfArmed(NativeEngine.SX_OSC1_PITCH, it)
                        }
                    )
                    SynfonexOscRow(
                        label = "OSC 2",
                        active = osc2On,
                        morph = osc2Pos,
                        level = osc2Lvl,
                        pitch = osc2Pit,
                        morphSpec = sxSpec("OSC2 WT", NativeEngine.SX_OSC2_MORPH, 0f..1f, osc2Pos),
                        levelSpec = sxSpec("OSC2 LVL", NativeEngine.SX_OSC2_LEVEL, 0f..1f, osc2Lvl),
                        pitchSpec = sxSpec("OSC2 ST", NativeEngine.SX_OSC2_PITCH, -24f..24f, osc2Pit),
                        onToggle = {
                            osc2On = !osc2On
                            pushAutoIfArmed(NativeEngine.SX_OSC2_ACTIVE, if (osc2On) 1f else 0f)
                        },
                        onMorphChange = {
                            osc2Pos = it
                            pushAutoIfArmed(NativeEngine.SX_OSC2_MORPH, it)
                        },
                        onLevelChange = {
                            osc2Lvl = it
                            pushAutoIfArmed(NativeEngine.SX_OSC2_LEVEL, it)
                        },
                        onPitchChange = {
                            osc2Pit = it
                            pushAutoIfArmed(NativeEngine.SX_OSC2_PITCH, it)
                        }
                    )
                    SynfonexOscRow(
                        label = "OSC 3",
                        active = osc3On,
                        morph = osc3Pos,
                        level = osc3Lvl,
                        pitch = osc3Pit,
                        morphSpec = sxSpec("OSC3 WT", NativeEngine.SX_OSC3_MORPH, 0f..1f, osc3Pos),
                        levelSpec = sxSpec("OSC3 LVL", NativeEngine.SX_OSC3_LEVEL, 0f..1f, osc3Lvl),
                        pitchSpec = sxSpec("OSC3 ST", NativeEngine.SX_OSC3_PITCH, -24f..24f, osc3Pit),
                        onToggle = {
                            osc3On = !osc3On
                            pushAutoIfArmed(NativeEngine.SX_OSC3_ACTIVE, if (osc3On) 1f else 0f)
                        },
                        onMorphChange = {
                            osc3Pos = it
                            pushAutoIfArmed(NativeEngine.SX_OSC3_MORPH, it)
                        },
                        onLevelChange = {
                            osc3Lvl = it
                            pushAutoIfArmed(NativeEngine.SX_OSC3_LEVEL, it)
                        },
                        onPitchChange = {
                            osc3Pit = it
                            pushAutoIfArmed(NativeEngine.SX_OSC3_PITCH, it)
                        }
                    )
                }
            }

            1 -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "FILTER & DRIVE  (hold label for Auto / XYZ)",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = v.textSecondary
                    )
                    ParamSlider(
                        paramId = -1,
                        label = "CUTOFF",
                        valueRange = 0f..1f,
                        initial = cutoff,
                        defaultValue = 0.85f,
                        accentColor = SxAccent,
                        automationSpec = sxSpec("CUTOFF", NativeEngine.SX_FILTER_CUTOFF, 0f..1f, cutoff),
                        onCustomChange = {
                            cutoff = it
                            pushAutoIfArmed(NativeEngine.SX_FILTER_CUTOFF, it)
                        }
                    )
                    ParamSlider(
                        paramId = -1,
                        label = "RES",
                        valueRange = 0f..1f,
                        initial = res,
                        defaultValue = 0.12f,
                        accentColor = SxAccent,
                        automationSpec = sxSpec("RES", NativeEngine.SX_FILTER_RES, 0f..1f, res),
                        onCustomChange = {
                            res = it
                            pushAutoIfArmed(NativeEngine.SX_FILTER_RES, it)
                        }
                    )
                    ParamSlider(
                        paramId = -1,
                        label = "DRIVE",
                        valueRange = 0f..1f,
                        initial = drive,
                        defaultValue = 0.08f,
                        accentColor = SxAccent,
                        automationSpec = sxSpec("DRIVE", NativeEngine.SX_DRIVE, 0f..1f, drive),
                        onCustomChange = {
                            drive = it
                            pushAutoIfArmed(NativeEngine.SX_DRIVE, it)
                        }
                    )

                    Text(
                        text = "AMP ENVELOPE",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = v.textSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ParamSlider(
                            paramId = -1,
                            label = "ATK",
                            valueRange = 1f..2000f,
                            initial = atkMs,
                            defaultValue = 8f,
                            displayFormatter = { "${it.roundToInt()}ms" },
                            accentColor = SxAccent,
                            automationSpec = sxSpec("ATK", NativeEngine.SX_ATTACK_MS, 1f..2000f, atkMs),
                            modifier = Modifier.weight(1f),
                            onCustomChange = {
                                atkMs = it
                                pushAutoIfArmed(NativeEngine.SX_ATTACK_MS, it)
                            }
                        )
                        ParamSlider(
                            paramId = -1,
                            label = "DEC",
                            valueRange = 5f..3000f,
                            initial = decMs,
                            defaultValue = 220f,
                            displayFormatter = { "${it.roundToInt()}ms" },
                            accentColor = SxAccent,
                            automationSpec = sxSpec("DEC", NativeEngine.SX_DECAY_MS, 5f..3000f, decMs),
                            modifier = Modifier.weight(1f),
                            onCustomChange = {
                                decMs = it
                                pushAutoIfArmed(NativeEngine.SX_DECAY_MS, it)
                            }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ParamSlider(
                            paramId = -1,
                            label = "SUS",
                            valueRange = 0f..1f,
                            initial = sus,
                            defaultValue = 0.72f,
                            accentColor = SxAccent,
                            automationSpec = sxSpec("SUS", NativeEngine.SX_SUSTAIN, 0f..1f, sus),
                            modifier = Modifier.weight(1f),
                            onCustomChange = {
                                sus = it
                                pushAutoIfArmed(NativeEngine.SX_SUSTAIN, it)
                            }
                        )
                        ParamSlider(
                            paramId = -1,
                            label = "REL",
                            valueRange = 5f..3000f,
                            initial = relMs,
                            defaultValue = 180f,
                            displayFormatter = { "${it.roundToInt()}ms" },
                            accentColor = SxAccent,
                            automationSpec = sxSpec("REL", NativeEngine.SX_RELEASE_MS, 5f..3000f, relMs),
                            modifier = Modifier.weight(1f),
                            onCustomChange = {
                                relMs = it
                                pushAutoIfArmed(NativeEngine.SX_RELEASE_MS, it)
                            }
                        )
                    }
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "X: MORPH ${(xyzX * 100).toInt()}%   Y: CUT ${(xyzY * 100).toInt()}%",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = v.textSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ScopeToggleChip("PAT", armPattern, isRecording, "synfonex_arm_pat") { armPattern = !armPattern }
                            ScopeToggleChip("TL", armTimeline, isRecording, "synfonex_arm_tl") { armTimeline = !armTimeline }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(v.bgPrimary)
                            .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                            .pointerInput(padIndex, isRecording, armPattern, armTimeline) {
                                detectTapGestures { pos ->
                                    val nx = (pos.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    val ny = (1f - pos.y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    xyzX = nx; xyzY = ny; osc1Pos = nx; cutoff = ny
                                    pushAutoIfArmed(NativeEngine.SX_XYZ_X, nx)
                                    pushAutoIfArmed(NativeEngine.SX_XYZ_Y, ny)
                                }
                            }
                            .pointerInput(padIndex, isRecording, armPattern, armTimeline) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    val nx = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    val ny = (1f - change.position.y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    xyzX = nx; xyzY = ny; osc1Pos = nx; cutoff = ny
                                    pushAutoIfArmed(NativeEngine.SX_XYZ_X, nx)
                                    pushAutoIfArmed(NativeEngine.SX_XYZ_Y, ny)
                                }
                            }
                            .testTag("synfonex_xyz_pad")
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            for (g in 1..3) {
                                val gx = w * g / 4f
                                val gy = h * g / 4f
                                drawLine(v.borderColor.copy(alpha = 0.5f), Offset(gx, 0f), Offset(gx, h), 1f)
                                drawLine(v.borderColor.copy(alpha = 0.5f), Offset(0f, gy), Offset(w, gy), 1f)
                            }
                            val cx = xyzX * w
                            val cy = (1f - xyzY) * h
                            drawLine(SxAccent.copy(alpha = 0.5f), Offset(cx, 0f), Offset(cx, h), 1.5f)
                            drawLine(SxAccent.copy(alpha = 0.5f), Offset(0f, cy), Offset(w, cy), 1.5f)
                            drawCircle(SxAccent, radius = 5.5.dp.toPx(), center = Offset(cx, cy))
                        }
                    }

                    ParamSlider(
                        paramId = -1,
                        label = "Z MACRO",
                        valueRange = 0f..1f,
                        initial = xyzZ,
                        defaultValue = 0.15f,
                        accentColor = SxAccent,
                        automationSpec = sxSpec("Z MACRO", NativeEngine.SX_XYZ_Z, 0f..1f, xyzZ),
                        modifier = Modifier.testTag("synfonex_z_slider"),
                        onCustomChange = {
                            xyzZ = it
                            drive = it
                            res = (0.10f + it * 0.65f).coerceIn(0f, 1f)
                            pushAutoIfArmed(NativeEngine.SX_XYZ_Z, it)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ScopeToggleChip(
    label: String,
    armed: Boolean,
    isRecording: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val activeColor = if (isRecording && armed) v.accentRecord else SxAccent
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 42.dp, minHeight = 32.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (armed) activeColor.copy(alpha = 0.2f) else v.bgPrimary)
            .border(1.dp, if (armed) activeColor else v.borderColor, RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = if (armed) activeColor else v.textSecondary
        )
    }
}

@Composable
private fun SynfonexOscRow(
    label: String,
    active: Boolean,
    morph: Float,
    level: Float,
    pitch: Float,
    morphSpec: AutomationTargetSpec,
    levelSpec: AutomationTargetSpec,
    pitchSpec: AutomationTargetSpec,
    onToggle: () -> Unit,
    onMorphChange: (Float) -> Unit,
    onLevelChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(v.bgPrimary)
            .border(1.dp, if (active) SxAccent.copy(alpha = 0.55f) else v.borderColor, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (active) v.accentPrimary else v.bgSurface)
                    .border(1.dp, if (active) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { onToggle() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontFamily = v.bodyFont,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (active) v.onAccentPrimary else v.textSecondary
                )
            }

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
            ) {
                val w = size.width
                val h = size.height
                val midY = h * 0.5f
                drawLine(v.borderColor.copy(alpha = 0.4f), Offset(0f, midY), Offset(w, midY), 1f)
                val path = Path()
                val samples = 48
                for (i in 0..samples) {
                    val ph = i.toFloat() / samples.toFloat()
                    val yNorm = evalPreviewWave(ph, morph) * level.coerceIn(0.15f, 1f)
                    val x = ph * w
                    val y = midY - yNorm * (h * 0.42f)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path,
                    color = if (active) SxAccent else v.textSecondary.copy(alpha = 0.4f),
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ParamSlider(
                paramId = -1,
                label = "WT",
                valueRange = 0f..1f,
                initial = morph,
                defaultValue = 0f,
                accentColor = SxAccent,
                automationSpec = morphSpec,
                modifier = Modifier.weight(1f),
                onCustomChange = onMorphChange
            )
            ParamSlider(
                paramId = -1,
                label = "LVL",
                valueRange = 0f..1f,
                initial = level,
                defaultValue = 0.7f,
                accentColor = SxAccent,
                automationSpec = levelSpec,
                modifier = Modifier.weight(1f),
                onCustomChange = onLevelChange
            )
            ParamSlider(
                paramId = -1,
                label = "ST",
                valueRange = -24f..24f,
                initial = pitch,
                defaultValue = 0f,
                displayFormatter = { "${if (it >= 0f) "+" else ""}${it.roundToInt()}" },
                accentColor = SxAccent,
                automationSpec = pitchSpec,
                modifier = Modifier.weight(1f),
                onCustomChange = onPitchChange
            )
        }
    }
}

private fun readSx(padIndex: Int, paramId: Int, fallback: Float): Float =
    if (NativeEngine.isAvailable) NativeEngine.getSynfonexParam(padIndex, paramId) else fallback

private fun evalPreviewWave(ph: Float, morph: Float): Float {
    val frames = 5f
    val mp = morph.coerceIn(0f, 1f) * frames
    val f0 = floor(mp).toInt().coerceIn(0, 5)
    val f1 = (f0 + 1).coerceIn(0, 5)
    val frac = mp - f0.toFloat()
    val v0 = evalFrame(ph, f0)
    val v1 = evalFrame(ph, f1)
    return v0 + (v1 - v0) * frac
}

private fun evalFrame(ph: Float, frame: Int): Float {
    val ang = (2.0 * PI * ph).toFloat()
    return when (frame) {
        0 -> sin(ang)
        1 -> if (ph < 0.25f) 4f * ph else if (ph < 0.75f) 2f - 4f * ph else 4f * ph - 4f
        2 -> {
            var s = 0f
            for (h in 1..6) s += (sin(ang * h) / h) * (if (h % 2 == 0) -1f else 1f)
            s * 0.58f
        }
        3 -> {
            var s = 0f
            var h = 1
            while (h <= 7) { s += sin(ang * h) / h; h += 2 }
            s * 0.78f
        }
        4 -> 0.55f * sin(ang) + 0.26f * sin(ang * 2f) + 0.19f * sin(ang * 3f)
        else -> 0.50f * sin(ang) + 0.30f * sin(ang * 4f) + 0.20f * sin(ang * 6f + 0.6f)
    }
}
