package com.example.ui.components

import com.example.NativeEngine
import com.example.project.PatternSlotConfig
import com.example.project.SequenceNote
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Exact FL Studio Snap/Grid hierarchy:
 * LINE, CELL, NONE, 1/6_STEP, 1/4_STEP, 1/3_STEP, 1/2_STEP, STEP,
 * 1/6_BEAT, 1/4_BEAT, 1/3_BEAT, 1/2_BEAT, BEAT, BAR
 */
enum class SnapGrid(
    val code: String,
    val label: String,
    val stepIncrement: Float,
    val beatIncrement: Float
) {
    LINE("LINE", "LINE", 1f, 0.25f),
    CELL("CELL", "CELL", 1f, 0.5f),
    NONE("NONE", "NONE", 0f, 0f),
    STEP_1_6("1/6_STEP", "1/6 STEP", 1f / 6f, 0.25f / 6f),
    STEP_1_4("1/4_STEP", "1/4 STEP", 0.25f, 0.0625f),
    STEP_1_3("1/3_STEP", "1/3 STEP", 1f / 3f, 0.25f / 3f),
    STEP_1_2("1/2_STEP", "1/2 STEP", 0.5f, 0.125f),
    STEP("STEP", "STEP", 1f, 0.25f),
    BEAT_1_6("1/6_BEAT", "1/6 BEAT", 4f / 6f, 1f / 6f),
    BEAT_1_4("1/4_BEAT", "1/4 BEAT", 1f, 0.25f),
    BEAT_1_3("1/3_BEAT", "1/3 BEAT", 4f / 3f, 1f / 3f),
    BEAT_1_2("1/2_BEAT", "1/2 BEAT", 2f, 0.5f),
    BEAT("BEAT", "BEAT", 4f, 1f),
    BAR("BAR", "BAR", 16f, 4f);

    val isFree: Boolean
        get() = this == NONE

    fun effectiveStepIncrement(zoomX: Float = 1f): Float = when (this) {
        NONE -> 0f
        LINE -> when {
            zoomX < 0.7f -> 4f
            zoomX > 1.6f -> 0.5f
            else -> 1f
        }
        CELL -> if (zoomX < 0.7f) 4f else 1f
        else -> stepIncrement
    }

    fun effectiveBeatIncrement(pxPerBeatDp: Float = 36f): Float = when (this) {
        NONE -> 0f
        LINE -> when {
            pxPerBeatDp < 24f -> 1f
            pxPerBeatDp < 44f -> 0.5f
            else -> 0.25f
        }
        CELL -> if (pxPerBeatDp < 26f) 1f else 0.5f
        else -> beatIncrement
    }

    companion object {
        val SNAP_MODES: List<SnapGrid> = entries.toList()

        fun fromCode(code: String): SnapGrid =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) || it.name.equals(code, ignoreCase = true) }
                ?: LINE
    }
}

data class NoteKey(
    val padIndex: Int,
    val tick: Int,
    val pitchOffset: Int = 0
)

fun SequenceNote.noteKey(): NoteKey = NoteKey(padIndex, tick, pitchOffset)

enum class MusicalScale(val label: String, val intervals: List<Int>, val region: String = "STD") {
    CHROMATIC("CHROMATIC", listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11), "STD"),
    MAJOR("MAJOR", listOf(0, 2, 4, 5, 7, 9, 11), "STD"),
    MINOR("MINOR", listOf(0, 2, 3, 5, 7, 8, 10), "STD"),
    PENTATONIC_MINOR("PENT MIN", listOf(0, 3, 5, 7, 10), "STD"),
    PENTATONIC_MAJOR("PENT MAJ", listOf(0, 2, 4, 7, 9), "STD"),
    BLUES("BLUES", listOf(0, 3, 5, 6, 7, 10), "STD"),
    DORIAN("DORIAN", listOf(0, 2, 3, 5, 7, 9, 10), "MODES"),
    PHRYGIAN("PHRYGIAN", listOf(0, 1, 3, 5, 7, 8, 10), "MODES"),
    LYDIAN("LYDIAN", listOf(0, 2, 4, 6, 7, 9, 11), "MODES"),
    MIXOLYDIAN("MIXOLYDIAN", listOf(0, 2, 4, 5, 7, 9, 10), "MODES"),
    LOCRIAN("LOCRIAN", listOf(0, 1, 3, 5, 6, 8, 10), "MODES"),
    HARMONIC_MINOR("HARM MIN", listOf(0, 2, 3, 5, 7, 8, 11), "STD"),
    MELODIC_MINOR("MELO MIN", listOf(0, 2, 3, 5, 7, 9, 11), "STD"),
    WHOLE_TONE("WHOLE TONE", listOf(0, 2, 4, 6, 8, 10), "STD"),
    HIRAJOSHI("HIRAJOSHI", listOf(0, 2, 3, 7, 8), "JP"),
    IN_SEN("IN SEN", listOf(0, 1, 5, 7, 10), "JP"),
    JAPANESE_YO("YO", listOf(0, 2, 5, 7, 9), "JP"),
    IWATO("IWATO", listOf(0, 1, 5, 6, 10), "JP"),
    ARABIC_HIJAZ("HIJAZ", listOf(0, 1, 4, 5, 7, 8, 10), "ARAB"),
    BYZANTINE("BYZANTINE", listOf(0, 1, 4, 5, 7, 8, 11), "EAST"),
    PERSIAN("PERSIAN", listOf(0, 1, 4, 5, 6, 8, 11), "EAST"),
    EGYPTIAN("EGYPTIAN", listOf(0, 2, 5, 7, 10), "ARAB"),
    RAGA_BHAIRAV("BHAIRAV", listOf(0, 1, 4, 5, 7, 8, 11), "INDIA"),
    HUNGARIAN_MINOR("HUNGARIAN", listOf(0, 2, 3, 6, 7, 8, 11), "EUR"),
    GYPSY_MINOR("GYPSY", listOf(0, 2, 3, 6, 7, 8, 10), "EUR"),
    SPANISH_PHRYGIAN("SPANISH", listOf(0, 1, 4, 5, 7, 8, 10), "IBERIA"),
    FLAMENCO("FLAMENCO", listOf(0, 1, 4, 5, 7, 8, 11), "IBERIA"),
    CHINESE_PENT("CHINESE", listOf(0, 2, 4, 7, 9), "ASIA"),
    DEEP_HOUSE("DEEP HOUSE", listOf(0, 2, 3, 5, 7, 9, 10), "CLUB"),
    DRUM_AND_BASS("DNB", listOf(0, 2, 3, 5, 7, 8, 10), "CLUB");

    companion object {
        fun fromName(raw: String): MusicalScale =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true) }
                ?: PENTATONIC_MINOR
    }
}

data class ChordCheatPreset(
    val id: String,
    val name: String,
    val genre: String,
    val intervals: List<Int>
)

