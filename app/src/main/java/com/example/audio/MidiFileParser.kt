package com.example.audio

import com.example.NativeEngine
import com.example.project.PatternSlotConfig
import com.example.project.SequenceNote
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

data class ParsedMidiPattern(
    val fileName: String,
    val detectedBpm: Float,
    val suggestedLengthSteps: Int,
    val notes: List<SequenceNote>,
    val trackCount: Int,
    val isDrumPattern: Boolean
) {
    fun toPatternSlot(slotIndex: Int): PatternSlotConfig =
        PatternSlotConfig(
            index = slotIndex,
            lengthSteps = suggestedLengthSteps.coerceIn(8, NativeEngine.MAX_STEPS),
            notes = notes
        )
}

object MidiFileParser {

    fun parse(bytes: ByteArray, fileName: String, targetMelodicPad: Int = 0): Result<ParsedMidiPattern> {
        return try {
            if (bytes.size < 14) {
                return Result.failure(IllegalArgumentException("MIDI file too short"))
            }
            var pos = 0
            fun readAscii(len: Int): String {
                val s = String(bytes, pos, len, Charsets.US_ASCII)
                pos += len
                return s
            }
            fun readU16(): Int {
                val v = ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
                pos += 2
                return v
            }
            fun readU32(): Int {
                val v = ((bytes[pos].toInt() and 0xFF) shl 24) or
                    ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                    ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
                    (bytes[pos + 3].toInt() and 0xFF)
                pos += 4
                return v
            }

            if (readAscii(4) != "MThd") {
                return Result.failure(IllegalArgumentException("Not a valid Standard MIDI file"))
            }
            val headerLen = readU32()
            /* val format = */ readU16()
            val numTracks = readU16()
            val division = readU16()
            if (headerLen > 6) pos += (headerLen - 6)

            val ppqn = if ((division and 0x8000) == 0) max(24, division) else 480
            var tempoUsecPerQuarter = 500_000L // default 120 BPM

            data class RawNote(
                val startTickAbs: Long,
                var endTickAbs: Long,
                val channel: Int,
                val key: Int,
                val velocity: Int
            )

            val finishedNotes = mutableListOf<RawNote>()

            for (tr in 0 until numTracks) {
                if (pos + 8 > bytes.size) break
                val chunkId = readAscii(4)
                val chunkLen = readU32()
                val chunkEnd = min(bytes.size, pos + chunkLen)
                if (chunkId != "MTrk") {
                    pos = chunkEnd
                    continue
                }

                var absTick = 0L
                var runningStatus = 0
                val openNotes = HashMap<Int, RawNote>()

                fun readVlq(): Long {
                    var value = 0L
                    var count = 0
                    while (pos < chunkEnd && count < 4) {
                        val b = bytes[pos++].toInt() and 0xFF
                        value = (value shl 7) or (b and 0x7F).toLong()
                        count++
                        if ((b and 0x80) == 0) break
                    }
                    return value
                }

                while (pos < chunkEnd) {
                    absTick += readVlq()
                    if (pos >= chunkEnd) break
                    var status = bytes[pos].toInt() and 0xFF
                    if (status < 0x80) {
                        status = runningStatus
                    } else {
                        pos++
                        if (status < 0xF0) runningStatus = status
                    }

                    when {
                        status == 0xFF -> {
                            // Meta event
                            if (pos >= chunkEnd) break
                            val metaType = bytes[pos++].toInt() and 0xFF
                            val metaLen = readVlq().toInt().coerceAtLeast(0)
                            if (metaType == 0x51 && metaLen == 3 && pos + 3 <= chunkEnd) {
                                val us = ((bytes[pos].toInt() and 0xFF) shl 16) or
                                    ((bytes[pos + 1].toInt() and 0xFF) shl 8) or
                                    (bytes[pos + 2].toInt() and 0xFF)
                                if (us > 0) tempoUsecPerQuarter = us.toLong()
                            }
                            pos = min(chunkEnd, pos + metaLen)
                        }
                        status == 0xF0 || status == 0xF7 -> {
                            val sysexLen = readVlq().toInt().coerceAtLeast(0)
                            pos = min(chunkEnd, pos + sysexLen)
                        }
                        (status and 0xF0) == 0x90 -> {
                            if (pos + 2 > chunkEnd) break
                            val key = bytes[pos++].toInt() and 0x7F
                            val vel = bytes[pos++].toInt() and 0x7F
                            val ch = status and 0x0F
                            val mapKey = (ch shl 8) or key
                            if (vel > 0) {
                                openNotes[mapKey]?.let { prev ->
                                    prev.endTickAbs = max(prev.startTickAbs + 1, absTick)
                                    finishedNotes.add(prev)
                                }
                                openNotes[mapKey] = RawNote(absTick, absTick + ppqn / 4, ch, key, vel)
                            } else {
                                openNotes.remove(mapKey)?.let { prev ->
                                    prev.endTickAbs = max(prev.startTickAbs + 1, absTick)
                                    finishedNotes.add(prev)
                                }
                            }
                        }
                        (status and 0xF0) == 0x80 -> {
                            if (pos + 2 > chunkEnd) break
                            val key = bytes[pos++].toInt() and 0x7F
                            pos++ // release velocity
                            val ch = status and 0x0F
                            val mapKey = (ch shl 8) or key
                            openNotes.remove(mapKey)?.let { prev ->
                                prev.endTickAbs = max(prev.startTickAbs + 1, absTick)
                                finishedNotes.add(prev)
                            }
                        }
                        (status and 0xF0) == 0xC0 || (status and 0xF0) == 0xD0 -> {
                            pos = min(chunkEnd, pos + 1)
                        }
                        else -> {
                            pos = min(chunkEnd, pos + 2)
                        }
                    }
                }
                openNotes.values.forEach { finishedNotes.add(it) }
                pos = chunkEnd
            }

            val bpm = (60_000_000.0 / tempoUsecPerQuarter.toDouble()).toFloat().coerceIn(40f, 300f)
            val ticksPer32nd = ppqn.toDouble() / 8.0
            val drumCount = finishedNotes.count { it.channel == 9 }
            val mostlyDrums = drumCount > (finishedNotes.size / 2)

            val seqNotes = mutableListOf<SequenceNote>()
            var maxTick32 = 31

            for (raw in finishedNotes) {
                val exact32 = raw.startTickAbs.toDouble() / ticksPer32nd
                val qTick = exact32.roundToInt().coerceIn(0, NativeEngine.MAX_TICKS - 1)
                if (qTick > maxTick32) maxTick32 = qTick

                // Convert residual timing into FL-style 16th-step shift (-0.50 .. +0.75)
                val shift16 = ((exact32 - qTick.toDouble()) * 0.5).toFloat().coerceIn(-0.50f, 0.75f)
                val durTicks = ((raw.endTickAbs - raw.startTickAbs).toDouble() / ticksPer32nd)
                    .roundToInt()
                    .coerceIn(1, NativeEngine.MAX_TICKS)
                val velNorm = (raw.velocity.toFloat() / 127f).coerceIn(0.10f, 1.0f)

                val (padIdx, pitchOff) = if (raw.channel == 9) {
                    mapGmDrumToPad(raw.key) to 0
                } else {
                    targetMelodicPad.coerceIn(0, NativeEngine.NUM_PADS - 1) to (raw.key - 60).coerceIn(-24, 24)
                }

                seqNotes.add(
                    SequenceNote(
                        padIndex = padIdx,
                        tick = qTick,
                        velocity = velNorm,
                        shift = if (abs(shift16) < 0.04f) 0f else shift16,
                        durationTicks = durTicks,
                        pitchOffset = pitchOff
                    )
                )
            }

            // Pick nearest supported bar length: 16 (1 bar), 32 (2 bars), 64 (4 bars), 128 (8 bars)
            val neededSteps = (maxTick32 / 2) + 1
            val lengthSteps = when {
                neededSteps <= 16 -> 16
                neededSteps <= 32 -> 32
                neededSteps <= 64 -> 64
                else -> 128
            }

            Result.success(
                ParsedMidiPattern(
                    fileName = fileName,
                    detectedBpm = bpm,
                    suggestedLengthSteps = lengthSteps,
                    notes = seqNotes.take(512),
                    trackCount = numTracks,
                    isDrumPattern = mostlyDrums
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseStream(stream: InputStream, fileName: String, targetMelodicPad: Int = 0): Result<ParsedMidiPattern> {
        return try {
            parse(stream.readBytes(), fileName, targetMelodicPad)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mapGmDrumToPad(key: Int): Int {
        return when (key) {
            35, 36 -> 0 // Kick
            38, 40 -> 1 // Snare
            42, 44 -> 2 // Closed Hat
            46 -> 3     // Open Hat
            39 -> 4     // Clap
            37 -> 5     // Rim
            41, 43 -> 6 // Low Tom
            45, 47 -> 7 // Mid Tom
            48, 50 -> 8 // High Tom
            49, 57 -> 9 // Crash
            51, 59 -> 10 // Ride
            56 -> 11    // Cowbell
            else -> key % 16
        }
    }

    /**
     * Synthesizes a retro 8-bit chiptune / drum preview PCM buffer for instant MIDI auditioning
     * inside the Koala-style Media Browser preview player!
     */
    fun synthesizeMidiPreview(parsed: ParsedMidiPattern, sampleRate: Int = 48000): DecodedAudio {
        val bpm = parsed.detectedBpm.coerceIn(40f, 300f)
        val totalBeats = (parsed.suggestedLengthSteps.toFloat() * 0.25f).coerceIn(2f, 32f)
        val totalSec = ((totalBeats * 60f) / bpm).coerceIn(1f, 30f)
        val totalFrames = (totalSec * sampleRate).toInt().coerceAtLeast(sampleRate)
        val stereo = FloatArray(totalFrames * 2)
        val secPerTick32 = 60.0 / (bpm.toDouble() * 8.0)

        for (note in parsed.notes) {
            val startFrame = ((note.tick.toDouble() + note.shift * 2.0) * secPerTick32 * sampleRate)
                .roundToInt()
                .coerceIn(0, totalFrames - 1)
            val durFrames = (note.durationTicks.toDouble() * secPerTick32 * sampleRate)
                .roundToInt()
                .coerceIn((sampleRate * 0.05).toInt(), totalFrames - startFrame)

            val isDrum = parsed.isDrumPattern && note.pitchOffset == 0
            val vel = note.velocity * 0.45f
            if (isDrum) {
                val pMod = note.padIndex % 4
                for (i in 0 until durFrames) {
                    val idx = startFrame + i
                    if (idx >= totalFrames) break
                    val t = i.toFloat() / sampleRate.toFloat()
                    val sig = when (pMod) {
                        0 -> sin(2.0 * PI * (45.0 + 140.0 * exp(-t * 25.0)) * t).toFloat() * exp(-t * 7f)
                        1 -> (((i * 2654435761L ushr 16) and 0xFF) / 128f - 1f) * exp(-t * 14f) * 0.7f +
                            sin(2.0 * PI * 190.0 * t).toFloat() * exp(-t * 22f) * 0.5f
                        2 -> (((i * 1664525L ushr 16) and 0xFF) / 128f - 1f) * exp(-t * 55f)
                        else -> sin(2.0 * PI * (330.0 + pMod * 110.0) * t).toFloat() * exp(-t * 9f)
                    } * vel
                    stereo[idx * 2] = (stereo[idx * 2] + sig).coerceIn(-0.98f, 0.98f)
                    stereo[idx * 2 + 1] = (stereo[idx * 2 + 1] + sig).coerceIn(-0.98f, 0.98f)
                }
            } else {
                val midiNote = (60 + note.pitchOffset).coerceIn(24, 108)
                val freq = 440.0 * 2.0.pow((midiNote - 69) / 12.0)
                for (i in 0 until durFrames) {
                    val idx = startFrame + i
                    if (idx >= totalFrames) break
                    val t = i.toFloat() / sampleRate.toFloat()
                    val env = min(1f, i / (sampleRate * 0.005f)) * exp(-t * 3.5f)
                    val sq = if (sin(2.0 * PI * freq * t) >= 0.0) 1f else -1f
                    val sig = sq * env * vel * 0.5f
                    stereo[idx * 2] = (stereo[idx * 2] + sig).coerceIn(-0.98f, 0.98f)
                    stereo[idx * 2 + 1] = (stereo[idx * 2 + 1] + sig).coerceIn(-0.98f, 0.98f)
                }
            }
        }

        val peaks = FloatArray(48) { idx ->
            val chunk = max(1, totalFrames / 48)
            var m = 0f
            val s = idx * chunk
            val e = min(totalFrames, s + chunk)
            for (f in s until e) {
                val a = abs(stereo[f * 2])
                if (a > m) m = a
            }
            m.coerceIn(0.05f, 1.0f)
        }

        val direct = ByteBuffer.allocateDirect(totalFrames * 2 * 4).order(ByteOrder.nativeOrder())
        direct.asFloatBuffer().apply {
            put(stereo)
            flip()
        }

        return DecodedAudio(
            name = parsed.fileName,
            directBuffer = direct,
            frames = totalFrames,
            sampleRate = sampleRate,
            durationSec = totalFrames.toFloat() / sampleRate.toFloat(),
            waveform = peaks
        )
    }
}
