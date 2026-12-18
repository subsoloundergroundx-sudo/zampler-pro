package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioRecorder
import com.example.audio.AudioTrackSynthesizer
import com.example.audio.NativeAudioEngine
import com.example.model.BusState
import com.example.model.NavigationTab
import com.example.model.PadBank
import com.example.model.PadState
import com.example.model.PerformPreset
import com.example.model.SettingsTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.pow

class SamplerViewModel : ViewModel() {

    private val recorder = AudioRecorder()
    private val fallbackSynth = AudioTrackSynthesizer()

    // Active Navigation Tab
    private val _currentTab = MutableStateFlow(NavigationTab.SAMPLE)
    val currentTab: StateFlow<NavigationTab> = _currentTab.asStateFlow()

    // Selected Bank (A, B, C, D)
    private val _selectedBank = MutableStateFlow(PadBank.BANK_A)
    val selectedBank: StateFlow<PadBank> = _selectedBank.asStateFlow()

    // Selected Pad (0..63)
    private val _selectedPadId = MutableStateFlow(0)
    val selectedPadId: StateFlow<Int> = _selectedPadId.asStateFlow()

    // 64 Pads State
    private val _pads = MutableStateFlow(createInitialPads())
    val pads: StateFlow<List<PadState>> = _pads.asStateFlow()

    // 4 Mixer Buses
    private val _buses = MutableStateFlow(createInitialBuses())
    val buses: StateFlow<List<BusState>> = _buses.asStateFlow()

    // Transport state
    private val _bpm = MutableStateFlow(128.0f)
    val bpm: StateFlow<Float> = _bpm.asStateFlow()

    private val _swing = MutableStateFlow(0.0f)
    val swing: StateFlow<Float> = _swing.asStateFlow()

    private val _beatsPerBar = MutableStateFlow(4)
    val beatsPerBar: StateFlow<Int> = _beatsPerBar.asStateFlow()

    private val _quantize = MutableStateFlow(true)
    val quantize: StateFlow<Boolean> = _quantize.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    // Sequencer Grid: 16 steps x 64 pads
    private val _seqGrid = MutableStateFlow(Array(16) { BooleanArray(64) })
    val seqGrid: StateFlow<Array<BooleanArray>> = _seqGrid.asStateFlow()

    private val _currentSeqStep = MutableStateFlow(0)
    val currentSeqStep: StateFlow<Int> = _currentSeqStep.asStateFlow()

    // Real-time Peak meters
    private val _busPeaks = MutableStateFlow(FloatArray(4))
    val busPeaks: StateFlow<FloatArray> = _busPeaks.asStateFlow()

    private val _masterPeakL = MutableStateFlow(0.0f)
    val masterPeakL: StateFlow<Float> = _masterPeakL.asStateFlow()

    private val _masterPeakR = MutableStateFlow(0.0f)
    val masterPeakR: StateFlow<Float> = _masterPeakR.asStateFlow()

    // Perform FX
    private val _performPreset = MutableStateFlow(PerformPreset.VANILLA)
    val performPreset: StateFlow<PerformPreset> = _performPreset.asStateFlow()

    private val _fxCrush = MutableStateFlow(0.0f)
    val fxCrush: StateFlow<Float> = _fxCrush.asStateFlow()

    private val _fxFilter = MutableStateFlow(0.0f)
    val fxFilter: StateFlow<Float> = _fxFilter.asStateFlow()

    private val _fxDelay = MutableStateFlow(0.0f)
    val fxDelay: StateFlow<Float> = _fxDelay.asStateFlow()

    private val _fxReverb = MutableStateFlow(0.0f)
    val fxReverb: StateFlow<Float> = _fxReverb.asStateFlow()

    private val _fxStutter = MutableStateFlow(0.0f)
    val fxStutter: StateFlow<Float> = _fxStutter.asStateFlow()

    // Settings & Dialogs
    private val _showSettingsDialog = MutableStateFlow(false)
    val showSettingsDialog: StateFlow<Boolean> = _showSettingsDialog.asStateFlow()