data class ChordCheatPack(
    val id: String,
    val label: String,
    val chords: List<ChordCheatPreset>
)

val CHORD_CHEAT_PACKS: List<ChordCheatPack> = listOf(
    ChordCheatPack(
        id = "deep_house",
        label = "DEEP HOUSE",
        chords = listOf(
            ChordCheatPreset("dh_min9", "m9", "DEEP HOUSE", listOf(0, 3, 7, 10, 14)),
            ChordCheatPreset("dh_min7", "m7", "DEEP HOUSE", listOf(0, 3, 7, 10)),
            ChordCheatPreset("dh_min11", "m11", "DEEP HOUSE", listOf(0, 3, 7, 10, 14, 17)),
            ChordCheatPreset("dh_maj9", "Maj9", "DEEP HOUSE", listOf(0, 4, 7, 11, 14)),
            ChordCheatPreset("dh_sus2", "sus2", "DEEP HOUSE", listOf(0, 2, 7, 12)),
            ChordCheatPreset("dh_69", "6/9", "DEEP HOUSE", listOf(0, 4, 7, 9, 14)),
            ChordCheatPreset("dh_min6", "m6", "DEEP HOUSE", listOf(0, 3, 7, 9)),
            ChordCheatPreset("dh_add9", "add9", "DEEP HOUSE", listOf(0, 4, 7, 14))
        )
    ),
    ChordCheatPack(
        id = "dnb",
        label = "DRUM & BASS",
        chords = listOf(
            ChordCheatPreset("dnb_min7", "m7", "DNB", listOf(0, 3, 7, 10)),
            ChordCheatPreset("dnb_min9", "m9", "DNB", listOf(0, 3, 7, 10, 14)),
            ChordCheatPreset("dnb_maj7", "Maj7", "DNB", listOf(0, 4, 7, 11)),
            ChordCheatPreset("dnb_sus4", "sus4", "DNB", listOf(0, 5, 7, 12)),
            ChordCheatPreset("dnb_dim7", "dim7", "DNB", listOf(0, 3, 6, 9)),
            ChordCheatPreset("dnb_m7b5", "m7b5", "DNB", listOf(0, 3, 6, 10)),
            ChordCheatPreset("dnb_5", "5th", "DNB", listOf(0, 7, 12)),
            ChordCheatPreset("dnb_dark", "Dark9", "DNB", listOf(0, 1, 7, 10))
        )
    ),
    ChordCheatPack(
        id = "edm",
        label = "EDM",
        chords = listOf(
            ChordCheatPreset("edm_maj", "Maj", "EDM", listOf(0, 4, 7, 12)),
            ChordCheatPreset("edm_min", "min", "EDM", listOf(0, 3, 7, 12)),
            ChordCheatPreset("edm_sus4", "sus4", "EDM", listOf(0, 5, 7, 12)),
            ChordCheatPreset("edm_add9", "add9", "EDM", listOf(0, 4, 7, 14)),
            ChordCheatPreset("edm_madd9", "m(9)", "EDM", listOf(0, 3, 7, 14)),
            ChordCheatPreset("edm_7", "Dom7", "EDM", listOf(0, 4, 7, 10)),
            ChordCheatPreset("edm_maj7", "Maj7", "EDM", listOf(0, 4, 7, 11)),
            ChordCheatPreset("edm_pwr", "Stack", "EDM", listOf(0, 7, 12, 19))
        )
    ),
    ChordCheatPack(
        id = "future_bass",
        label = "FUTURE BASS",
        chords = listOf(
            ChordCheatPreset("fb_maj9", "Maj9", "FUTURE BASS", listOf(0, 4, 7, 11, 14)),
            ChordCheatPreset("fb_min9", "m9", "FUTURE BASS", listOf(0, 3, 7, 10, 14)),
            ChordCheatPreset("fb_maj7", "Maj7#", "FUTURE BASS", listOf(0, 4, 7, 11, 18)),
            ChordCheatPreset("fb_min11", "m11", "FUTURE BASS", listOf(0, 3, 7, 10, 17)),
            ChordCheatPreset("fb_13", "13th", "FUTURE BASS", listOf(0, 4, 10, 14, 21)),
            ChordCheatPreset("fb_sus9", "9sus4", "FUTURE BASS", listOf(0, 5, 7, 10, 14)),
            ChordCheatPreset("fb_69", "6/9", "FUTURE BASS", listOf(0, 4, 7, 9, 14)),
            ChordCheatPreset("fb_open", "Open5", "FUTURE BASS", listOf(0, 7, 14, 19))
        )
    ),
    ChordCheatPack(
        id = "area_chords",
        label = "AREA CHORDS",
        chords = listOf(
            ChordCheatPreset("ar_i", "i7", "AREA", listOf(0, 3, 7, 10)),
            ChordCheatPreset("ar_ii", "ii°", "AREA", listOf(2, 5, 8, 12)),
            ChordCheatPreset("ar_iii", "III7", "AREA", listOf(3, 7, 10, 14)),
            ChordCheatPreset("ar_iv", "iv7", "AREA", listOf(5, 8, 12, 15)),
            ChordCheatPreset("ar_v", "v7", "AREA", listOf(7, 10, 14, 17)),
            ChordCheatPreset("ar_vi", "VI7", "AREA", listOf(8, 12, 15, 19)),
            ChordCheatPreset("ar_vii", "VII", "AREA", listOf(10, 14, 17, 22)),
            ChordCheatPreset("ar_vdom", "V7b9", "AREA", listOf(7, 11, 14, 17, 20))
        )
    )
)

data class ScaleRow(
    val pitchOffset: Int,
    val noteName: String,
    val isRoot: Boolean,
    val isBlackKey: Boolean
)

data class PadMidiKeyMapping(
    val gridSlot: Int, // 0..15 in 4x4 grid (row*4 + col)
    val scaleStep: Int, // 0..15 ascending degree from root
    val pitchOffset: Int,
    val noteName: String,
    val isRoot: Boolean
)

enum class ArpScope(val label: String) {
    SELECTED("SELECTED"),
    ALL("ALL NOTES")
}

enum class ArpDirection(val label: String) {
    UP("UP"),
    DOWN("DOWN"),
    UP_DOWN("UP-DN"),
    DOWN_UP("DN-UP"),
    RANDOM("RND"),
    ORDER("ORDER")
}

enum class ArpTimeDiv(val label: String, val stepSize: Float) {
    DIV_1_4("1/4", 4.0f),
    DIV_1_8("1/8", 2.0f),
    DIV_1_16("1/16", 1.0f),
    DIV_1_32("1/32", 0.5f),
    TRIPLET("TRIPLET", 2f / 3f)
}

