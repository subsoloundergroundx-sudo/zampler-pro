package com.example.project

import android.content.Context
import android.util.Log
import com.example.NativeEngine
import com.example.PadMode
import com.example.audio.AudioDecoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object ProjectManager {
    private const val TAG = "ProjectManager"
    private const val PROJECT_FILE_NAME = "project.json"

    private var autoSaveJob: Job? = null

    data class ProjectEntryInfo(
        val id: String,
        val name: String,
        val updatedAt: Long,
        val bpm: Float,
        val dir: File
    )

    fun getDefaultProjectDir(context: Context): File {
        val dir = File(context.filesDir, "projects/current_project")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getNamedProjectDir(context: Context, projectId: String): File {
        val safeId = projectId.replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifBlank { "project_slot" }
        val dir = File(context.filesDir, "projects/slots/$safeId")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun listNamedProjects(context: Context): List<ProjectEntryInfo> {
        val slotsRoot = File(context.filesDir, "projects/slots")
        if (!slotsRoot.exists()) return emptyList()
        val entries = mutableListOf<ProjectEntryInfo>()
        slotsRoot.listFiles()?.filter { it.isDirectory }?.forEach { dir ->
            val pFile = File(dir, PROJECT_FILE_NAME)
            if (pFile.exists()) {
                try {
                    val root = JSONObject(pFile.readText())
                    val meta = root.optJSONObject("metadata")
                    entries.add(
                        ProjectEntryInfo(
                            id = dir.name,
                            name = meta?.optString("name", dir.name) ?: dir.name,
                            updatedAt = meta?.optLong("updatedAt", pFile.lastModified()) ?: pFile.lastModified(),
                            bpm = meta?.optDouble("bpm", 120.0)?.toFloat() ?: 120f,
                            dir = dir
                        )
                    )
                } catch (_: Exception) {
                    entries.add(
                        ProjectEntryInfo(
                            id = dir.name,
                            name = dir.name,
                            updatedAt = pFile.lastModified(),
                            bpm = 120f,
                            dir = dir
                        )
                    )
                }
            }
        }
        return entries.sortedByDescending { it.updatedAt }
    }

    fun deleteNamedProject(context: Context, projectId: String): Boolean {
        val safeId = projectId.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
        if (safeId.isBlank()) return false
        val dir = File(context.filesDir, "projects/slots/$safeId")
        return if (dir.exists()) dir.deleteRecursively() else false
    }

    fun hasSavedProject(context: Context): Boolean {
        val file = File(getDefaultProjectDir(context), PROJECT_FILE_NAME)
        return file.exists() && file.length() > 0
    }

    /**
     * Fast (< 1ms) check used on app reopen to keep light projects instant (Koala-style)
     * and show a loading overlay immediately only for heavy projects.
     */
    fun isHeavyProject(projectDir: File): Boolean {
        if (!projectDir.exists()) return false
        val files = projectDir.listFiles() ?: return false
        var totalAudioBytes = 0L
        var audioFileCount = 0
        for (f in files) {
            if (!f.isFile) continue
            val name = f.name
            if (name.endsWith(".wav", ignoreCase = true) || name.endsWith(".flac", ignoreCase = true)) {
                totalAudioBytes += f.length()
                audioFileCount++
            }
        }
        return totalAudioBytes >= 12L * 1024L * 1024L || audioFileCount >= 12
    }

    /**
     * Debounced auto-save: delays 2000ms after last edit before triggering save.
     */
    fun scheduleAutoSave(scope: CoroutineScope, onSave: suspend () -> Unit) {
        autoSaveJob?.cancel()
        autoSaveJob = scope.launch(Dispatchers.IO) {
            delay(2000L)
            try {
                onSave()
                Log.d(TAG, "Debounced auto-save executed successfully.")
            } catch (e: Exception) {
                Log.e(TAG, "Auto-save failed", e)
            }
        }
    }

    /**
     * Immediate flush of pending auto-save (e.g. on onStop / process pause).
     */
    suspend fun flushAutoSave(onSave: suspend () -> Unit) = withContext(Dispatchers.IO) {
        autoSaveJob?.cancel()
        autoSaveJob = null
        try {
            onSave()
            Log.d(TAG, "Flush auto-save executed on onStop.")
        } catch (e: Exception) {
            Log.e(TAG, "Flush auto-save failed", e)
        }
    }

    suspend fun saveProject(
        context: Context,
        projectDir: File,
        metadata: ProjectMetadata,
        pads: List<PadProjectConfig>,
        fxParams: Map<Int, Float>,
        patterns: Map<Int, List<Pair<Int, Float>>>,
        mixerChannels: List<MixerChannelConfig> = emptyList(),
        patternBank: List<PatternSlotConfig> = emptyList(),
        activePatternIndex: Int = 0,
        timelineTracks: List<TimelineTrackConfig> = emptyList(),
        timelineLanes: List<TimelineLaneConfig> = emptyList(),
        timelinePatternClips: List<TimelinePatternClip> = emptyList(),
        timelineAutomationClips: List<TimelineAutomationClip> = emptyList()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (!projectDir.exists()) {
                projectDir.mkdirs()
            }

            val root = JSONObject()

            // 1. Metadata
            val metaObj = JSONObject().apply {
                put("version", metadata.version)
                put("name", metadata.name)
                put("updatedAt", System.currentTimeMillis())
                put("bpm", metadata.bpm.toDouble())
                put("swing", metadata.swing.toDouble())
                put("patternLength", metadata.patternLength)
                put("masterVolume", metadata.masterVolume.toDouble())
            }
            root.put("metadata", metaObj)

            // 2. Pad Configs & Samples
            val padsArray = JSONArray()
            pads.forEach { pad ->
                val eqObj = JSONObject().apply {
                    put("enabled", pad.eq.enabled)
                    put("lowFreq", pad.eq.lowFreq.toDouble())
                    put("lowGainDb", pad.eq.lowGainDb.toDouble())
                    put("midFreq", pad.eq.midFreq.toDouble())
                    put("midGainDb", pad.eq.midGainDb.toDouble())
                    put("midQ", pad.eq.midQ.toDouble())
                    put("highFreq", pad.eq.highFreq.toDouble())
                    put("highGainDb", pad.eq.highGainDb.toDouble())
                }
                val padObj = JSONObject().apply {
                    put("padIndex", pad.padIndex)
                    put("name", pad.name)
                    put("isLoaded", pad.isLoaded)
                    put("isBuiltin", pad.isBuiltin)
                    put("sampleFileName", pad.sampleFileName)
                    put("mode", pad.mode.id)
                    put("pitchSemitones", pad.pitchSemitones.toDouble())
                    put("gain", pad.gain.toDouble())
                    put("pan", pad.pan.toDouble())
                    put("attackMs", pad.attackMs.toDouble())
                    put("releaseMs", pad.releaseMs.toDouble())
                    put("chokeGroup", pad.chokeGroup)
                    put("startFrame", pad.startFrame)
                    put("endFrame", pad.endFrame)
                    put("durationSec", pad.durationSec.toDouble())
                    put("mixerChannel", pad.mixerChannel)
                    put("stretchEnabled", pad.stretchEnabled)
                    put("stretchBeats", pad.stretchBeats.toDouble())
                    put("midiKeyboardMode", pad.midiKeyboardMode)
                    put("rootNote", pad.rootNote)
                    put("scale", pad.scale)
                    put("eq", eqObj)
                    put("isSynfonex", pad.isSynfonex)
                    put("synfonexPresetId", pad.synfonexPresetId)
                    if (pad.waveformPeaks.isNotEmpty()) {
                        put("waveformPeaks", JSONArray().apply {
                            pad.waveformPeaks.forEach { pk -> put(pk.toDouble()) }
                        })
                    }
                }
                padsArray.put(padObj)

                // Export sample buffer to WAV in project folder if loaded
                if (pad.isLoaded && NativeEngine.isPadLoaded(pad.padIndex)) {
                    val sampleFile = File(projectDir, "pad_${pad.padIndex}.wav")
                    NativeEngine.savePadToWav(pad.padIndex, sampleFile.absolutePath)
                }
            }
            root.put("pads", padsArray)

            // 2b. 10-Channel Mixer & 10 Plugin Slots
            val mixerArray = JSONArray()
            mixerChannels.forEach { ch ->
                val slotsArray = JSONArray()
                ch.slots.forEach { slot ->
                    if (slot.pluginType != 0) {
                        val paramsArray = JSONArray().apply {
                            slot.params.forEach { p -> put(p.toDouble()) }
                        }
                        slotsArray.put(JSONObject().apply {
                            put("slotIndex", slot.slotIndex)
                            put("pluginType", slot.pluginType)
                            put("bypassed", slot.bypassed)
                            put("params", paramsArray)
                        })
                    }
                }
                mixerArray.put(JSONObject().apply {
                    put("channelIndex", ch.channelIndex)
                    put("volume", ch.volume.toDouble())
                    put("pan", ch.pan.toDouble())
                    put("panY", ch.panY.toDouble())
                    put("panZ", ch.panZ.toDouble())
                    put("mute", ch.mute)
                    put("solo", ch.solo)
                    put("slots", slotsArray)
                })
            }
            root.put("mixerChannels", mixerArray)

            // 3. Effects Rack Parameters
            val fxObj = JSONObject()
            fxParams.forEach { (id, value) ->
                fxObj.put(id.toString(), value.toDouble())
            }
            root.put("fx", fxObj)

            // 4. Sequencer Patterns
            val patternsArray = JSONArray()
            patterns.forEach { (padIndex, steps) ->
                val trackObj = JSONObject().apply {
                    put("padIndex", padIndex)
                    val stepsArray = JSONArray()
                    steps.forEach { (step, vel) ->
                        val stepObj = JSONObject().apply {
                            put("step", step)
                            put("velocity", vel.toDouble())
                        }
                        stepsArray.put(stepObj)
                    }
                    put("steps", stepsArray)
                }
                patternsArray.put(trackObj)
            }
            root.put("patterns", patternsArray)

            // 4b. Multi-Pattern Bank ("Casinha" up to 24 Pattern Slots, 128 steps / 256 ticks)
            root.put("activePatternIndex", activePatternIndex)
            val bankArray = JSONArray()
            patternBank.forEach { slot ->
                val notesArray = JSONArray()
                slot.notes.forEach { n ->
                    notesArray.put(JSONObject().apply {
                        put("padIndex", n.padIndex)
                        put("tick", n.tick)
                        put("velocity", n.velocity.toDouble())
                        put("shift", n.shift.toDouble())
                        put("durationTicks", n.durationTicks)
                        put("pitchOffset", n.pitchOffset)
                    })
                }
                bankArray.put(JSONObject().apply {
                    put("index", slot.index)
                    put("lengthSteps", slot.lengthSteps)
                    put("notes", notesArray)
                })
            }
            root.put("patternBank", bankArray)

            // 5. Timeline Audio Tracks + WAV Clips
            val timelineArray = JSONArray()
            timelineTracks.forEach { track ->
                val wavName = track.fileName.ifEmpty { "timeline_${track.trackIndex}.wav" }
                if (track.isLoaded && NativeEngine.isTimelineTrackLoaded(track.trackIndex)) {
                    val clipFile = File(projectDir, wavName)
                    NativeEngine.saveTimelineClipToWav(track.trackIndex, clipFile.absolutePath)
                }
                val peaksArr = JSONArray().apply {
                    track.waveformPeaks.forEach { p -> put(p.toDouble()) }
                }
                timelineArray.put(JSONObject().apply {
                    put("trackIndex", track.trackIndex)
                    put("name", track.name)
                    put("fileName", wavName)
                    put("detectedBpm", track.detectedBpm.toDouble())
                    put("bpmConfidence", track.bpmConfidence.toDouble())
                    put("sourceBpm", track.sourceBpm.toDouble())
                    put("startBeat", track.startBeat.toDouble())
                    put("gain", track.gain.toDouble())
                    put("mute", track.mute)
                    put("stretchEnabled", track.stretchEnabled)
                    put("isLoaded", track.isLoaded)
                    put("durationSec", track.durationSec.toDouble())
                    put("laneIndex", track.laneIndex)
                    put("trimStartNorm", track.trimStartNorm.toDouble())
                    put("trimEndNorm", track.trimEndNorm.toDouble())
                    put("lengthBeats", track.lengthBeats.toDouble())
                    put("loopClip", track.loopClip)
                    put("pitchSemitones", track.pitchSemitones.toDouble())
                    put("pan", track.pan.toDouble())
                    put("solo", track.solo)
                    put("unrouted", track.unrouted)
                    put("bypassMasterFx", track.bypassMasterFx)
                    put("mixerTrack", track.mixerTrack)
                    put("sampleId", track.sampleId)
                    put("waveformPeaks", peaksArr)
                })
            }
            root.put("timelineTracks", timelineArray)

            // 5b. FL Timeline Named Lanes & Pattern Arrangement Clips
            val lanesArray = JSONArray()
            timelineLanes.forEach { lane ->
                lanesArray.put(JSONObject().apply {
                    put("laneIndex", lane.laneIndex)
                    put("name", lane.name)
                    put("mute", lane.mute)
                    put("solo", lane.solo)
                    put("colorIndex", lane.colorIndex)
                })
            }
            root.put("timelineLanes", lanesArray)

            val patClipsArray = JSONArray()
            timelinePatternClips.forEach { pc ->
                patClipsArray.put(JSONObject().apply {
                    put("clipId", pc.clipId)
                    put("laneIndex", pc.laneIndex)
                    put("patternIndex", pc.patternIndex)
                    put("startBeat", pc.startBeat.toDouble())
                    put("lengthBeats", pc.lengthBeats.toDouble())
                    put("mute", pc.mute)
                    put("customName", pc.customName)
                })
            }
            root.put("timelinePatternClips", patClipsArray)

            // 5c. FL Timeline Automation Clips
            val autoClipsArray = JSONArray()
            timelineAutomationClips.forEach { ac ->
                val ptsArr = JSONArray()
                ac.points.sortedBy { it.beatOffset }.forEach { pt ->
                    ptsArr.put(JSONObject().apply {
                        put("beatOffset", pt.beatOffset.toDouble())
                        put("valueNorm", pt.valueNorm.toDouble())
                    })
                }
                autoClipsArray.put(JSONObject().apply {
                    put("clipId", ac.clipId)
                    put("name", ac.name)
                    put("laneIndex", ac.laneIndex)
                    put("startBeat", ac.startBeat.toDouble())
                    put("lengthBeats", ac.lengthBeats.toDouble())
                    put("targetType", ac.targetType.nativeId)
                    put("targetId", ac.targetId)
                    put("targetSubId", ac.targetSubId)
                    put("targetParamId", ac.targetParamId)
                    put("minValue", ac.minValue.toDouble())
                    put("maxValue", ac.maxValue.toDouble())
                    put("mute", ac.mute)
                    put("colorHex", ac.colorHex)
                    if (ac.patternIndex != null) put("patternIndex", ac.patternIndex)
                    else put("patternIndex", JSONObject.NULL)
                    put("points", ptsArr)
                })
            }
            root.put("timelineAutomationClips", autoClipsArray)

            // Write compact project.json for fast Koala-style save/reopen I/O
            val projectFile = File(projectDir, PROJECT_FILE_NAME)
            projectFile.writeText(root.toString())

            Log.i(TAG, "Project saved to ${projectFile.absolutePath}")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save project", e)
            Result.failure(e)
        }
    }

    suspend fun loadProject(
        context: Context,
        projectDir: File,
        targetSampleRate: Int,
        onProgress: (Float, String) -> Unit,
        onMetadataReady: ((ProjectData) -> Unit)? = null
    ): Result<ProjectData> = withContext(Dispatchers.IO) {
        try {
            val tStart = android.os.SystemClock.elapsedRealtime()
            val projectFile = File(projectDir, PROJECT_FILE_NAME)
            if (!projectFile.exists()) {
                return@withContext Result.failure(Exception("Project file not found at ${projectFile.absolutePath}"))
            }

            onProgress(0.05f, "Reading project configuration...")
            val jsonStr = projectFile.readText()
            val root = JSONObject(jsonStr)
            val tJson = android.os.SystemClock.elapsedRealtime()
            Log.d("StartupPerf", "project_json_parse_ms=${tJson - tStart} bytes=${jsonStr.length}")

            // 1. Metadata
            val metaObj = root.optJSONObject("metadata") ?: JSONObject()
            val metadata = ProjectMetadata(
                version = metaObj.optInt("version", 1),
                name = metaObj.optString("name", "Restored Project"),
                updatedAt = metaObj.optLong("updatedAt", System.currentTimeMillis()),
                bpm = metaObj.optDouble("bpm", 120.0).toFloat(),
                swing = metaObj.optDouble("swing", 0.0).toFloat(),
                patternLength = metaObj.optInt("patternLength", 16),
                masterVolume = metaObj.optDouble("masterVolume", 0.95).toFloat()
            )

            onProgress(0.15f, "Applying tempo & clock settings...")
            NativeEngine.setBpm(metadata.bpm)
            NativeEngine.setSwing(metadata.swing)
            NativeEngine.setPatternLength(metadata.patternLength)
            NativeEngine.setMasterGain(metadata.masterVolume)

            // 2. Effects Rack Parameters
            onProgress(0.22f, "Restoring 5-bus master DSP...")
            val fxParams = mutableMapOf<Int, Float>()
            val fxObj = root.optJSONObject("fx")
            if (fxObj != null) {
                val keys = fxObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val id = key.toIntOrNull()
                    if (id != null) {
                        val v = fxObj.optDouble(key, 0.0).toFloat()
                        fxParams[id] = v
                        NativeEngine.setParam(id, v)
                    }
                }
            }

            // 3. Sequencer Patterns (legacy + multi-pattern bank with shift/duration)
            onProgress(0.30f, "Restoring step patterns...")
            NativeEngine.clearPattern()
            val patterns = mutableMapOf<Int, List<Pair<Int, Float>>>()
            val patternsArray = root.optJSONArray("patterns")
            if (patternsArray != null) {
                for (p in 0 until patternsArray.length()) {
                    val trackObj = patternsArray.getJSONObject(p)
                    val padIdx = trackObj.getInt("padIndex")
                    val stepsList = mutableListOf<Pair<Int, Float>>()
                    val stepsArray = trackObj.optJSONArray("steps")
                    if (stepsArray != null) {
                        for (s in 0 until stepsArray.length()) {
                            val stepObj = stepsArray.getJSONObject(s)
                            val step = stepObj.getInt("step")
                            val vel = stepObj.optDouble("velocity", 1.0).toFloat()
                            stepsList.add(step to vel)
                            NativeEngine.setStep(padIdx, step, true, vel)
                        }
                    }
                    patterns[padIdx] = stepsList
                }
            }

            val activePatternIdx = root.optInt("activePatternIndex", 0).coerceIn(0, 23)
            val restoredBank = mutableListOf<PatternSlotConfig>()
            val bankArray = root.optJSONArray("patternBank")
            if (bankArray != null && bankArray.length() > 0) {
                for (i in 0 until bankArray.length()) {
                    val slotObj = bankArray.optJSONObject(i) ?: continue
                    val idx = slotObj.optInt("index", i).coerceIn(0, 23)
                    val lenSteps = slotObj.optInt("lengthSteps", 16).coerceIn(8, NativeEngine.MAX_STEPS)
                    val notesList = mutableListOf<SequenceNote>()
                    val notesArr = slotObj.optJSONArray("notes")
                    if (notesArr != null) {
                        for (n in 0 until notesArr.length()) {
                            val nObj = notesArr.optJSONObject(n) ?: continue
                            notesList.add(
                                SequenceNote(
                                    padIndex = nObj.optInt("padIndex", 0).coerceIn(0, NativeEngine.NUM_PADS - 1),
                                    tick = nObj.optInt("tick", 0).coerceIn(0, NativeEngine.MAX_TICKS - 1),
                                    velocity = nObj.optDouble("velocity", 0.95).toFloat().coerceIn(0.05f, 1.0f),
                                    shift = nObj.optDouble("shift", 0.0).toFloat().coerceIn(-0.50f, 0.75f),
                                    durationTicks = nObj.optInt("durationTicks", 2).coerceIn(1, NativeEngine.MAX_TICKS),
                                    pitchOffset = nObj.optInt("pitchOffset", 0).coerceIn(-24, 24)
                                )
                            )
                        }
                    }
                    restoredBank.add(PatternSlotConfig(index = idx, lengthSteps = lenSteps, notes = notesList))
                }
                val activeSlot = restoredBank.find { it.index == activePatternIdx } ?: restoredBank.firstOrNull()
                if (activeSlot != null) {
                    NativeEngine.applyPatternSnapshot(
                        lengthSteps = activeSlot.lengthSteps,
                        pads = activeSlot.notes.map { it.padIndex }.toIntArray(),
                        ticks = activeSlot.notes.map { it.tick }.toIntArray(),
                        velocities = activeSlot.notes.map { it.velocity }.toFloatArray(),
                        shifts = activeSlot.notes.map { it.shift }.toFloatArray(),
                        durationTicks = activeSlot.notes.map { it.durationTicks }.toIntArray(),
                        pitchOffsets = activeSlot.notes.map { it.pitchOffset.toFloat() }.toFloatArray()
                    )
                }
            }

            // 4. Pad Configs & Samples (Loaded one by one with progress)
            val padConfigs = mutableListOf<PadProjectConfig>()
            val padsArray = root.optJSONArray("pads")
            val totalPads = padsArray?.length() ?: NativeEngine.NUM_PADS

            for (i in 0 until totalPads) {
                val padProgress = 0.35f + 0.60f * (i.toFloat() / totalPads.toFloat())
                val padObj = padsArray?.optJSONObject(i)

                val padIdx = padObj?.optInt("padIndex", i) ?: i
                val padName = padObj?.optString("name", "PAD ${i + 1}") ?: "PAD ${i + 1}"
                val isLoaded = padObj?.optBoolean("isLoaded", false) ?: false
                val isBuiltin = padObj?.optBoolean("isBuiltin", i < 4) ?: (i < 4)
                val sampleFileName = padObj?.optString("sampleFileName", "pad_$padIdx.wav") ?: "pad_$padIdx.wav"
                val mode = PadMode.fromId(padObj?.optInt("mode", 0) ?: 0)
                val pitch = padObj?.optDouble("pitchSemitones", 0.0)?.toFloat() ?: 0.0f
                val gain = padObj?.optDouble("gain", 0.9)?.toFloat() ?: 0.9f
                val pan = padObj?.optDouble("pan", 0.0)?.toFloat() ?: 0.0f
                val attack = padObj?.optDouble("attackMs", 2.0)?.toFloat() ?: 2.0f
                val release = padObj?.optDouble("releaseMs", 50.0)?.toFloat() ?: 50.0f
                val choke = padObj?.optInt("chokeGroup", if (i in 2..3) 1 else -1) ?: -1
                val startFrame = padObj?.optInt("startFrame", 0) ?: 0
                val endFrame = padObj?.optInt("endFrame", 0) ?: 0
                val durationSec = padObj?.optDouble("durationSec", 1.0)?.toFloat() ?: 1.0f
                val mixerChannel = padObj?.optInt("mixerChannel", -1) ?: -1
                val stretchEnabled = padObj?.optBoolean("stretchEnabled", false) ?: false
                val stretchBeats = padObj?.optDouble("stretchBeats", 16.0)?.toFloat() ?: 16.0f
                val midiKeyboardMode = padObj?.optBoolean("midiKeyboardMode", false) ?: false
                val rootNote = padObj?.optString("rootNote", "C") ?: "C"
                val scale = padObj?.optString("scale", "PENTATONIC_MINOR") ?: "PENTATONIC_MINOR"
                val isSynfonex = padObj?.optBoolean("isSynfonex", false) ?: false
                val synfonexPresetId = padObj?.optInt("synfonexPresetId", 0) ?: 0
                if (isSynfonex) {
                    NativeEngine.setSynfonexEnabled(i, true)
                    NativeEngine.loadSynfonexPreset(i, synfonexPresetId)
                } else {
                    NativeEngine.setSynfonexEnabled(i, false)
                }
                val eqObj = padObj?.optJSONObject("eq")
                val eqConfig = PadEqConfig(
                    enabled = eqObj?.optBoolean("enabled", true) ?: true,
                    lowFreq = eqObj?.optDouble("lowFreq", 100.0)?.toFloat() ?: 100f,
                    lowGainDb = eqObj?.optDouble("lowGainDb", 0.0)?.toFloat() ?: 0f,
                    midFreq = eqObj?.optDouble("midFreq", 1000.0)?.toFloat() ?: 1000f,
                    midGainDb = eqObj?.optDouble("midGainDb", 0.0)?.toFloat() ?: 0f,
                    midQ = eqObj?.optDouble("midQ", 1.4)?.toFloat() ?: 1.4f,
                    highFreq = eqObj?.optDouble("highFreq", 6500.0)?.toFloat() ?: 6500f,
                    highGainDb = eqObj?.optDouble("highGainDb", 0.0)?.toFloat() ?: 0f
                )

                val padPeaksList = mutableListOf<Float>()
                val padPeaksArr = padObj?.optJSONArray("waveformPeaks")
                if (padPeaksArr != null) {
                    for (pkIdx in 0 until padPeaksArr.length()) {
                        padPeaksList.add(padPeaksArr.optDouble(pkIdx, 0.1).toFloat())
                    }
                }

                if (isLoaded || i % 16 == 0 || i == totalPads - 1) {
                    onProgress(padProgress, "Loading pad ${i + 1}/$totalPads: $padName...")
                }

                if (isLoaded) {
                    val sampleFile = File(projectDir, sampleFileName.ifEmpty { "pad_$padIdx.wav" })
                    if (sampleFile.exists()) {
                        val decodeResult = AudioDecoder.decodeAudioFile(sampleFile, targetSampleRate)
                        decodeResult.onSuccess { decoded ->
                            NativeEngine.loadSample(
                                padIndex = padIdx,
                                byteBuffer = decoded.directBuffer,
                                frames = decoded.frames,
                                sampleRate = decoded.sampleRate
                            )
                            if (padPeaksList.isEmpty()) {
                                val step = (decoded.waveform.size / 48).coerceAtLeast(1)
                                for (k in 0 until decoded.waveform.size step step) {
                                    if (padPeaksList.size >= 48) break
                                    padPeaksList.add(decoded.waveform[k])
                                }
                            }
                        }
                    } else {
                        NativeEngine.clearPad(padIdx)
                    }
                } else {
                    NativeEngine.clearPad(padIdx)
                }

                // Apply pad parameters
                NativeEngine.setPadMode(padIdx, mode)
                NativeEngine.setPadPitch(padIdx, pitch)
                NativeEngine.setPadGain(padIdx, gain)
                NativeEngine.setPadPan(padIdx, pan)
                NativeEngine.setPadAttack(padIdx, attack)
                NativeEngine.setPadRelease(padIdx, release)
                NativeEngine.setPadChoke(padIdx, choke)
                NativeEngine.setPadMixerChannel(padIdx, mixerChannel)
                NativeEngine.setPadStretchEnabled(padIdx, stretchEnabled)
                NativeEngine.setPadStretchBeats(padIdx, stretchBeats)
                NativeEngine.setPadEqEnabled(padIdx, eqConfig.enabled)
                NativeEngine.setPadEqLow(padIdx, eqConfig.lowFreq, eqConfig.lowGainDb)
                NativeEngine.setPadEqMid(padIdx, eqConfig.midFreq, eqConfig.midGainDb, eqConfig.midQ)
                NativeEngine.setPadEqHigh(padIdx, eqConfig.highFreq, eqConfig.highGainDb)
                if (endFrame > startFrame) {
                    NativeEngine.setPadBounds(padIdx, startFrame, endFrame)
                }

                padConfigs.add(
                    PadProjectConfig(
                        padIndex = padIdx,
                        name = padName,
                        isLoaded = isLoaded,
                        isBuiltin = isBuiltin,
                        sampleFileName = sampleFileName,
                        mode = mode,
                        pitchSemitones = pitch,
                        gain = gain,
                        pan = pan,
                        attackMs = attack,
                        releaseMs = release,
                        chokeGroup = choke,
                        startFrame = startFrame,
                        endFrame = endFrame,
                        durationSec = durationSec,
                        mixerChannel = mixerChannel,
                        stretchEnabled = stretchEnabled,
                        stretchBeats = stretchBeats,
                        midiKeyboardMode = midiKeyboardMode,
                        rootNote = rootNote,
                        scale = scale,
                        eq = eqConfig,
                        isSynfonex = isSynfonex,
                        synfonexPresetId = synfonexPresetId,
                        waveformPeaks = padPeaksList
                    )
                )
            }
            val tPads = android.os.SystemClock.elapsedRealtime()
            Log.d("StartupPerf", "pads_load_ms=${tPads - tJson} loaded_count=${padConfigs.count { it.isLoaded }}")
            onMetadataReady?.invoke(
                ProjectData(
                    metadata = metadata,
                    pads = padConfigs.toList(),
                    fxParams = fxParams,
                    patterns = patterns,
                    mixerChannels = emptyList(),
                    patternBank = restoredBank,
                    activePatternIndex = activePatternIdx
                )
            )

            // 5. Restore 10-Channel Mixer + MAIN Master Bus (Bus 10) & 10 Plugin Slots each
            // Only push clear commands for slots that are actually populated to avoid queue saturation on reopen.
            for (ch in 0 until NativeEngine.TOTAL_MIXER_BUSES) {
                NativeEngine.setMixerChannelVolume(ch, if (ch == NativeEngine.MASTER_BUS_CHANNEL) 0.95f else 0.85f)
                NativeEngine.setMixerChannelPan(ch, 0.0f)
                NativeEngine.setMixerChannelMute(ch, false)
                NativeEngine.setMixerChannelSolo(ch, false)
                for (sl in 0 until NativeEngine.NUM_MIXER_SLOTS) {
                    if (NativeEngine.getMixerSlotPlugin(ch, sl) != 0) {
                        NativeEngine.setMixerSlotPlugin(ch, sl, 0)
                        NativeEngine.setMixerSlotBypass(ch, sl, false)
                    }
                }
            }
            val restoredChannels = mutableListOf<MixerChannelConfig>()
            val mixerArray = root.optJSONArray("mixerChannels")
            if (mixerArray != null) {
                for (c in 0 until mixerArray.length()) {
                    val chObj = mixerArray.optJSONObject(c) ?: continue
                    val chIdx = chObj.optInt("channelIndex", c)
                    if (chIdx !in 0 until NativeEngine.TOTAL_MIXER_BUSES) continue
                    val defaultVol = if (chIdx == NativeEngine.MASTER_BUS_CHANNEL) 0.95 else 0.85
                    val vol = chObj.optDouble("volume", defaultVol).toFloat()
                    val pan = chObj.optDouble("pan", 0.0).toFloat()
                    val panY = chObj.optDouble("panY", 0.0).toFloat().coerceIn(-1f, 1f)
                    val panZ = chObj.optDouble("panZ", 0.0).toFloat().coerceIn(-1f, 1f)
                    val mute = chObj.optBoolean("mute", false)
                    val solo = chObj.optBoolean("solo", false)
                    if (chIdx != NativeEngine.MASTER_BUS_CHANNEL) {
                        NativeEngine.setMixerChannelVolume(chIdx, vol)
                        NativeEngine.setMixerChannelSpatialPan(chIdx, pan, panY, panZ)
                        NativeEngine.setMixerChannelMute(chIdx, mute)
                        NativeEngine.setMixerChannelSolo(chIdx, solo)
                    }

                    val slotConfigs = mutableListOf<MixerSlotConfig>()
                    val slotsArr = chObj.optJSONArray("slots")
                    if (slotsArr != null) {
                        for (s in 0 until slotsArr.length()) {
                            val sObj = slotsArr.optJSONObject(s) ?: continue
                            val sIdx = sObj.optInt("slotIndex", s)
                            val pType = sObj.optInt("pluginType", 0)
                            val bypassed = sObj.optBoolean("bypassed", false)
                            val pArr = sObj.optJSONArray("params")
                            val pList = mutableListOf<Float>()
                            NativeEngine.setMixerSlotPlugin(chIdx, sIdx, pType)
                            NativeEngine.setMixerSlotBypass(chIdx, sIdx, bypassed)
                            if (pArr != null) {
                                for (k in 0 until minOf(24, pArr.length())) {
                                    val pv = pArr.optDouble(k, 0.5).toFloat()
                                    pList.add(pv)
                                    NativeEngine.setMixerSlotParam(chIdx, sIdx, k, pv)
                                }
                            }
                            while (pList.size < 6) pList.add(0.5f)
                            slotConfigs.add(MixerSlotConfig(sIdx, pType, bypassed, pList))
                        }
                    }
                    restoredChannels.add(MixerChannelConfig(chIdx, vol, pan, mute, solo, slotConfigs, panY, panZ))
                }
            }

            // 6. Restore Timeline Audio Tracks & Clips
            for (t in 0 until NativeEngine.MAX_TIMELINE_TRACKS) {
                NativeEngine.clearTimelineClip(t)
            }
            val restoredTimeline = mutableListOf<TimelineTrackConfig>()
            val timelineArray = root.optJSONArray("timelineTracks")
            if (timelineArray != null) {
                for (i in 0 until timelineArray.length()) {
                    val tObj = timelineArray.optJSONObject(i) ?: continue
                    val idx = tObj.optInt("trackIndex", i).coerceIn(0, NativeEngine.MAX_TIMELINE_TRACKS - 1)
                    val name = tObj.optString("name", "TRACK ${idx + 1}")
                    val fileName = tObj.optString("fileName", "timeline_$idx.wav")
                    val detectedBpm = tObj.optDouble("detectedBpm", 120.0).toFloat().coerceIn(40f, 240f)
                    val bpmConfidence = tObj.optDouble("bpmConfidence", 0.0).toFloat().coerceIn(0f, 1f)
                    val sourceBpm = tObj.optDouble("sourceBpm", detectedBpm.toDouble()).toFloat().coerceIn(40f, 240f)
                    val startBeat = tObj.optDouble("startBeat", 0.0).toFloat().coerceIn(0f, 1024f)
                    val gain = tObj.optDouble("gain", 0.90).toFloat().coerceIn(0f, 1.5f)
                    val mute = tObj.optBoolean("mute", false)
                    val stretchEnabled = tObj.optBoolean("stretchEnabled", true)
                    val wasLoaded = tObj.optBoolean("isLoaded", false)
                    var durationSec = tObj.optDouble("durationSec", 0.0).toFloat()
                    val laneIndex = tObj.optInt("laneIndex", idx).coerceIn(0, NativeEngine.MAX_TIMELINE_TRACKS - 1)
                    val trimStartNorm = tObj.optDouble("trimStartNorm", 0.0).toFloat().coerceIn(0f, 0.98f)
                    val trimEndNorm = tObj.optDouble("trimEndNorm", 1.0).toFloat().coerceIn(trimStartNorm + 0.01f, 1.0f)
                    val lengthBeats = tObj.optDouble("lengthBeats", 0.0).toFloat().coerceIn(0f, 512f)
                    val loopClip = tObj.optBoolean("loopClip", false)
                    val pitchSemitones = tObj.optDouble("pitchSemitones", 0.0).toFloat().coerceIn(-24f, 24f)
                    val pan = tObj.optDouble("pan", 0.0).toFloat().coerceIn(-1f, 1f)
                    val solo = tObj.optBoolean("solo", false)
                    val unrouted = tObj.optBoolean("unrouted", false)
                    val bypassMasterFx = tObj.optBoolean("bypassMasterFx", false)
                    val mixerTrack = tObj.optInt("mixerTrack", 0).coerceIn(0, NativeEngine.NUM_MIXER_CHANNELS)
                    val peaksList = mutableListOf<Float>()
                    val peaksArr = tObj.optJSONArray("waveformPeaks")
                    if (peaksArr != null) {
                        for (k in 0 until peaksArr.length()) {
                            peaksList.add(peaksArr.optDouble(k, 0.2).toFloat())
                        }
                    }

                    var loadedNow = false
                    if (wasLoaded) {
                        val clipFile = File(projectDir, fileName.ifEmpty { "timeline_$idx.wav" })
                        if (clipFile.exists()) {
                            val decodeRes = AudioDecoder.decodeAudioFile(clipFile, targetSampleRate)
                            decodeRes.onSuccess { decoded ->
                                NativeEngine.loadTimelineClip(idx, decoded.directBuffer, decoded.frames, decoded.sampleRate)
                                durationSec = decoded.frames.toFloat() / decoded.sampleRate.toFloat()
                                if (peaksList.isEmpty()) {
                                    peaksList.addAll(decoded.waveform.toList())
                                }
                                loadedNow = true
                            }
                        }
                    }

                    NativeEngine.setTimelineTrackParam(idx, NativeEngine.TIMELINE_PARAM_START_BEAT, startBeat)
                    NativeEngine.setTimelineTrackParam(idx, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, sourceBpm)
                    NativeEngine.setTimelineTrackParam(idx, NativeEngine.TIMELINE_PARAM_GAIN, gain)
                    NativeEngine.setTimelineTrackParam(idx, NativeEngine.TIMELINE_PARAM_MUTE, if (mute) 1f else 0f)
                    NativeEngine.setTimelineTrackParam(idx, NativeEngine.TIMELINE_PARAM_STRETCH, if (stretchEnabled) 1f else 0f)
                    NativeEngine.setTimelineTrackParam(idx, NativeEngine.TIMELINE_PARAM_TRIM_START, trimStartNorm)
                    NativeEngine.setTimelineTrackParam(idx, NativeEngine.TIMELINE_PARAM_TRIM_END, trimEndNorm)
                    NativeEngine.setTimelineTrackParam(idx, NativeEngine.TIMELINE_PARAM_LENGTH_BEATS, lengthBeats)
                    NativeEngine.setTimelineTrackParam(idx, NativeEngine.TIMELINE_PARAM_LOOP, if (loopClip) 1f else 0f)
                    NativeEngine.setTimelineTrackParam(idx, NativeEngine.TIMELINE_PARAM_PITCH, pitchSemitones)
                    NativeEngine.setTimelineTrackParam(idx, NativeEngine.TIMELINE_PARAM_PAN, pan)
                    NativeEngine.setTimelineTrackParam(idx, NativeEngine.TIMELINE_PARAM_SOLO, if (solo) 1f else 0f)
                    NativeEngine.setTimelineTrackParam(idx, NativeEngine.TIMELINE_PARAM_BYPASS_MASTER_FX, if (bypassMasterFx) 1f else 0f)
                    NativeEngine.setTimelineTrackParam(idx, NativeEngine.TIMELINE_PARAM_MIXER_CH, (mixerTrack - 1).toFloat())

                    restoredTimeline.add(
                        TimelineTrackConfig(
                            trackIndex = idx,
                            name = name,
                            fileName = fileName,
                            detectedBpm = detectedBpm,
                            bpmConfidence = bpmConfidence,
                            sourceBpm = sourceBpm,
                            startBeat = startBeat,
                            gain = gain,
                            mute = mute,
                            stretchEnabled = stretchEnabled,
                            isLoaded = loadedNow || (wasLoaded && !NativeEngine.isAvailable),
                            durationSec = durationSec,
                            laneIndex = laneIndex,
                            trimStartNorm = trimStartNorm,
                            trimEndNorm = trimEndNorm,
                            lengthBeats = lengthBeats,
                            loopClip = loopClip,
                            pitchSemitones = pitchSemitones,
                            pan = pan,
                            solo = solo,
                            unrouted = unrouted,
                            bypassMasterFx = bypassMasterFx,
                            mixerTrack = mixerTrack,
                            sampleId = tObj.optString("sampleId", ""),
                            waveformPeaks = peaksList
                        )
                    )
                }
            }

            // 6b. Restore FL Timeline Lanes & Pattern Arrangement Clips
            val restoredLanes = mutableListOf<TimelineLaneConfig>()
            val lanesArr = root.optJSONArray("timelineLanes")
            if (lanesArr != null && lanesArr.length() > 0) {
                for (i in 0 until lanesArr.length()) {
                    val lObj = lanesArr.optJSONObject(i) ?: continue
                    val li = lObj.optInt("laneIndex", i).coerceIn(0, 7)
                    restoredLanes.add(
                        TimelineLaneConfig(
                            laneIndex = li,
                            name = lObj.optString("name", "Track ${li + 1}"),
                            mute = lObj.optBoolean("mute", false),
                            solo = lObj.optBoolean("solo", false),
                            colorIndex = lObj.optInt("colorIndex", li % 8)
                        )
                    )
                }
            }

            val restoredPatClips = mutableListOf<TimelinePatternClip>()
            val patClipsArr = root.optJSONArray("timelinePatternClips")
            if (patClipsArr != null) {
                for (i in 0 until patClipsArr.length()) {
                    val pcObj = patClipsArr.optJSONObject(i) ?: continue
                    restoredPatClips.add(
                        TimelinePatternClip(
                            clipId = pcObj.optString("clipId", "pc_$i"),
                            laneIndex = pcObj.optInt("laneIndex", 0).coerceIn(0, 7),
                            patternIndex = pcObj.optInt("patternIndex", 0).coerceIn(0, 23),
                            startBeat = pcObj.optDouble("startBeat", 0.0).toFloat().coerceAtLeast(0f),
                            lengthBeats = pcObj.optDouble("lengthBeats", 4.0).toFloat().coerceIn(0.25f, 512f),
                            mute = pcObj.optBoolean("mute", false),
                            customName = pcObj.optString("customName", "")
                        )
                    )
                }
            }

            // 6c. Restore FL Timeline Automation Clips
            val restoredAutoClips = mutableListOf<TimelineAutomationClip>()
            val autoClipsArr = root.optJSONArray("timelineAutomationClips")
            if (autoClipsArr != null) {
                for (i in 0 until autoClipsArr.length()) {
                    val acObj = autoClipsArr.optJSONObject(i) ?: continue
                    val lenBeats = acObj.optDouble("lengthBeats", 4.0).toFloat().coerceIn(0.25f, 512f)
                    val ptsList = mutableListOf<AutomationPoint>()
                    val ptsArr = acObj.optJSONArray("points")
                    if (ptsArr != null) {
                        for (p in 0 until ptsArr.length()) {
                            val ptObj = ptsArr.optJSONObject(p) ?: continue
                            ptsList.add(
                                AutomationPoint(
                                    beatOffset = ptObj.optDouble("beatOffset", 0.0).toFloat().coerceIn(0f, lenBeats),
                                    valueNorm = ptObj.optDouble("valueNorm", 0.5).toFloat().coerceIn(0f, 1f)
                                )
                            )
                        }
                    }
                    if (ptsList.isEmpty()) {
                        ptsList.add(AutomationPoint(0f, 0.5f))
                        ptsList.add(AutomationPoint(lenBeats, 0.5f))
                    }
                    restoredAutoClips.add(
                        TimelineAutomationClip(
                            clipId = acObj.optString("clipId", "auto_$i"),
                            name = acObj.optString("name", "AUTO ${i + 1}"),
                            laneIndex = acObj.optInt("laneIndex", 0).coerceIn(0, 7),
                            startBeat = acObj.optDouble("startBeat", 0.0).toFloat().coerceAtLeast(0f),
                            lengthBeats = lenBeats,
                            targetType = AutomationTargetType.fromNativeId(acObj.optInt("targetType", 0)),
                            targetId = acObj.optInt("targetId", 0),
                            targetSubId = acObj.optInt("targetSubId", 0),
                            targetParamId = acObj.optInt("targetParamId", 0),
                            minValue = acObj.optDouble("minValue", 0.0).toFloat(),
                            maxValue = acObj.optDouble("maxValue", 1.0).toFloat(),
                            points = ptsList.sortedBy { it.beatOffset },
                            mute = acObj.optBoolean("mute", false),
                            colorHex = acObj.optLong("colorHex", 0xFFFFB300L),
                            patternIndex = if (acObj.has("patternIndex") && !acObj.isNull("patternIndex")) {
                                val rawPatIdx = acObj.optInt("patternIndex", -1)
                                if (rawPatIdx in 0..23) rawPatIdx else null
                            } else {
                                null
                            }
                        )
                    )
                }
            }

            val tDone = android.os.SystemClock.elapsedRealtime()
            Log.d("StartupPerf", "project_total_load_ms=${tDone - tStart} timeline_tracks=${restoredTimeline.count { it.isLoaded }}")
            onProgress(1.0f, "Project successfully restored!")
            Result.success(
                ProjectData(
                    metadata = metadata,
                    pads = padConfigs,
                    fxParams = fxParams,
                    patterns = patterns,
                    mixerChannels = restoredChannels,
                    patternBank = restoredBank,
                    activePatternIndex = activePatternIdx,
                    timelineTracks = restoredTimeline,
                    timelineLanes = restoredLanes,
                    timelinePatternClips = restoredPatClips,
                    timelineAutomationClips = restoredAutoClips
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load project", e)
            Result.failure(e)
        }
    }

    /**
     * Kit export = zip of folder (using java.util.zip) to OutputStream (for SAF/URI export).
     */
    suspend fun exportKitZip(projectDir: File, outputStream: java.io.OutputStream): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (!projectDir.exists()) {
                return@withContext Result.failure(Exception("Project directory does not exist: ${projectDir.absolutePath}"))
            }

            ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
                val files = projectDir.listFiles() ?: emptyArray()
                for (file in files) {
                    if (file.isFile) {
                        val entry = ZipEntry(file.name)
                        zos.putNextEntry(entry)
                        FileInputStream(file).use { fis ->
                            fis.copyTo(zos)
                        }
                        zos.closeEntry()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stream kit ZIP export", e)
            Result.failure(e)
        }
    }

    /**
     * Kit export = zip of folder to local File.
     */
    suspend fun exportKitZip(projectDir: File, targetZipFile: File): Result<File> = withContext(Dispatchers.IO) {
        if (targetZipFile.exists()) {
            targetZipFile.delete()
        }
        targetZipFile.parentFile?.mkdirs()
        FileOutputStream(targetZipFile).use { fos ->
            val res = exportKitZip(projectDir, fos)
            if (res.isFailure) return@withContext Result.failure(res.exceptionOrNull()!!)
        }
        Log.i(TAG, "Kit exported to ZIP: ${targetZipFile.absolutePath} (${targetZipFile.length()} bytes)")
        Result.success(targetZipFile)
    }

    /**
     * Kit import = unzip stream into target project folder (with Zip-Slip protection).
     */
    suspend fun importKitZip(inputStream: java.io.InputStream, destProjectDir: File): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (destProjectDir.exists()) {
                destProjectDir.deleteRecursively()
            }
            destProjectDir.mkdirs()

            ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                val buffer = ByteArray(4096)
                while (entry != null) {
                    // Prevent Zip Slip vulnerability
                    val targetFile = File(destProjectDir, entry.name)
                    if (!targetFile.canonicalPath.startsWith(destProjectDir.canonicalPath)) {
                        throw SecurityException("Zip entry is outside destination dir: ${entry.name}")
                    }

                    if (entry.isDirectory) {
                        targetFile.mkdirs()
                    } else {
                        targetFile.parentFile?.mkdirs()
                        FileOutputStream(targetFile).use { fos ->
                            var len: Int
                            while (zis.read(buffer).also { len = it } > 0) {
                                fos.write(buffer, 0, len)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            Log.i(TAG, "Kit imported successfully into ${destProjectDir.absolutePath}")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import kit ZIP stream", e)
            Result.failure(e)
        }
    }

    /**
     * Kit import = unzip archive file into target project folder.
     */
    suspend fun importKitZip(sourceZipFile: File, destProjectDir: File): Result<Unit> = withContext(Dispatchers.IO) {
        if (!sourceZipFile.exists()) {
            return@withContext Result.failure(Exception("ZIP file not found: ${sourceZipFile.absolutePath}"))
        }
        FileInputStream(sourceZipFile).use { fis ->
            importKitZip(fis, destProjectDir)
        }
    }

    /**
     * Scans assets/presets for effect preset JSON files.
     */
    suspend fun loadFxPresets(context: Context): List<FxPreset> = withContext(Dispatchers.IO) {
        val presets = mutableListOf<FxPreset>()
        try {
            val assetFiles = context.assets.list("presets") ?: emptyArray()
            for (fileName in assetFiles) {
                if (fileName.endsWith(".json")) {
                    try {
                        val jsonStr = context.assets.open("presets/$fileName").bufferedReader().use { it.readText() }
                        val root = JSONObject(jsonStr)
                        val name = root.optString("name", fileName.removeSuffix(".json").replace("_", " ").uppercase())
                        val category = root.optString("category", "PRESET")
                        val description = root.optString("description", "")
                        val paramsObj = root.optJSONObject("params")
                        val paramMap = mutableMapOf<String, Float>()
                        if (paramsObj != null) {
                            val keys = paramsObj.keys()
                            while (keys.hasNext()) {
                                val key = keys.next()
                                paramMap[key] = paramsObj.getDouble(key).toFloat()
                            }
                        }
                        presets.add(FxPreset(name, category, description, paramMap))
                    } catch (t: Throwable) {
                        Log.w(TAG, "Failed to parse preset file: $fileName", t)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to scan assets/presets", e)
        }

        // Add built-in defaults if assets are empty
        if (presets.isEmpty()) {
            presets.add(
                FxPreset(
                    name = "AMBIENT SPACE",
                    category = "ATMOSPHERE",
                    description = "Lush hall reverb with stereophonic feedback delay and soft lowpass warmth",
                    params = mapOf(
                        "reverb_bypass" to 0.0f,
                        "reverb_size" to 0.85f,
                        "reverb_damp" to 0.30f,
                        "reverb_wet" to 0.55f,
                        "delay_bypass" to 0.0f,
                        "delay_time" to 0.375f,
                        "delay_feedback" to 0.50f,
                        "delay_wet" to 0.40f,
                        "filter_bypass" to 0.0f,
                        "filter_cutoff" to 6500.0f,
                        "comp_bypass" to 0.0f
                    )
                )
            )
        }

        presets
    }
}