    private val _activeSettingsTab = MutableStateFlow(SettingsTab.GENERAL)
    val activeSettingsTab: StateFlow<SettingsTab> = _activeSettingsTab.asStateFlow()

    private val _showDpcDialog = MutableStateFlow<Int?>(null)
    val showDpcDialog: StateFlow<Int?> = _showDpcDialog.asStateFlow()

    // Tap tempo history
    private val tapTimes = mutableListOf<Long>()

    init {
        // Initialize Audio Engine
        if (NativeAudioEngine.isAvailable) {
            NativeAudioEngine.initEngine()
            NativeAudioEngine.startEngine()
            NativeAudioEngine.setTempo(_bpm.value)
        } else {
            fallbackSynth.start()
        }

        // Start UI meter and sequencer poll coroutine
        viewModelScope.launch(Dispatchers.Default) {
            while (isActive) {
                if (NativeAudioEngine.isAvailable) {
                    val p0 = NativeAudioEngine.getBusPeak(0)
                    val p1 = NativeAudioEngine.getBusPeak(1)
                    val p2 = NativeAudioEngine.getBusPeak(2)
                    val p3 = NativeAudioEngine.getBusPeak(3)
                    _busPeaks.value = floatArrayOf(p0, p1, p2, p3)
                    _masterPeakL.value = NativeAudioEngine.getMasterPeakL()
                    _masterPeakR.value = NativeAudioEngine.getMasterPeakR()
                    _currentSeqStep.value = NativeAudioEngine.getCurrentStep()
                }
                delay(30) // ~33 fps meter refresh
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (NativeAudioEngine.isAvailable) {
            NativeAudioEngine.stopEngine()
        }
        fallbackSynth.stop()
    }

    // Tab Navigation
    fun setTab(tab: NavigationTab) {
        _currentTab.value = tab
    }

    fun selectBank(bank: PadBank) {
        _selectedBank.value = bank
        val firstPadInBank = bank.index * 16
        if (_selectedPadId.value / 16 != bank.index) {
            _selectedPadId.value = firstPadInBank
        }
    }

    fun selectPad(padId: Int) {
        _selectedPadId.value = padId
    }

    // Pad Trigger & Audio Interaction
    fun triggerPad(padId: Int, velocity: Float = 0.9f) {
        _selectedPadId.value = padId

        // Visual flash
        _pads.update { list ->
            list.map { if (it.id == padId) it.copy(isPlaying = true) else it }
        }

        val pad = _pads.value.getOrNull(padId) ?: return
        val pitchRatio = (2.0f).pow(pad.pitchSemi / 12.0f)

        if (NativeAudioEngine.isAvailable) {
            NativeAudioEngine.triggerPad(padId, velocity, pitchRatio)
        } else {
            fallbackSynth.trigger(padId, velocity)
        }

        viewModelScope.launch {
            delay(150)
            _pads.update { list ->
                list.map { if (it.id == padId) it.copy(isPlaying = false) else it }
            }
        }
    }

    fun stopPad(padId: Int) {
        if (NativeAudioEngine.isAvailable) {
            NativeAudioEngine.stopPad(padId)
        }
    }

    fun setPadCrop(padId: Int, startNorm: Float, endNorm: Float) {
        _pads.update { list ->
            list.map {
                if (it.id == padId) it.copy(cropStart = startNorm, cropEnd = endNorm) else it
            }
        }
        if (NativeAudioEngine.isAvailable) {
            NativeAudioEngine.setPadCrop(padId, startNorm, endNorm)
        }
    }

    fun togglePadLoop(padId: Int) {
        _pads.update { list ->
            list.map {
                if (it.id == padId) {
                    val nextLoop = !it.isLoop
                    if (NativeAudioEngine.isAvailable) NativeAudioEngine.setPadLoop(padId, nextLoop)
                    it.copy(isLoop = nextLoop)
                } else it
            }
        }
    }

    fun togglePadOneShot(padId: Int) {
        _pads.update { list ->
            list.map {
                if (it.id == padId) {
                    val nextOneShot = !it.isOneShot
                    if (NativeAudioEngine.isAvailable) NativeAudioEngine.setPadOneShot(padId, nextOneShot)
                    it.copy(isOneShot = nextOneShot)
                } else it
            }
        }
    }

    fun togglePadReverse(padId: Int) {
        _pads.update { list ->
            list.map {
                if (it.id == padId) {
                    val nextReverse = !it.isReverse
                    if (NativeAudioEngine.isAvailable) NativeAudioEngine.setPadReverse(padId, nextReverse)
                    it.copy(isReverse = nextReverse)
                } else it
            }
        }
    }

    fun setPadPitch(padId: Int, semitones: Float) {
        _pads.update { list ->
            list.map {
                if (it.id == padId) {
                    val pitchRatio = (2.0f).pow(semitones / 12.0f)
                    if (NativeAudioEngine.isAvailable) NativeAudioEngine.setPadPitch(padId, pitchRatio)
                    it.copy(pitchSemi = semitones)
                } else it
            }
        }
    }

    fun setPadVolume(padId: Int, volume: Float) {
        _pads.update { list ->
            list.map {
                if (it.id == padId) {
                    if (NativeAudioEngine.isAvailable) NativeAudioEngine.setPadVolume(padId, volume)
                    it.copy(volume = volume)
                } else it
            }
        }
    }

    fun setPadPan(padId: Int, pan: Float) {
        _pads.update { list ->
            list.map {
                if (it.id == padId) {
                    if (NativeAudioEngine.isAvailable) NativeAudioEngine.setPadPan(padId, pan)
                    it.copy(pan = pan)
                } else it
            }
        }
    }

    fun setPadBus(padId: Int, busId: Int) {
        _pads.update { list ->
            list.map {
                if (it.id == padId) {
                    if (NativeAudioEngine.isAvailable) NativeAudioEngine.setPadBus(padId, busId)
                    it.copy(busId = busId)
                } else it
            }
        }
    }

    // Mic Recording into Pad (Dispatched on IO)
    fun recordSampleIntoPad(padId: Int) {
        if (_isRecording.value) {
            recorder.stopRecording()
            _isRecording.value = false
            return
        }

        _isRecording.value = true
        viewModelScope.launch(Dispatchers.IO) {
            recorder.recordSample(maxSeconds = 4) { capturedAudio ->
                _isRecording.value = false
                if (capturedAudio.isNotEmpty()) {
                    if (NativeAudioEngine.isAvailable) {
                        NativeAudioEngine.loadPadSample(padId, capturedAudio, capturedAudio.size, 44100)
                    }
                    // Generate waveform points for UI visualization
                    val wavePoints = generateWaveformPoints(capturedAudio, 64)
                    _pads.update { list ->
                        list.map {
                            if (it.id == padId) it.copy(
                                name = "REC #${padId + 1}",
                                waveformPoints = wavePoints,
                                cropStart = 0f,
                                cropEnd = 1f
                            ) else it
                        }
                    }
                }
            }
        }
    }

    // Transport Controls
    fun togglePlay() {
        val nextPlaying = !_isPlaying.value
        _isPlaying.value = nextPlaying
        if (NativeAudioEngine.isAvailable) {
            NativeAudioEngine.setSeqPlaying(nextPlaying)
        }
    }

    fun setBpm(newBpm: Float) {
        val clamped = newBpm.coerceIn(40.0f, 240.0f)
        _bpm.value = clamped
        if (NativeAudioEngine.isAvailable) {
            NativeAudioEngine.setTempo(clamped)
        }
    }

    fun tapTempo() {
        val now = System.currentTimeMillis()
        tapTimes.add(now)
        if (tapTimes.size > 4) tapTimes.removeAt(0)
        if (tapTimes.size >= 2) {
            val intervals = mutableListOf<Long>()
            for (i in 1 until tapTimes.size) {
                intervals.add(tapTimes[i] - tapTimes[i - 1])
            }
            val avgInterval = intervals.average()
            if (avgInterval in 200.0..2000.0) {
                val computedBpm = (60000.0 / avgInterval).toFloat()
                setBpm(computedBpm)
            }
        }
    }

    fun setSwing(value: Float) {
        _swing.value = value
        if (NativeAudioEngine.isAvailable) {
            NativeAudioEngine.setSwing(value)
        }
    }

    fun toggleQuantize() {
        _quantize.value = !_quantize.value
    }

    // Step Sequencer Matrix
    fun toggleSeqStep(step: Int, padId: Int) {
        val grid = _seqGrid.value
        val newState = !grid[step][padId]
        grid[step][padId] = newState
        _seqGrid.value = grid.copyOf()

        if (NativeAudioEngine.isAvailable) {
            NativeAudioEngine.setSeqStep(step, padId, newState, 0.85f)
        }
    }

    fun clearSequence() {
        val grid = Array(16) { BooleanArray(64) }
        _seqGrid.value = grid
        if (NativeAudioEngine.isAvailable) {
            NativeAudioEngine.clearSequence()
        }
    }

    // Mixer Bus Controls
    fun setBusVolume(busId: Int, volume: Float) {
        _buses.update { list ->
            list.map {
                if (it.id == busId) {
                    if (NativeAudioEngine.isAvailable) NativeAudioEngine.setBusVolume(busId, volume)
                    it.copy(volume = volume)
                } else it
            }
        }
    }

    fun setBusPan(busId: Int, pan: Float) {
        _buses.update { list ->
            list.map {
                if (it.id == busId) {
                    if (NativeAudioEngine.isAvailable) NativeAudioEngine.setBusPan(busId, pan)
                    it.copy(pan = pan)
                } else it
            }
        }
    }

    fun toggleBusMute(busId: Int) {
        _buses.update { list ->
            list.map {
                if (it.id == busId) {
                    val nextMute = !it.isMuted
                    if (NativeAudioEngine.isAvailable) NativeAudioEngine.setBusMute(busId, nextMute)
                    it.copy(isMuted = nextMute)
                } else it
            }
        }
    }

    fun toggleBusSolo(busId: Int) {
        _buses.update { list ->
            list.map {
                if (it.id == busId) {
                    val nextSolo = !it.isSoloed
                    if (NativeAudioEngine.isAvailable) NativeAudioEngine.setBusSolo(busId, nextSolo)
                    it.copy(isSoloed = nextSolo)
                } else it
            }
        }
    }

    fun setBusDpc(busId: Int, inGainDb: Float, threshDb: Float, outGainDb: Float, enabled: Boolean) {
        val inLinear = (10.0f).pow(inGainDb / 20.0f)
        val threshLinear = (10.0f).pow(threshDb / 20.0f)
        val outLinear = (10.0f).pow(outGainDb / 20.0f)

        _buses.update { list ->
            list.map {
                if (it.id == busId) {
                    if (NativeAudioEngine.isAvailable) {
                        NativeAudioEngine.setBusDpc(busId, inLinear, threshLinear, outLinear, enabled)
                    }
                    it.copy(
                        dpcEnabled = enabled,
                        dpcInputGainDb = inGainDb,
                        dpcThresholdDb = threshDb,
                        dpcOutputGainDb = outGainDb
                    )
                } else it
            }
        }
    }

    fun setBusFilter(busId: Int, type: Int, cutoff: Float, resonance: Float) {
        _buses.update { list ->
            list.map {
                if (it.id == busId) {
                    if (NativeAudioEngine.isAvailable) {
                        NativeAudioEngine.setBusFilter(busId, type, cutoff, resonance)
                    }
                    it.copy(filterType = type, filterCutoff = cutoff, filterResonance = resonance)
                } else it
            }
        }
    }

    // Perform FX
    fun setPerformPreset(preset: PerformPreset) {
        _performPreset.value = preset
    }

    fun setPerformFxParam(fxIndex: Int, amount: Float) {
        when (fxIndex) {
            0 -> _fxCrush.value = amount
            1 -> _fxFilter.value = amount
            2 -> _fxDelay.value = amount
            3 -> _fxReverb.value = amount
            4 -> _fxStutter.value = amount
        }
        if (NativeAudioEngine.isAvailable) {
            val processedParam = when (fxIndex) {
                1 -> 20000.0f * (1.0f - amount * 0.95f) // LP filter cutoff
                else -> amount
            }
            NativeAudioEngine.setPerformFx(fxIndex, processedParam)
        }
    }

    // Settings Dialog
    fun openSettings(tab: SettingsTab = SettingsTab.GENERAL) {
        _activeSettingsTab.value = tab
        _showSettingsDialog.value = true
    }

    fun closeSettings() {
        _showSettingsDialog.value = false
    }

    fun openDpcDialog(busId: Int) {
        _showDpcDialog.value = busId
    }

    fun closeDpcDialog() {
        _showDpcDialog.value = null
    }

    private fun generateWaveformPoints(audioData: FloatArray, pointCount: Int): List<Float> {
        if (audioData.isEmpty()) return emptyList()
        val step = maxOf(1, audioData.size / pointCount)
        val points = mutableListOf<Float>()
        for (i in 0 until pointCount) {
            val start = i * step
            val end = minOf(start + step, audioData.size)
            var peak = 0.05f
            for (j in start until end) {
                val abs = kotlin.math.abs(audioData[j])
                if (abs > peak) peak = abs
            }
            points.add(peak.coerceIn(0.05f, 1.0f))
        }
        return points
    }

    private fun createInitialPads(): List<PadState> {
        val list = mutableListOf<PadState>()
        val defaultNames = listOf(
            // Bank A: Square [□] - Drums
            "8BIT KICK", "CHIP SNARE", "CLOSED HAT", "OPEN HAT",
            "8BIT CLAP", "RIMSHOT", "CHIP TOM 1", "CHIP TOM 2",
            "NOISE CRASH", "COWBELL", "GLITCH ZAP", "NOISE SWEEP",
            "SUB KICK", "SHAKER", "CLICK", "DRUM FILL",

            // Bank B: Circle [○] - Bass
            "SAW BASS C", "SAW BASS D", "SAW BASS E", "SAW BASS F",
            "SQUARE BASS", "SUB BASS C", "SUB BASS G", "PULSE BASS",
            "FM PLUCK C", "FM PLUCK G", "8BIT REESE", "ACID BASS",
            "SLAP BASS", "WARP SUB", "DRIVE BASS", "CHIP GLIDE",

            // Bank C: Cross [✕] - Chords / Leads
            "CHIP LEAD C", "CHIP LEAD E", "CHIP LEAD G", "CHIP LEAD B",
            "RETRO ARP C", "RETRO ARP F", "RETRO ARP G", "COIN CHIME",
            "POWERUP ARP", "OCTAVE LEAD", "SQUARE CHORD", "GAME OVER",
            "MAGIC SPELL", "TELEPORT", "LASER BLAST", "VICTORY FAN",

            // Bank D: Triangle [Δ] - FX / Percussion
            "CYBER LASER", "WARP ZAP", "EXPLOSION", "VOICE CHIP",
            "ALERT SIREN", "COIN PICKUP", "EXTRA LIFE", "BIT JUMP",
            "CYBER TOM", "GLITCH HIT", "TAPE STOP", "WHITE NOISE",
            "ALIEN CHATTER", "RADIO STATIC", "ROBOT BEEP", "MOD DROP"
        )

        for (i in 0 until 64) {
            val bankIdx = i / 16
            val localIdx = i % 16
            val dummyWave = List(64) { idx ->
                val x = idx.toFloat() / 64f
                val env = kotlin.math.exp(-x * 4f)
                (kotlin.math.sin(x * 20.0f) * env * 0.8f).coerceIn(-1.0f, 1.0f)
            }
            list.add(
                PadState(
                    id = i,
                    bankIndex = bankIdx,
                    localIndex = localIdx,
                    name = defaultNames.getOrElse(i) { "PAD #${i + 1}" },
                    busId = bankIdx,
                    waveformPoints = dummyWave
                )
            )
        }
        return list
    }

    private fun createInitialBuses(): List<BusState> {
        return listOf(
            BusState(0, "BUS A", "□", PadBank.BANK_A.baseColor),
            BusState(1, "BUS B", "○", PadBank.BANK_B.baseColor),
            BusState(2, "BUS C", "✕", PadBank.BANK_C.baseColor),
            BusState(3, "BUS D", "Δ", PadBank.BANK_D.baseColor)
        )
    }
}