data class ArpConfig(
    val scope: ArpScope = ArpScope.SELECTED,
    val direction: ArpDirection = ArpDirection.UP,
    val timeDiv: ArpTimeDiv = ArpTimeDiv.DIV_1_16,
    val octaveRange: Int = 1,
    val gate: Float = 0.75f,
    val swing: Float = 0.0f
)

enum class FloatingMenuPlacement {
    ABOVE,
    BELOW
}

data class FloatingAnchorResult(
    val xPx: Float,
    val yPx: Float,
    val placement: FloatingMenuPlacement
)

object PatternBankUtils {

    val ROOT_NOTE_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val BLACK_SEMITONES = setOf(1, 3, 6, 8, 10)

    fun pitchOffsetToNoteName(pitchOffset: Int): String {
        val midi = (60 + pitchOffset).coerceIn(0, 127)
        val noteIdx = midi % 12
        val octave = (midi / 12) - 1
        return "${ROOT_NOTE_NAMES[noteIdx]}$octave"
    }

    fun rootNameToSemitone(name: String): Int {
        val idx = ROOT_NOTE_NAMES.indexOfFirst { it.equals(name.trim(), ignoreCase = true) }
        return if (idx >= 0) idx else 0
    }

    fun quantizeStep(posSteps: Float, mode: SnapGrid, zoomX: Float = 1f): Float {
        val clamped = posSteps.coerceAtLeast(0f)
        val inc = mode.effectiveStepIncrement(zoomX)
        if (mode == SnapGrid.NONE || inc <= 0f) return clamped
        return ((clamped / inc).roundToInt() * inc).coerceAtLeast(0f)
    }

    /**
     * Maps velocity (0..127 MIDI or 0f..1f) into visual brightness multiplier [0.25f .. 1.0f].
     */
    fun velocityToBrightness(velocityNorm: Float): Float {
        val velMidi = (velocityNorm.coerceIn(0f, 1f) * 127f).coerceIn(0f, 127f)
        return (0.25f + (velMidi / 127f) * 0.75f).coerceIn(0.25f, 1.0f)
    }

    /**
     * Computes viewport-clamped anchor position for floating note selection menu with auto-flip
     * when approaching top/bottom/side edges.
     */
    fun computeAnchorWithAutoFlip(
        selectionMinX: Float,
        selectionMinY: Float,
        selectionMaxX: Float,
        selectionMaxY: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        menuWidth: Float,
        menuHeight: Float,
        marginPx: Float = 12f
    ): FloatingAnchorResult {
        val centerX = (selectionMinX + selectionMaxX) * 0.5f
        val clampedX = (centerX - menuWidth * 0.5f).coerceIn(
            marginPx,
            (viewportWidth - menuWidth - marginPx).coerceAtLeast(marginPx)
        )
        val aboveY = selectionMinY - menuHeight - marginPx
        val belowY = selectionMaxY + marginPx
        return if (aboveY >= marginPx || belowY + menuHeight > viewportHeight - marginPx) {
            val safeY = aboveY.coerceIn(
                marginPx,
                (viewportHeight - menuHeight - marginPx).coerceAtLeast(marginPx)
            )
            FloatingAnchorResult(clampedX, safeY, FloatingMenuPlacement.ABOVE)
        } else {
            FloatingAnchorResult(clampedX, belowY, FloatingMenuPlacement.BELOW)
        }
    }

    /**
     * Maps 16 pads in a 4x4 grid (row 0 top .. row 3 bottom) into chromatic/scale pitches starting
     * from bottom-left (pad slot 12) up to top-right (pad slot 3), just like MPC/Koala Keyboard mode.
     */
    fun buildPadMidiKeyboardMap(
        rootSemitone: Int,
        scale: MusicalScale,
        baseOctaveShift: Int = 0
    ): List<PadMidiKeyMapping> {
        val intervals = scale.intervals.ifEmpty { listOf(0) }
        val rootMod = ((rootSemitone % 12) + 12) % 12
        val result = ArrayList<PadMidiKeyMapping>(16)
        for (slot in 0 until 16) {
            val row = slot / 4
            val col = slot % 4
            val degreeIdx = (3 - row) * 4 + col
            val octave = degreeIdx / intervals.size
            val deg = degreeIdx % intervals.size
            val offset = (rootMod + baseOctaveShift * 12 + octave * 12 + intervals[deg]).coerceIn(-24, 24)
            result.add(
                PadMidiKeyMapping(
                    gridSlot = slot,
                    scaleStep = degreeIdx,
                    pitchOffset = offset,
                    noteName = pitchOffsetToNoteName(offset),
                    isRoot = (deg == 0)
                )
            )
        }
        return result
    }

    /**
     * Builds rows sorted top-to-bottom (highest pitch first, standard Piano Roll orientation)
     * across -12..+24 semitones relative to original pad sample pitch.
     */
    fun buildScaleRows(
        scale: MusicalScale,
        rootSemitone: Int,
        minSemitone: Int = -12,
        maxSemitone: Int = 24
    ): List<ScaleRow> {
        val rootMod = ((rootSemitone % 12) + 12) % 12
        val rows = mutableListOf<ScaleRow>()
        for (p in maxSemitone downTo minSemitone) {
            val midi = 60 + p
            val semitoneFromRoot = (((p - rootMod) % 12) + 12) % 12
            if (semitoneFromRoot in scale.intervals) {
                val absSemitone = ((midi % 12) + 12) % 12
                rows.add(
                    ScaleRow(
                        pitchOffset = p,
                        noteName = pitchOffsetToNoteName(p),
                        isRoot = semitoneFromRoot == 0,
                        isBlackKey = absSemitone in BLACK_SEMITONES
                    )
                )
            }
        }
        return rows
    }

    fun generateArpSequence(
        sourceNotes: List<SequenceNote>,
        cfg: ArpConfig,
        lengthSteps: Int,
        seed: Long = 1337L
    ): List<SequenceNote> {
        if (sourceNotes.isEmpty()) return emptyList()
        val maxTicks = (lengthSteps * 2).coerceAtLeast(2)
        val octaves = cfg.octaveRange.coerceIn(1, 4)

        // Build base ordered notes
        val sortedByTime = sourceNotes.sortedWith(compareBy<SequenceNote> { it.tick }.thenBy { it.pitchOffset }.thenBy { it.padIndex })
        val expanded = mutableListOf<SequenceNote>()
        for (oct in 0 until octaves) {
            sortedByTime.forEach { n ->
                expanded.add(n.copy(pitchOffset = (n.pitchOffset + oct * 12).coerceIn(-24, 24)))
            }
        }

        val orderedCycle = when (cfg.direction) {
            ArpDirection.ORDER -> expanded
            ArpDirection.UP -> expanded.sortedWith(compareBy<SequenceNote> { it.pitchOffset }.thenBy { it.padIndex })
            ArpDirection.DOWN -> expanded.sortedWith(compareByDescending<SequenceNote> { it.pitchOffset }.thenByDescending { it.padIndex })
            ArpDirection.UP_DOWN -> {
                val up = expanded.sortedWith(compareBy<SequenceNote> { it.pitchOffset }.thenBy { it.padIndex })
                if (up.size <= 2) up else up + up.drop(1).dropLast(1).reversed()
            }
            ArpDirection.DOWN_UP -> {
                val down = expanded.sortedWith(compareByDescending<SequenceNote> { it.pitchOffset }.thenByDescending { it.padIndex })
                if (down.size <= 2) down else down + down.drop(1).dropLast(1).reversed()
            }
            ArpDirection.RANDOM -> expanded.shuffled(Random(seed))
        }.ifEmpty { expanded }

        val minStep = sourceNotes.minOf { it.tick * 0.5f + it.shift }.coerceIn(0f, lengthSteps.toFloat() - 0.5f)
        val rawEndStep = sourceNotes.maxOf { (it.tick + it.durationTicks) * 0.5f + it.shift }
        val endStep = max(minStep + max(4f, cfg.timeDiv.stepSize * 4f), rawEndStep).coerceAtMost(lengthSteps.toFloat())

        val stepInc = cfg.timeDiv.stepSize.coerceAtLeast(0.25f)
        val durTicks = (stepInc * 2f * cfg.gate.coerceIn(0.1f, 1.0f)).roundToInt().coerceIn(1, maxTicks)
        val generated = mutableListOf<SequenceNote>()

        var stepCursor = minStep
        var hitIdx = 0
        val rng = Random(seed + 77)
        while (stepCursor < endStep - 0.01f && generated.size < 256) {
            val template = if (cfg.direction == ArpDirection.RANDOM) {
                orderedCycle[rng.nextInt(orderedCycle.size)]
            } else {
                orderedCycle[hitIdx % orderedCycle.size]
            }
            val swingSteps = if (hitIdx % 2 == 1) cfg.swing.coerceIn(0f, 1f) * (stepInc * 0.45f) else 0f
            val finalStep = (stepCursor + swingSteps).coerceIn(0f, lengthSteps.toFloat() - 0.05f)
            val (tick, shift) = floatStepToTickAndShift(finalStep, lengthSteps)
            generated.add(
                template.copy(
                    tick = tick.coerceIn(0, maxTicks - 1),
                    shift = shift,
                    durationTicks = durTicks.coerceIn(1, (maxTicks - tick).coerceAtLeast(1))
                )
            )
            stepCursor += stepInc
            hitIdx++
        }
        return mergeDeduplicated(emptyList(), generated)
    }

    fun applyArp(
        allNotes: List<SequenceNote>,
        selectedKeys: Set<NoteKey>,
        cfg: ArpConfig,
        lengthSteps: Int,
        seed: Long = System.currentTimeMillis()
    ): Pair<List<SequenceNote>, Set<NoteKey>> {
        val useSelected = cfg.scope == ArpScope.SELECTED && selectedKeys.isNotEmpty()
        val targets = if (useSelected) allNotes.filter { it.noteKey() in selectedKeys } else allNotes
        if (targets.isEmpty()) return allNotes to selectedKeys
        val targetSet = targets.map { it.noteKey() }.toSet()
        val remaining = allNotes.filterNot { it.noteKey() in targetSet }
        val arpNotes = generateArpSequence(targets, cfg, lengthSteps, seed)
        val merged = mergeDeduplicated(remaining, arpNotes)
        return merged to arpNotes.map { it.noteKey() }.toSet()
    }

    fun quantizeNotes(
        allNotes: List<SequenceNote>,
        selectedKeys: Set<NoteKey>,
        snapGrid: SnapGrid,
        lengthSteps: Int,
        zoomX: Float = 1f
    ): Pair<List<SequenceNote>, Set<NoteKey>> {
        val targets = if (selectedKeys.isNotEmpty()) selectedKeys else allNotes.map { it.noteKey() }.toSet()
        if (targets.isEmpty()) return allNotes to selectedKeys
        val inc = snapGrid.effectiveStepIncrement(zoomX).let { if (it <= 0f) 1f else it }
        val maxTick = (lengthSteps * 2 - 1).coerceAtLeast(1)

        val unselected = allNotes.filter { it.noteKey() !in targets }
        val snapped = allNotes.filter { it.noteKey() in targets }.map { n ->
            val posSteps = n.tick * 0.5f + n.shift
            val targetSteps = ((posSteps / inc).roundToInt() * inc).coerceIn(0f, lengthSteps.toFloat() - 0.1f)
            val newTick = (targetSteps * 2f).roundToInt().coerceIn(0, maxTick)
            n.copy(tick = newTick, shift = 0f)
        }
        val merged = mergeDeduplicated(unselected, snapped)
        return merged to snapped.map { it.noteKey() }.toSet()
    }

    const val PATTERN_BANK_SIZE = 24
    const val NUM_PADS = 64
    const val MAX_STEPS = 256
    const val MAX_TICKS = 512

    val PATTERN_LENGTH_OPTIONS: List<Pair<Int, String>> = listOf(
        4 to "/4 (1/4 BAR)",
        8 to "/2 (1/2 BAR)",
        16 to "/1 (1 BAR)",
        32 to "2 BARS",
        64 to "4 BARS",
        128 to "/8 (8 BARS)",
        256 to "/16 (16 BARS)"
    )

    fun emptyPatternBank(): List<PatternSlotConfig> {
        return List(PATTERN_BANK_SIZE) { idx ->
            PatternSlotConfig(index = idx, lengthSteps = 16, notes = emptyList())
        }
    }

    fun defaultPatternBank(): List<PatternSlotConfig> {
        val notes0 = captureEngineNotes()
        val bank = MutableList(PATTERN_BANK_SIZE) { idx ->
            PatternSlotConfig(index = idx, lengthSteps = 16, notes = emptyList())
        }
        if (notes0.isNotEmpty()) {
            bank[0] = PatternSlotConfig(
                index = 0,
                lengthSteps = NativeEngine.getPatternLength().coerceIn(8, MAX_STEPS),
                notes = notes0
            )
        }
        return bank
    }

    fun captureEngineNotes(): List<SequenceNote> {
        if (!NativeEngine.isAvailable) return emptyList()
        val flat = NativeEngine.exportActiveNotesFlat()
        val list = mutableListOf<SequenceNote>()
        var i = 0
        while (i + 5 < flat.size) {
            list.add(
                SequenceNote(
                    padIndex = flat[i].toInt().coerceIn(0, NUM_PADS - 1),
                    tick = flat[i + 1].toInt().coerceIn(0, MAX_TICKS - 1),
                    velocity = flat[i + 2].coerceIn(0.05f, 1.0f),
                    shift = flat[i + 3].coerceIn(-0.50f, 0.75f),
                    durationTicks = flat[i + 4].toInt().coerceIn(1, MAX_TICKS),
                    pitchOffset = flat[i + 5].roundToInt().coerceIn(-24, 24)
                )
            )
            i += 6
        }
        return list
    }

    fun pushPatternToEngine(slot: PatternSlotConfig) {
        if (!NativeEngine.isAvailable) return
        val notes = slot.notes
        NativeEngine.applyPatternSnapshot(
            lengthSteps = slot.lengthSteps.coerceIn(8, MAX_STEPS),
            pads = IntArray(notes.size) { notes[it].padIndex },
            ticks = IntArray(notes.size) { notes[it].tick },
            velocities = FloatArray(notes.size) { notes[it].velocity },
            shifts = FloatArray(notes.size) { notes[it].shift },
            durationTicks = IntArray(notes.size) { notes[it].durationTicks },
            pitchOffsets = FloatArray(notes.size) { notes[it].pitchOffset.toFloat() }
        )
    }

    fun floatStepToTickAndShift(stepPos: Float, maxSteps: Int): Pair<Int, Float> {
        val totalTicks = (maxSteps * 2).coerceIn(2, MAX_TICKS)
        val clampedStep = stepPos.coerceIn(0f, maxSteps.toFloat() - 0.01f)
        val rawTickFloat = clampedStep * 2f
        val nearestTick = rawTickFloat.roundToInt().coerceIn(0, totalTicks - 1)
        val residualSteps = (rawTickFloat - nearestTick) * 0.5f
        return nearestTick to residualSteps.coerceIn(-0.50f, 0.75f)
    }

    fun barLabelForLength(lengthSteps: Int): String = when (lengthSteps) {
        4 -> "1/4 BAR"
        8 -> "1/2 BAR"
        16 -> "1 BAR"
        32 -> "2 BARS"
        64 -> "4 BARS"
        128 -> "8 BARS"
        256 -> "16 BARS"
        else -> "${lengthSteps}S"
    }

    /**
     * Exact single-note hit-testing with zero cross-row bleed.
     * Always prefers notes whose exact drawn box contains (posX, posY).
     */
    fun hitTestNoteExact(
        visibleNotes: List<SequenceNote>,
        posX: Float,
        posY: Float,
        isMelodicMode: Boolean,
        scaleRows: List<ScaleRow>,
        stepWidthPx: Float,
        trackHeightPx: Float
    ): SequenceNote? {
        if (stepWidthPx <= 0f || trackHeightPx <= 0f || visibleNotes.isEmpty()) return null
        val rowCount = if (isMelodicMode) scaleRows.size else NUM_PADS
        val hitRow = (posY / trackHeightPx).toInt()
        if (hitRow !in 0 until rowCount) return null
        var fallbackCandidate: SequenceNote? = null
        val slopPx = (stepWidthPx * 0.12f).coerceAtMost(8f)
        for (i in visibleNotes.indices.reversed()) {
            val n = visibleNotes[i]
            val noteRow = if (isMelodicMode) {
                scaleRows.indexOfFirst { it.pitchOffset == n.pitchOffset }
            } else {
                n.padIndex
            }
            if (noteRow != hitRow) continue
            val noteLeft = (n.tick * 0.5f + n.shift) * stepWidthPx
            val noteW = (n.durationTicks * 0.5f * stepWidthPx).coerceAtLeast(stepWidthPx * 0.45f)
            val noteRight = noteLeft + noteW
            if (posX in noteLeft..noteRight) {
                return n
            }
            if (fallbackCandidate == null && posX in (noteLeft - slopPx)..(noteRight + slopPx)) {
                fallbackCandidate = n
            }
        }
        return fallbackCandidate
    }

    /**
     * Shifts every note belonging to [padIndex] (and optional [pitchOffset] in melodic mode)
     * by [shiftNorm] in [-1.0f .. +1.0f] (-100%..+100%), adjusting tick cleanly for offsets > 0.5 steps.
     */
    fun applyTrackShift(
        allNotes: List<SequenceNote>,
        padIndex: Int,
        shiftNorm: Float,
        lengthSteps: Int,
        pitchOffsetFilter: Int? = null
    ): List<SequenceNote> {
        val clamped = shiftNorm.coerceIn(-1.0f, 1.0f)
        val clampedShiftField = clamped.coerceIn(-0.50f, 0.75f)
        val tickBias = when {
            clamped > 0.75f -> 1
            clamped < -0.50f -> -1
            else -> 0
        }
        val maxTick = (lengthSteps * 2 - 1).coerceAtLeast(1)
        val untouched = ArrayList<SequenceNote>(allNotes.size)
        val updated = ArrayList<SequenceNote>()
        for (n in allNotes) {
            val matches = n.padIndex == padIndex && (pitchOffsetFilter == null || n.pitchOffset == pitchOffsetFilter)
            if (!matches) {
                untouched.add(n)
            } else {
                val targetTick = (n.tick + tickBias).coerceIn(0, maxTick)
                updated.add(n.copy(tick = targetTick, shift = clampedShiftField))
            }
        }
        return if (updated.isEmpty()) allNotes else mergeDeduplicated(untouched, updated)
    }

    fun trackShiftPercent(
        allNotes: List<SequenceNote>,
        padIndex: Int,
        pitchOffsetFilter: Int? = null
    ): Int {
        val matching = allNotes.filter {
            it.padIndex == padIndex && (pitchOffsetFilter == null || it.pitchOffset == pitchOffsetFilter)
        }
        if (matching.isEmpty()) return 0
        val avg = matching.map { it.shift }.average().toFloat()
        return (avg * 100f).roundToInt().coerceIn(-100, 100)
    }

    fun doublePatternSlot(slot: PatternSlotConfig): PatternSlotConfig {
        val oldLen = slot.lengthSteps.coerceIn(8, MAX_STEPS)
        if (oldLen >= MAX_STEPS) return slot
        val newLen = (oldLen * 2).coerceAtMost(MAX_STEPS)
        val offsetTicks = oldLen * 2
        val maxTick = newLen * 2
        val cloned = slot.notes.mapNotNull { n ->
            val nextTick = n.tick + offsetTicks
            if (nextTick >= maxTick) null
            else n.copy(
                tick = nextTick,
                durationTicks = n.durationTicks.coerceIn(1, maxTick - nextTick)
            )
        }
        return slot.copy(
            lengthSteps = newLen,
            notes = mergeDeduplicated(slot.notes, cloned)
        )
    }

    fun findNextEmptySlotIndex(bank: List<PatternSlotConfig>, afterIndex: Int): Int? {
        if (bank.isEmpty()) return null
        val size = bank.size
        for (step in 1 until size) {
            val idx = (afterIndex + step) % size
            if (bank[idx].notes.isEmpty()) return idx
        }
        return null
    }

    fun mergePatternSlots(
        bank: List<PatternSlotConfig>,
        selectedIndices: List<Int>,
        targetIndex: Int
    ): PatternSlotConfig {
        if (selectedIndices.isEmpty()) {
            return bank.getOrElse(targetIndex) { PatternSlotConfig(targetIndex) }
        }
        var cumulativeSteps = 0
        val mergedNotes = mutableListOf<SequenceNote>()
        selectedIndices.forEach { srcIdx ->
            val src = bank.getOrNull(srcIdx) ?: return@forEach
            val srcLen = src.lengthSteps.coerceIn(8, MAX_STEPS)
            val tickOffset = cumulativeSteps * 2
            if (tickOffset < MAX_TICKS) {
                src.notes.forEach { n ->
                    val newTick = n.tick + tickOffset
                    if (newTick in 0 until MAX_TICKS) {
                        mergedNotes.add(
                            n.copy(
                                tick = newTick,
                                durationTicks = n.durationTicks.coerceIn(1, MAX_TICKS - newTick)
                            )
                        )
                    }
                }
            }
            cumulativeSteps += srcLen
        }
        val finalLen = cumulativeSteps.coerceIn(8, MAX_STEPS)
        val maxTicks = finalLen * 2
        val trimmed = mergedNotes.filter { it.tick < maxTicks }
        return PatternSlotConfig(
            index = targetIndex,
            lengthSteps = finalLen,
            notes = mergeDeduplicated(emptyList(), trimmed)
        )
    }

    /**
     * Koala-style "Mix": overlays source notes on top of target notes in place.
     * Preserves the longer pattern length (clamped to MAX_STEPS) and deduplicates identical hits.
     */
    fun mixPatternSlots(
        source: PatternSlotConfig,
        target: PatternSlotConfig
    ): PatternSlotConfig {
        val srcLen = source.lengthSteps.coerceIn(8, MAX_STEPS)
        val dstLen = target.lengthSteps.coerceIn(8, MAX_STEPS)
        val finalLen = maxOf(srcLen, dstLen).coerceIn(8, MAX_STEPS)
        val maxTicks = finalLen * 2
        val validTarget = target.notes.filter { it.tick in 0 until maxTicks }
        val validSource = source.notes.filter { it.tick in 0 until maxTicks }.map { n ->
            n.copy(durationTicks = n.durationTicks.coerceIn(1, maxTicks - n.tick))
        }
        return target.copy(
            index = target.index,
            lengthSteps = finalLen,
            notes = mergeDeduplicated(validTarget, validSource)
        )
    }

    /**
     * Koala-style "Add to end": appends source notes immediately after target's length,
     * extending target's lengthSteps up to MAX_STEPS (16 bars).
     */
    fun appendPatternSlot(
        source: PatternSlotConfig,
        target: PatternSlotConfig
    ): PatternSlotConfig {
        val dstLen = target.lengthSteps.coerceIn(8, MAX_STEPS)
        val srcLen = source.lengthSteps.coerceIn(8, MAX_STEPS)
        val tickOffset = dstLen * 2
        val finalLen = (dstLen + srcLen).coerceIn(8, MAX_STEPS)
        val maxTicks = finalLen * 2
        val appendedNotes = if (tickOffset < MAX_TICKS) {
            source.notes.mapNotNull { n ->
                val newTick = n.tick + tickOffset
                if (newTick !in 0 until maxTicks) null
                else n.copy(
                    tick = newTick,
                    durationTicks = n.durationTicks.coerceIn(1, maxTicks - newTick)
                )
            }
        } else {
            emptyList()
        }
        val baseNotes = target.notes.filter { it.tick in 0 until maxTicks }
        return target.copy(
            index = target.index,
            lengthSteps = finalLen,
            notes = mergeDeduplicated(baseNotes, appendedNotes)
        )
    }

    fun findNotesIntersectingRect(
        notes: List<SequenceNote>,
        isMelodicMode: Boolean,
        activeEditPad: Int,
        scaleRows: List<ScaleRow>,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        stepWidthPx: Float,
        trackHeightPx: Float
    ): Set<NoteKey> {
        val minX = minOf(startX, endX)
        val maxX = maxOf(startX, endX)
        val minY = minOf(startY, endY)
        val maxY = maxOf(startY, endY)
        val selected = LinkedHashSet<NoteKey>()

        notes.forEach { n ->
            val rowIdx = if (isMelodicMode) {
                if (n.padIndex != activeEditPad) return@forEach
                scaleRows.indexOfFirst { it.pitchOffset == n.pitchOffset }
                    .takeIf { it >= 0 } ?: return@forEach
            } else {
                n.padIndex
            }
            val noteLeft = ((n.tick * 0.5f) + n.shift) * stepWidthPx
            val noteW = (n.durationTicks * 0.5f * stepWidthPx).coerceAtLeast(stepWidthPx * 0.45f)
            val noteRight = noteLeft + noteW
            val noteTop = rowIdx * trackHeightPx
            val noteBottom = noteTop + trackHeightPx

            if (noteRight >= minX && noteLeft <= maxX && noteBottom >= minY && noteTop <= maxY) {
                selected.add(n.noteKey())
            }
        }
        return selected
    }

    fun applyGroupVelocity(
        allNotes: List<SequenceNote>,
        selectedKeys: Set<NoteKey>,
        multiplier: Float
    ): List<SequenceNote> {
        if (selectedKeys.isEmpty()) return allNotes
        return allNotes.map { n ->
            if (n.noteKey() in selectedKeys) {
                n.copy(velocity = (n.velocity * multiplier).coerceIn(0.10f, 1.00f))
            } else n
        }
    }

    fun applyGroupNudgeTicks(
        allNotes: List<SequenceNote>,
        selectedKeys: Set<NoteKey>,
        snapGrid: SnapGrid,
        direction: Int,
        lengthSteps: Int
    ): Pair<List<SequenceNote>, Set<NoteKey>> {
        if (selectedKeys.isEmpty()) return allNotes to selectedKeys
        val maxTick = (lengthSteps * 2 - 1).coerceAtLeast(1)
        val inc = snapGrid.effectiveStepIncrement().let { if (it > 0f) it else 0.5f }
        val delta = maxOf(1, (inc * 2f).roundToInt()) * (if (direction < 0) -1 else 1)

        val unselected = allNotes.filter { it.noteKey() !in selectedKeys }
        val moved = allNotes.filter { it.noteKey() in selectedKeys }.map { n ->
            n.copy(tick = (n.tick + delta).coerceIn(0, maxTick))
        }
        val merged = mergeDeduplicated(unselected, moved)
        return merged to moved.map { it.noteKey() }.toSet()
    }

    fun applyGroupSnapFit(
        allNotes: List<SequenceNote>,
        selectedKeys: Set<NoteKey>,
        snapGrid: SnapGrid,
        lengthSteps: Int
    ): Pair<List<SequenceNote>, Set<NoteKey>> =
        quantizeNotes(allNotes, selectedKeys, snapGrid, lengthSteps)

    fun resolveBatchTargets(selectedKeys: Set<NoteKey>, activeKey: NoteKey?): Set<NoteKey> {
        return when {
            selectedKeys.size > 1 -> selectedKeys
            activeKey != null -> setOf(activeKey)
            else -> emptySet()
        }
    }

    fun applyBatchShift(
        allNotes: List<SequenceNote>,
        targets: Set<NoteKey>,
        newShift: Float
    ): List<SequenceNote> {
        if (targets.isEmpty()) return allNotes
        val clamped = newShift.coerceIn(-0.50f, 0.75f)
        return allNotes.map { n ->
            if (n.noteKey() in targets) n.copy(shift = clamped) else n
        }
    }

    fun applyBatchVelocity(
        allNotes: List<SequenceNote>,
        targets: Set<NoteKey>,
        newVelocity: Float
    ): List<SequenceNote> {
        if (targets.isEmpty()) return allNotes
        val clamped = newVelocity.coerceIn(0.10f, 1.00f)
        return allNotes.map { n ->
            if (n.noteKey() in targets) n.copy(velocity = clamped) else n
        }
    }

    fun applyBatchDurationDelta(
        allNotes: List<SequenceNote>,
        targets: Set<NoteKey>,
        deltaTicks: Int,
        lengthSteps: Int
    ): List<SequenceNote> {
        if (targets.isEmpty()) return allNotes
        val maxDur = (lengthSteps * 2).coerceAtLeast(1)
        return allNotes.map { n ->
            if (n.noteKey() in targets) {
                n.copy(durationTicks = (n.durationTicks + deltaTicks).coerceIn(1, maxDur))
            } else n
        }
    }

    fun applyMoveNotes(
        allNotes: List<SequenceNote>,
        movingKeys: Set<NoteKey>,
        deltaSteps: Float,
        deltaRows: Int,
        snapGrid: SnapGrid,
        lengthSteps: Int,
        isMelodicMode: Boolean,
        scaleRows: List<ScaleRow>,
        zoomX: Float = 1f
    ): Pair<List<SequenceNote>, Set<NoteKey>> {
        if (movingKeys.isEmpty()) return allNotes to movingKeys
        val movingNotes = allNotes.filter { it.noteKey() in movingKeys }
        if (movingNotes.isEmpty()) return allNotes to movingKeys
        val unselected = allNotes.filter { it.noteKey() !in movingKeys }
        val inc = snapGrid.effectiveStepIncrement(zoomX)
        val maxStep = (lengthSteps.toFloat() - 0.1f).coerceAtLeast(0f)

        // Clamp shared horizontal & vertical delta across the moving group so spacing stays intact
        // and unselected notes (e.g. upper rows) are NEVER affected.
        val minCurStep = movingNotes.minOf { it.tick * 0.5f + it.shift }
        val maxCurStep = movingNotes.maxOf { it.tick * 0.5f + it.shift }
        val minDeltaStep = -minCurStep
        val maxDeltaStep = (maxStep - maxCurStep).coerceAtLeast(minDeltaStep)
        val clampedDeltaSteps = deltaSteps.coerceIn(minDeltaStep, maxDeltaStep)

        val rowIndices = movingNotes.map { n ->
            if (isMelodicMode && scaleRows.isNotEmpty()) {
                scaleRows.indexOfFirst { it.pitchOffset == n.pitchOffset }.let { if (it >= 0) it else 0 }
            } else n.padIndex
        }
        val maxRowIdx = if (isMelodicMode && scaleRows.isNotEmpty()) scaleRows.lastIndex else (NUM_PADS - 1)
        val clampedDeltaRows = deltaRows.coerceIn(-rowIndices.min(), maxRowIdx - rowIndices.max())

        val moved = movingNotes.mapIndexed { idx, n ->
            val currentStep = n.tick * 0.5f + n.shift
            val targetRaw = (currentStep + clampedDeltaSteps).coerceIn(0f, maxStep)
            val targetStep = if (snapGrid.isFree || inc <= 0f) {
                targetRaw
            } else {
                ((targetRaw / inc).roundToInt() * inc).coerceIn(0f, maxStep)
            }
            val (newTick, newShift) = floatStepToTickAndShift(targetStep, lengthSteps)

            if (isMelodicMode && scaleRows.isNotEmpty()) {
                val targetRowIdx = (rowIndices[idx] + clampedDeltaRows).coerceIn(0, scaleRows.lastIndex)
                n.copy(
                    tick = newTick,
                    shift = newShift,
                    pitchOffset = scaleRows[targetRowIdx].pitchOffset
                )
            } else {
                n.copy(
                    padIndex = (rowIndices[idx] + clampedDeltaRows).coerceIn(0, NUM_PADS - 1),
                    tick = newTick,
                    shift = newShift
                )
            }
        }
        val merged = mergeDeduplicated(unselected, moved)
        return merged to moved.map { it.noteKey() }.toSet()
    }

    fun applyLegato(allNotes: List<SequenceNote>, selectedKeys: Set<NoteKey>, lengthSteps: Int): List<SequenceNote> {
        val maxTicks = lengthSteps * 2
        val targetKeys = if (selectedKeys.isEmpty()) allNotes.map { it.noteKey() }.toSet() else selectedKeys
        val groupedByTrack = allNotes.groupBy { it.padIndex to it.pitchOffset }
        return allNotes.map { note ->
            if (note.noteKey() !in targetKeys) {
                note
            } else {
                val trackNotes = groupedByTrack[note.padIndex to note.pitchOffset].orEmpty().sortedBy { it.tick }
                val nextNote = trackNotes.firstOrNull { it.tick > note.tick }
                val newDur = ((nextNote?.tick ?: maxTicks) - note.tick).coerceIn(1, maxTicks)
                note.copy(durationTicks = newDur)
            }
        }
    }

    @JvmName("applyLegatoPairs")
    fun applyLegato(allNotes: List<SequenceNote>, selectedKeys: Set<Pair<Int, Int>>, lengthSteps: Int): List<SequenceNote> {
        return applyLegato(allNotes, mapPairKeys(allNotes, selectedKeys), lengthSteps)
    }

    fun applyReverse(allNotes: List<SequenceNote>, selectedKeys: Set<NoteKey>, lengthSteps: Int): List<SequenceNote> {
        val maxTicks = lengthSteps * 2
        val targetNotes = if (selectedKeys.isEmpty()) allNotes else allNotes.filter { it.noteKey() in selectedKeys }
        if (targetNotes.isEmpty()) return allNotes

        val targetKeySet = targetNotes.map { it.noteKey() }.toSet()
        val remaining = allNotes.filter { it.noteKey() !in targetKeySet }
        val minTick = if (targetNotes.size > 1) targetNotes.minOf { it.tick } else 0
        val maxEnd = if (targetNotes.size > 1) targetNotes.maxOf { (it.tick + it.durationTicks).coerceAtMost(maxTicks) } else maxTicks

        val transformed = targetNotes.map { n ->
            val mirroredStart = (maxEnd - (n.tick - minTick) - n.durationTicks).coerceIn(0, maxTicks - 1)
            n.copy(
                tick = mirroredStart,
                shift = (-n.shift).coerceIn(-0.50f, 0.75f)
            )
        }
        return mergeDeduplicated(remaining, transformed)
    }

    @JvmName("applyReversePairs")
    fun applyReverse(allNotes: List<SequenceNote>, selectedKeys: Set<Pair<Int, Int>>, lengthSteps: Int): List<SequenceNote> {
        return applyReverse(allNotes, mapPairKeys(allNotes, selectedKeys), lengthSteps)
    }

    fun applyScale200(allNotes: List<SequenceNote>, selectedKeys: Set<NoteKey>, lengthSteps: Int): List<SequenceNote> {
        val maxTicks = lengthSteps * 2
        val targetNotes = if (selectedKeys.isEmpty()) allNotes else allNotes.filter { it.noteKey() in selectedKeys }
        if (targetNotes.isEmpty()) return allNotes

        val targetKeySet = targetNotes.map { it.noteKey() }.toSet()
        val remaining = allNotes.filter { it.noteKey() !in targetKeySet }
        val anchor = if (targetNotes.size > 1) targetNotes.minOf { it.tick } else targetNotes.first().tick

        val transformed = targetNotes.mapNotNull { n ->
            val rel = n.tick - anchor
            val newTick = if (targetNotes.size > 1) anchor + rel * 2 else n.tick
            if (newTick >= maxTicks) null
            else n.copy(
                tick = newTick.coerceIn(0, maxTicks - 1),
                durationTicks = (n.durationTicks * 2).coerceIn(1, maxTicks - newTick)
            )
        }
        return mergeDeduplicated(remaining, transformed)
    }

    @JvmName("applyScale200Pairs")
    fun applyScale200(allNotes: List<SequenceNote>, selectedKeys: Set<Pair<Int, Int>>, lengthSteps: Int): List<SequenceNote> {
        return applyScale200(allNotes, mapPairKeys(allNotes, selectedKeys), lengthSteps)
    }

    fun applyScale50(allNotes: List<SequenceNote>, selectedKeys: Set<NoteKey>, lengthSteps: Int): List<SequenceNote> {
        val maxTicks = lengthSteps * 2
        val targetNotes = if (selectedKeys.isEmpty()) allNotes else allNotes.filter { it.noteKey() in selectedKeys }
        if (targetNotes.isEmpty()) return allNotes

        val targetKeySet = targetNotes.map { it.noteKey() }.toSet()
        val remaining = allNotes.filter { it.noteKey() !in targetKeySet }
        val anchor = if (targetNotes.size > 1) targetNotes.minOf { it.tick } else targetNotes.first().tick

        val transformed = targetNotes.map { n ->
            val rel = n.tick - anchor
            val newTick = if (targetNotes.size > 1) (anchor + rel / 2).coerceIn(0, maxTicks - 1) else n.tick
            n.copy(
                tick = newTick,
                durationTicks = (n.durationTicks / 2).coerceAtLeast(1)
            )
        }
        return mergeDeduplicated(remaining, transformed)
    }

    @JvmName("applyScale50Pairs")
    fun applyScale50(allNotes: List<SequenceNote>, selectedKeys: Set<Pair<Int, Int>>, lengthSteps: Int): List<SequenceNote> {
        return applyScale50(allNotes, mapPairKeys(allNotes, selectedKeys), lengthSteps)
    }

    fun applyRepeat(allNotes: List<SequenceNote>, selectedKeys: Set<NoteKey>, lengthSteps: Int): Pair<List<SequenceNote>, Set<NoteKey>> {
        val maxTicks = lengthSteps * 2
        val targetNotes = if (selectedKeys.isEmpty()) allNotes else allNotes.filter { it.noteKey() in selectedKeys }
        if (targetNotes.isEmpty()) return allNotes to selectedKeys

        val minTick = targetNotes.minOf { it.tick }
        val spanTicks = if (targetNotes.size > 1) {
            (targetNotes.maxOf { it.tick + it.durationTicks } - minTick).coerceAtLeast(2)
        } else {
            targetNotes.first().durationTicks.coerceAtLeast(1)
        }

        val added = targetNotes.mapNotNull { n ->
            val nextTick = n.tick + spanTicks
            if (nextTick >= maxTicks) null
            else n.copy(tick = nextTick)
        }
        if (added.isEmpty()) return allNotes to selectedKeys
        val merged = mergeDeduplicated(allNotes, added)
        val newSelection = added.map { it.noteKey() }.toSet()
        return merged to newSelection
    }

    @JvmName("applyRepeatPairs")
    fun applyRepeat(allNotes: List<SequenceNote>, selectedKeys: Set<Pair<Int, Int>>, lengthSteps: Int): Pair<List<SequenceNote>, Set<Pair<Int, Int>>> {
        val (merged, newKeys) = applyRepeat(allNotes, mapPairKeys(allNotes, selectedKeys), lengthSteps)
        return merged to newKeys.map { it.padIndex to it.tick }.toSet()
    }

    fun applyHumanize(allNotes: List<SequenceNote>, seed: Long = System.currentTimeMillis()): List<SequenceNote> {
        val rng = Random(seed)
        return allNotes.map { n ->
            val velJitter = (rng.nextFloat() * 0.24f) - 0.12f
            val shiftJitter = (rng.nextFloat() * 0.16f) - 0.08f
            n.copy(
                velocity = (n.velocity + velJitter).coerceIn(0.25f, 1.0f),
                shift = (n.shift + shiftJitter).coerceIn(-0.50f, 0.75f)
            )
        }
    }

    private fun mapPairKeys(allNotes: List<SequenceNote>, pairKeys: Set<Pair<Int, Int>>): Set<NoteKey> {
        if (pairKeys.isEmpty()) return emptySet()
        return allNotes.filter { (it.padIndex to it.tick) in pairKeys }.map { it.noteKey() }.toSet()
    }

    fun mergeDeduplicated(base: List<SequenceNote>, incoming: List<SequenceNote>): List<SequenceNote> {
        val map = LinkedHashMap<NoteKey, SequenceNote>()
        base.forEach { map[it.noteKey()] = it }
        incoming.forEach { map[it.noteKey()] = it }
        return map.values.sortedWith(
            compareBy<SequenceNote> { it.tick }.thenBy { it.padIndex }.thenBy { it.pitchOffset }
        )
    }
}
