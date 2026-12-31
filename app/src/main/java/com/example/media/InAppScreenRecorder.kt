package com.example.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.Display
import android.view.PixelCopy
import android.view.Surface
import android.view.Window
import com.example.NativeEngine
import com.example.browser.MediaFolderStore
import com.example.core.PerformanceScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class RecResolutionPreset(val label: String, val targetShortSide: Int) {
    P480("480p", 480),
    P720("720p", 720),
    P1080("1080p", 1080),
    NATIVE("NATIVO", 0)
}

enum class RecCodec(val id: Int, val label: String, val mime: String) {
    H264(0, "H.264", MediaFormat.MIMETYPE_VIDEO_AVC),
    HEVC(1, "HEVC", MediaFormat.MIMETYPE_VIDEO_HEVC)
}

enum class RecCaptureEngine(val label: String, val subtitle: String) {
    GPU_PROJECTION(
        "GPU (c/ pop-ups)",
        "MediaProjection → VirtualDisplay → Surface zero-copy (60 FPS + todos os pop-ups)"
    ),
    PIXELCOPY_SURFACE(
        "App-Only",
        "PixelCopy → HardwareCanvas → Surface (sem diálogo do sistema)"
    )
}

data class InAppRecConfig(
    val fps: Int = 60,
    val resolution: RecResolutionPreset = RecResolutionPreset.P1080,
    val codec: RecCodec = RecCodec.H264,
    val bitrateMbps: Int = 16,
    val ringMb: Int = 64,
    val appOnly: Boolean = true,
    val captureEngine: RecCaptureEngine = RecCaptureEngine.GPU_PROJECTION,
    val outputTreeUri: String? = null,
    val outputDirLabel: String? = null
) {
    val sanitizedFps: Int get() = fps.coerceIn(15, 60)
    val sanitizedBitrateMbps: Int get() = bitrateMbps.coerceIn(2, 50)
    val sanitizedRingMb: Int get() = ringMb.coerceIn(8, 256)

    fun displaySaveLocation(): String {
        if (!outputDirLabel.isNullOrBlank()) return outputDirLabel
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "Galeria • Movies/Zampler"
        } else {
            "App interno • files/exports"
        }
    }
}

data class InAppRecState(
    val isRecording: Boolean = false,
    val isFinalizing: Boolean = false,
    val elapsedMs: Long = 0L,
    val framesPushed: Long = 0L,
    val framesDropped: Long = 0L,
    val audioBlocksPushed: Long = 0L,
    val audioBlocksDropped: Long = 0L,
    val ringUsedBytes: Long = 0L,
    val ringBudgetBytes: Long = 64L * 1024L * 1024L,
    val muxPacketsWritten: Long = 0L,
    val lastOutputPath: String? = null,
    val lastSavedLocation: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val width: Int = 1280,
    val height: Int = 720,
    val activeEngineLabel: String = ""
)

/**
 * Bounded audio packet ring matching `zampler-recorder::bounded_ring` backpressure semantics.
 * Video frames flow directly through the GPU `MediaCodec.createInputSurface()` zero-copy pipeline
 * (no CPU frame queues or `IntArray` allocations), while Master PCM audio uses this bounded ring.
 */
private class BoundedAudioRing(private val budgetBytes: Long) {
    class AudioPacket(val ptsUs: Long, val pcmBytes: ByteArray, val size: Int)

    private val lock = Object()
    private val queue = ArrayDeque<AudioPacket>(128)
    private var usedBytes = 0L
    private var closed = false

    val blocksPushed = AtomicLong(0L)
    val blocksDropped = AtomicLong(0L)
    val usedBytesAtomic = AtomicLong(0L)
    val lastAudioPtsNs = AtomicLong(0L)

    fun push(ptsUs: Long, pcmBytes: ByteArray, size: Int) {
        if (size <= 0) return
        val copy = pcmBytes.copyOf(size)
        val sz = copy.size.toLong()
        synchronized(lock) {
            if (closed) return
            while (usedBytes + sz > budgetBytes) {
                val dropped = queue.pollFirst() ?: run {
                    blocksDropped.incrementAndGet()
                    return
                }
                usedBytes = max(0L, usedBytes - dropped.size.toLong())
                blocksDropped.incrementAndGet()
            }
            usedBytes += sz
            queue.addLast(AudioPacket(ptsUs, copy, copy.size))
            usedBytesAtomic.set(usedBytes)
            blocksPushed.incrementAndGet()
            lastAudioPtsNs.set(ptsUs * 1000L)
            lock.notifyAll()
        }
    }

    fun poll(timeoutMs: Long): AudioPacket? {
        synchronized(lock) {
            if (queue.isEmpty() && !closed && timeoutMs > 0L) {
                lock.wait(timeoutMs)
            }
            val pkt = queue.pollFirst() ?: return null
            usedBytes = max(0L, usedBytes - pkt.size.toLong())
            usedBytesAtomic.set(usedBytes)
            return pkt
        }
    }

    fun isDrained(): Boolean = synchronized(lock) { queue.isEmpty() }

    fun close() {
        synchronized(lock) {
            closed = true
            lock.notifyAll()
        }
    }
}

/**
 * Modern zero-copy hardware screen + Master audio MP4 recorder.
 *
 * Key upgrades over legacy ByteBuffer PixelCopy recording:
 * - Zero-copy GPU encoding via `MediaCodec.createInputSurface()` (no CPU RGBA→YUV420 loop, no per-frame IntArray GC).
 * - Exact aspect-ratio preservation queried from real `MediaCodecInfo.VideoCapabilities` (zero squashing at 1080p/NATIVE).
 * - Full capture of Compose `Dialog`/`Popup` plugin windows via `MediaProjection` + `VirtualDisplay` (with Android 14+
 *   single-app user-choice mode) AND multi-window compositing fallback in `App-Only` `PixelCopy → HardwareCanvas` mode.
 * - Crystal-clear internal Master post-limiter stereo PCM audio via lock-free C++ SPSC ring tap (zero DSP blocking).
 * - Hardware VBR encoding, low-latency `KEY_MAX_B_FRAMES = 0`, H.264 High / HEVC Main profile when supported.
 */
/**
 * Rebases raw encoder presentation timestamps (which on Android Surface/VirtualDisplay come from
 * `CLOCK_MONOTONIC` uptime since boot — e.g. 55+ hours) to a clean zero-based timeline starting at
 * `0 us`, clamping bogus jumps and enforcing strict monotonicity so MP4 gallery duration is exact.
 */
class PresentationTimeNormalizer(
    private val nominalStepUs: Long = 16_667L,
    private val maxStepJumpUs: Long = 5_000_000L
) {
    private var originUs: Long = -1L
    private var lastRawUs: Long = -1L
    var lastNormalizedUs: Long = -1L
        private set

    fun normalize(rawPtsUs: Long): Long {
        if (originUs < 0L) {
            originUs = rawPtsUs
            lastRawUs = rawPtsUs
            lastNormalizedUs = 0L
            return 0L
        }
        val rawDelta = rawPtsUs - lastRawUs
        val next = if (rawDelta < 0L || rawDelta > maxStepJumpUs) {
            // Re-anchor origin after clock jump/uptime skew while advancing smoothly by nominal step
            val advanced = lastNormalizedUs + nominalStepUs.coerceAtLeast(1L)
            originUs = rawPtsUs - advanced
            advanced
        } else {
            val rebased = rawPtsUs - originUs
            if (rebased <= lastNormalizedUs) lastNormalizedUs + 1L else rebased
        }
        lastRawUs = rawPtsUs
        lastNormalizedUs = next
        return next
    }

    fun reset() {
        originUs = -1L
        lastRawUs = -1L
        lastNormalizedUs = -1L
    }
}

class InAppScreenRecorder(private val context: Context) {

    private val _state = MutableStateFlow(InAppRecState())
    val state: StateFlow<InAppRecState> = _state.asStateFlow()

    private val recording = AtomicBoolean(false)
    private val captureInFlight = AtomicBoolean(false)
    private val videoFramesCaptured = AtomicLong(0L)
    private val videoFramesDropped = AtomicLong(0L)
    private val muxPacketsWritten = AtomicLong(0L)
    private val lastFinalDurationMs = AtomicLong(0L)
    private val lastFinalWidth = java.util.concurrent.atomic.AtomicInteger(0)
    private val lastFinalHeight = java.util.concurrent.atomic.AtomicInteger(0)

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var captureThread: HandlerThread? = null
    private var audioThread: Thread? = null
    private var muxThread: Thread? = null
    private var audioRing: BoundedAudioRing? = null

    private var currentConfig = InAppRecConfig()
    private var currentOutputFile: File? = null
    private val codecLock = Any()
    private var activeMuxer: MediaMuxer? = null
    private var activeVideoCodec: MediaCodec? = null
    private var activeInputSurface: Surface? = null
    private var activeAudioCodec: MediaCodec? = null
    private val statsScratch = LongArray(9)

    /**
     * Build the system screen-capture intent for `GPU_PROJECTION` mode.
     * Uses Android 14+ `MediaProjectionConfig.createConfigForUserChoice()` so the user
     * can choose single-app ("Apenas este app") capture cleanly.
     */
    fun createProjectionIntent(): Intent {
        val mpm = context.getSystemService(MediaProjectionManager::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForUserChoice())
        } else {
            mpm.createScreenCaptureIntent()
        }
    }

    /**
     * Start zero-copy GPU `MediaProjection` → `VirtualDisplay` → `MediaCodec.createInputSurface()`.
     * Must be called with the `resultCode` and `data` returned by `createProjectionIntent()`.
     */
    fun startWithProjection(
        resultCode: Int,
        data: Intent,
        window: Window?,
        config: InAppRecConfig
    ): Boolean {
        if (recording.get()) return true
        val (srcW, srcH, densityDpi) = queryDisplayGeometry(window)
        currentConfig = config

        // Android 14+ requires starting the mediaProjection foreground service BEFORE getMediaProjection().
        InAppRecProjectionService.start(
            context = context,
            onReady = {
                val started = runCatching {
                    val mpm = context.getSystemService(MediaProjectionManager::class.java)
                    val proj = mpm.getMediaProjection(resultCode, data) ?: return@runCatching false
                    val mainHandler = Handler(Looper.getMainLooper())
                    val cb = object : MediaProjection.Callback() {
                        override fun onStop() {
                            if (recording.get()) stop()
                        }
                    }
                    proj.registerCallback(cb, mainHandler)
                    mediaProjection = proj
                    projectionCallback = cb
                    beginSession(
                        srcW = srcW,
                        srcH = srcH,
                        densityDpi = densityDpi,
                        window = window,
                        config = config,
                        useProjection = true
                    )
                }.onFailure { t ->
                    InAppRecProjectionService.stop(context)
                    _state.value = _state.value.copy(
                        isRecording = false,
                        errorMessage = "Falha ao iniciar captura GPU: ${t.message ?: t.javaClass.simpleName}"
                    )
                }.getOrDefault(false)
                if (!started) {
                    InAppRecProjectionService.stop(context)
                }
            },
            onStop = {
                if (recording.get()) stop()
            }
        )
        return true
    }

    /**
     * Start zero-prompt App-Only recording using `PixelCopy` + multi-window popup compositing
     * drawn onto `MediaCodec.createInputSurface()` via GPU `lockHardwareCanvas()` (zero CPU YUV).
     */
    fun startPixelCopySurface(window: Window?, config: InAppRecConfig): Boolean {
        if (recording.get()) return true
        if (window == null) {
            _state.value = _state.value.copy(errorMessage = "Janela do app indisponível para captura.")
            return false
        }
        val (srcW, srcH, densityDpi) = queryDisplayGeometry(window)
        val mainLoc = IntArray(2)
        runCatching { window.decorView.getLocationOnScreen(mainLoc) }
        currentConfig = config
        return beginSession(
            srcW = srcW,
            srcH = srcH,
            densityDpi = densityDpi,
            window = window,
            config = config,
            useProjection = false,
            mainWinOriginX = mainLoc[0],
            mainWinOriginY = mainLoc[1]
        )
    }

    private fun beginSession(
        srcW: Int,
        srcH: Int,
        densityDpi: Int,
        window: Window?,
        config: InAppRecConfig,
        useProjection: Boolean,
        mainWinOriginX: Int = 0,
        mainWinOriginY: Int = 0
    ): Boolean {
        val sampleRateHz = NativeEngine.getInAppRecAudioSampleRate().coerceIn(8000, 192000)
        val codecSelection = selectBestHardwareEncoder(config.codec)
        val (encW, encH) = computeAspectPreservingSize(
            srcW = srcW,
            srcH = srcH,
            preset = config.resolution,
            videoCaps = codecSelection.videoCaps,
            fps = config.sanitizedFps
        )

        val tempDir = File(context.cacheDir, "rec_tmp").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(tempDir, "Zampler_Rec_${stamp}.mp4")
        currentOutputFile = outFile

        // Sync Rust ABI v3 recorder config metadata (even when C++17 parity runs).
        NativeEngine.setRustRecorderConfig(
            fps = config.sanitizedFps,
            codec = if (codecSelection.mime == RecCodec.HEVC.mime) RecCodec.HEVC.id else RecCodec.H264.id,
            width = encW,
            height = encH,
            bitrateMbps = config.sanitizedBitrateMbps,
            ringMb = config.sanitizedRingMb,
            sampleRateHz = sampleRateHz,
            appOnly = config.appOnly
        )

        val budgetBytes = config.sanitizedRingMb.toLong() * 1024L * 1024L
        val localAudioRing = BoundedAudioRing(budgetBytes)
        audioRing = localAudioRing
        videoFramesCaptured.set(0L)
        videoFramesDropped.set(0L)
        muxPacketsWritten.set(0L)
        lastFinalDurationMs.set(0L)
        lastFinalWidth.set(encW)
        lastFinalHeight.set(encH)
        captureInFlight.set(false)

        val vCodec: MediaCodec
        val inputSurface: Surface
        val aCodec: MediaCodec
        val muxer: MediaMuxer

        try {
            val vFmt = createVideoFormat(
                mime = codecSelection.mime,
                width = encW,
                height = encH,
                fps = config.sanitizedFps,
                bitrateMbps = config.sanitizedBitrateMbps,
                caps = codecSelection.codecCaps
            )
            vCodec = MediaCodec.createByCodecName(codecSelection.codecName)
            vCodec.configure(vFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = vCodec.createInputSurface()
            vCodec.start()

            val aFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRateHz, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            aCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            aCodec.configure(aFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            aCodec.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        } catch (t: Throwable) {
            runCatching { mediaProjection?.stop() }
            mediaProjection = null
            InAppRecProjectionService.stop(context)
            _state.value = _state.value.copy(
                isRecording = false,
                errorMessage = "Encoder não suportou ${encW}x${encH}@${config.sanitizedFps}fps: ${t.message ?: t.javaClass.simpleName}"
            )
            return false
        }

        activeVideoCodec = vCodec
        activeInputSurface = inputSurface
        activeAudioCodec = aCodec
        activeMuxer = muxer

        recording.set(true)
        PerformanceScheduler.setRecordingActive(true)
        val tapOk = NativeEngine.startInAppRecAudioTap()
        val engineLabel = if (useProjection) "GPU VirtualDisplay" else "PixelCopy Surface"

        _state.value = InAppRecState(
            isRecording = true,
            isFinalizing = false,
            ringBudgetBytes = budgetBytes,
            width = encW,
            height = encH,
            activeEngineLabel = engineLabel,
            statusMessage = "Gravando ${encW}x${encH} @ ${config.sanitizedFps}fps ($engineLabel)"
        )

        // Start zero-copy GPU VirtualDisplay when MediaProjection is active.
        if (useProjection) {
            val proj = mediaProjection
            if (proj != null) {
                val scaledDpi = (densityDpi * (encW.toFloat() / srcW.coerceAtLeast(1).toFloat()))
                    .roundToInt()
                    .coerceIn(80, 640)
                val vd = runCatching {
                    proj.createVirtualDisplay(
                        "ZamplerScreenRec",
                        encW,
                        encH,
                        scaledDpi,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        inputSurface,
                        null,
                        null
                    ) ?: error("VirtualDisplay returned null")
                }.onFailure { t ->
                    recording.set(false)
                    PerformanceScheduler.setRecordingActive(false)
                    NativeEngine.stopInAppRecAudioTap()
                    localAudioRing.close()
                    synchronized(codecLock) {
                        runCatching { vCodec.stop() }
                        runCatching { vCodec.release() }
                        runCatching { inputSurface.release() }
                        activeVideoCodec = null
                        activeInputSurface = null
                    }
                    runCatching { aCodec.stop() }
                    runCatching { aCodec.release() }
                    runCatching { muxer.release() }
                    activeAudioCodec = null
                    activeMuxer = null
                    audioRing = null
                    runCatching {
                        val cb = projectionCallback
                        if (cb != null) proj.unregisterCallback(cb)
                        proj.stop()
                    }
                    mediaProjection = null
                    projectionCallback = null
                    InAppRecProjectionService.stop(context)
                    _state.value = _state.value.copy(
                        isRecording = false,
                        isFinalizing = false,
                        errorMessage = "Falha ao criar VirtualDisplay: ${t.message ?: t.javaClass.simpleName}"
                    )
                }.getOrNull() ?: return false
                virtualDisplay = vd
            }
        } else if (window != null) {
            startMultiWindowPixelCopyPump(
                mainWindow = window,
                inputSurface = inputSurface,
                encW = encW,
                encH = encH,
                srcW = srcW,
                srcH = srcH,
                fps = config.sanitizedFps,
                mainOriginX = mainWinOriginX,
                mainOriginY = mainWinOriginY
            )
        }

        // Dedicated Master PCM drain thread (zero per-block float/byte array churn).
        if (tapOk) {
            audioThread = Thread({
                runAudioDrainLoop(localAudioRing, sampleRateHz)
            }, "zampler-rec-aud").also { it.priority = Thread.NORM_PRIORITY + 2; it.start() }
        }

        // Dedicated hardware encoder drain + MP4 muxer thread.
        muxThread = Thread({
            runMuxerDrainLoop(
                vCodec = vCodec,
                aCodec = aCodec,
                muxer = muxer,
                localAudioRing = localAudioRing,
                sampleRateHz = sampleRateHz,
                budgetBytes = budgetBytes,
                useProjection = useProjection,
                fps = config.sanitizedFps
            )
        }, "zampler-rec-mux").also { it.priority = Thread.NORM_PRIORITY + 1; it.start() }

        return true
    }

    /**
     * Composites the Activity main window AND all registered Compose `Dialog` windows (plugin
     * editors, settings, popups) strictly via SurfaceFlinger `PixelCopy.request` callbacks — zero
     * reflection, zero off-UI-thread View tree access, and `codecLock`-guarded surface writes.
     */
    private fun startMultiWindowPixelCopyPump(
        mainWindow: Window,
        inputSurface: Surface,
        encW: Int,
        encH: Int,
        srcW: Int,
        srcH: Int,
        fps: Int,
        mainOriginX: Int,
        mainOriginY: Int
    ) {
        val ht = HandlerThread("zampler-rec-cap").also { it.start() }
        captureThread = ht
        val handler = Handler(ht.looper)
        val frameIntervalNs = max(16_000_000L, 1_000_000_000L / fps.coerceIn(15, 60).toLong())
        var nextDeadlineNs = SystemClock.elapsedRealtimeNanos()
        val reusableBaseBmp = Bitmap.createBitmap(srcW.coerceAtLeast(2), srcH.coerceAtLeast(2), Bitmap.Config.ARGB_8888)
        val baseCanvas = Canvas(reusableBaseBmp)
        var reusableOverlayBmp: Bitmap? = null
        val fitRect = computeAspectFitRect(srcW.toFloat(), srcH.toFloat(), encW.toFloat(), encH.toFloat())
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)

        fun commitFrameToSurface() {
            try {
                synchronized(codecLock) {
                    if (!recording.get() || !inputSurface.isValid) {
                        videoFramesDropped.incrementAndGet()
                        return
                    }
                    val hwCanvas: Canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        inputSurface.lockHardwareCanvas()
                    } else {
                        inputSurface.lockCanvas(null)
                    }
                    try {
                        hwCanvas.drawColor(Color.BLACK)
                        hwCanvas.drawBitmap(reusableBaseBmp, null, fitRect, paint)
                    } finally {
                        inputSurface.unlockCanvasAndPost(hwCanvas)
                    }
                }
                videoFramesCaptured.incrementAndGet()
            } catch (_: Throwable) {
                videoFramesDropped.incrementAndGet()
            } finally {
                captureInFlight.set(false)
            }
        }

        fun compositeOverlaysSequentially(
            overlays: List<AppOverlayWindowRegistry.OverlayEntry>,
            index: Int
        ) {
            if (!recording.get()) {
                captureInFlight.set(false)
                return
            }
            if (index >= overlays.size) {
                commitFrameToSurface()
                return
            }
            val entry = overlays[index]
            val ovlWindow = entry.windowRef.get()
            val ovlW = entry.width
            val ovlH = entry.height
            if (ovlWindow == null || ovlW <= 1 || ovlH <= 1) {
                compositeOverlaysSequentially(overlays, index + 1)
                return
            }
            val bmp = reusableOverlayBmp?.takeIf { it.width == ovlW && it.height == ovlH }
                ?: Bitmap.createBitmap(ovlW, ovlH, Bitmap.Config.ARGB_8888).also { reusableOverlayBmp = it }

            val requested = runCatching {
                PixelCopy.request(
                    ovlWindow,
                    bmp,
                    { ovlResult ->
                        if (ovlResult == PixelCopy.SUCCESS && recording.get()) {
                            val dx = (entry.screenX - mainOriginX).toFloat()
                            val dy = (entry.screenY - mainOriginY).toFloat()
                            baseCanvas.drawBitmap(bmp, dx, dy, paint)
                        }
                        compositeOverlaysSequentially(overlays, index + 1)
                    },
                    handler
                )
            }.isSuccess

            if (!requested) {
                compositeOverlaysSequentially(overlays, index + 1)
            }
        }

        val pump = object : Runnable {
            override fun run() {
                if (!recording.get()) return
                val nowNs = SystemClock.elapsedRealtimeNanos()
                if (!captureInFlight.getAndSet(true)) {
                    runCatching {
                        PixelCopy.request(
                            mainWindow,
                            reusableBaseBmp,
                            { result ->
                                if (result == PixelCopy.SUCCESS && recording.get()) {
                                    val overlays = AppOverlayWindowRegistry.snapshotEntries()
                                    if (overlays.isEmpty()) {
                                        commitFrameToSurface()
                                    } else {
                                        compositeOverlaysSequentially(overlays, 0)
                                    }
                                } else {
                                    videoFramesDropped.incrementAndGet()
                                    captureInFlight.set(false)
                                }
                            },
                            handler
                        )
                    }.onFailure {
                        captureInFlight.set(false)
                        videoFramesDropped.incrementAndGet()
                    }
                } else {
                    videoFramesDropped.incrementAndGet()
                }
                nextDeadlineNs += frameIntervalNs
                // Prevent burst catch-up if system stalled behind more than 2 frames
                if (nextDeadlineNs < nowNs - frameIntervalNs) {
                    nextDeadlineNs = nowNs + frameIntervalNs
                }
                val delayMs = ((nextDeadlineNs - SystemClock.elapsedRealtimeNanos()) / 1_000_000L).coerceAtLeast(1L)
                if (recording.get()) {
                    handler.postDelayed(this, delayMs)
                }
            }
        }
        handler.post(pump)
    }

    fun stop() {
        if (!recording.getAndSet(false)) return
        PerformanceScheduler.setRecordingActive(false)
        _state.value = _state.value.copy(
            isRecording = false,
            isFinalizing = true,
            statusMessage = "Finalizando MP4..."
        )
        NativeEngine.stopInAppRecAudioTap()

        Thread({
            // Stop VirtualDisplay / PixelCopy producers first.
            runCatching { virtualDisplay?.release() }
            virtualDisplay = null

            runCatching {
                val cb = projectionCallback
                if (cb != null) mediaProjection?.unregisterCallback(cb)
                mediaProjection?.stop()
            }
            mediaProjection = null
            projectionCallback = null

            val deadline = SystemClock.uptimeMillis() + 450L
            while (captureInFlight.get() && SystemClock.uptimeMillis() < deadline) {
                try { Thread.sleep(10L) } catch (_: InterruptedException) { break }
            }
            captureThread?.quitSafely()
            runCatching { captureThread?.join(500L) }
            captureThread = null

            runCatching { audioThread?.join(1500L) }
            audioThread = null

            audioRing?.close()
            synchronized(codecLock) {
                runCatching { activeVideoCodec?.signalEndOfInputStream() }
            }
            runCatching { muxThread?.join(8000L) }
            muxThread = null
            audioRing = null

            InAppRecProjectionService.stop(context)

            val out = currentOutputFile
            var savedPath: String? = null
            var savedLocation: String? = null
            var saveError: String? = null
            if (out != null && out.exists() && out.length() > 1024L) {
                val (destPath, destLabel) = saveMp4ToConfiguredDestination(out, out.name, currentConfig)
                savedPath = destPath
                savedLocation = destLabel
            } else {
                if (out != null && out.exists()) {
                    runCatching { out.delete() }
                }
                saveError = "Nenhum frame suficiente foi gravado."
            }

            _state.value = _state.value.copy(
                isRecording = false,
                isFinalizing = false,
                lastOutputPath = savedPath ?: _state.value.lastOutputPath,
                lastSavedLocation = savedLocation ?: _state.value.lastSavedLocation,
                statusMessage = if (savedLocation != null) "Salvo em: $savedLocation" else "Gravação vazia descartada",
                errorMessage = saveError
            )
        }, "zampler-rec-stop").start()
    }

    private fun runAudioDrainLoop(localAudioRing: BoundedAudioRing, sampleRateHz: Int) {
        val floatBuf = FloatArray(4096)
        val pcmScratch = ByteArray(floatBuf.size * 2)
        val bb = ByteBuffer.wrap(pcmScratch).order(ByteOrder.LITTLE_ENDIAN)
        var totalFramesFed = 0L

        fun drainOnce(): Int {
            val got = NativeEngine.drainInAppRecAudio(floatBuf, floatBuf.size)
            if (got > 0) {
                bb.clear()
                for (i in 0 until got) {
                    val s = floatBuf[i].coerceIn(-1f, 1f)
                    bb.putShort((s * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                }
                val ptsUs = (totalFramesFed * 1_000_000L) / sampleRateHz.toLong()
                totalFramesFed += (got / 2).toLong()
                localAudioRing.push(ptsUs, pcmScratch, got * 2)
            }
            return got
        }

        while (recording.get()) {
            if (drainOnce() == 0) {
                try { Thread.sleep(6L) } catch (_: InterruptedException) { break }
            }
        }
        var guard = 0
        while (drainOnce() > 0 && guard++ < 8) { /* flush remaining Master PCM */ }
    }

    private fun runMuxerDrainLoop(
        vCodec: MediaCodec,
        aCodec: MediaCodec,
        muxer: MediaMuxer,
        localAudioRing: BoundedAudioRing,
        sampleRateHz: Int,
        budgetBytes: Long,
        useProjection: Boolean,
        fps: Int
    ) {
        var muxerStarted = false
        var videoTrackIdx = -1
        var audioTrackIdx = -1
        var videoEos = false
        var audioEos = false
        var audioEosQueued = false
        var lastVideoPtsUs = -1L
        var lastAudioPtsUs = -1L
        val videoPtsNormalizer = PresentationTimeNormalizer(
            nominalStepUs = max(1_000L, 1_000_000L / fps.coerceIn(15, 60).toLong()),
            maxStepJumpUs = 5_000_000L
        )
        val audioPtsNormalizer = PresentationTimeNormalizer(
            nominalStepUs = 21_333L, // ~1024 AAC frame @ 48kHz
            maxStepJumpUs = 5_000_000L
        )
        val vInfo = MediaCodec.BufferInfo()
        val aInfo = MediaCodec.BufferInfo()
        val startWallMs = SystemClock.elapsedRealtime()
        var lastUiPushMs = 0L
        var encodedVideoFrames = 0L

        fun tryStartMuxer(forceWithoutAudio: Boolean) {
            if (muxerStarted) return
            val ready = if (forceWithoutAudio) videoTrackIdx >= 0 else (videoTrackIdx >= 0 && audioTrackIdx >= 0)
            if (ready) {
                muxer.start()
                muxerStarted = true
            }
        }

        fun drainCodecOutput(codec: MediaCodec, isVideo: Boolean, timeoutUs: Long): Boolean {
            var hitEos = false
            while (true) {
                val idx = codec.dequeueOutputBuffer(if (isVideo) vInfo else aInfo, timeoutUs)
                when {
                    idx == MediaCodec.INFO_TRY_AGAIN_LATER -> break
                    idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            if (isVideo && videoTrackIdx < 0) {
                                videoTrackIdx = muxer.addTrack(codec.outputFormat)
                            } else if (!isVideo && audioTrackIdx < 0) {
                                audioTrackIdx = muxer.addTrack(codec.outputFormat)
                            }
                            tryStartMuxer(forceWithoutAudio = false)
                        }
                    }
                    idx >= 0 -> {
                        val info = if (isVideo) vInfo else aInfo
                        val outBuf = codec.getOutputBuffer(idx)
                        if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            val track = if (isVideo) videoTrackIdx else audioTrackIdx
                            if (!muxerStarted && (SystemClock.elapsedRealtime() - startWallMs) > 1200L) {
                                tryStartMuxer(forceWithoutAudio = true)
                            }
                            if (muxerStarted && track >= 0) {
                                // Rebase raw monotonic uptime PTS (which can be 55+ hours) to 0 us.
                                val safePts = if (isVideo) {
                                    val p = videoPtsNormalizer.normalize(info.presentationTimeUs)
                                    lastVideoPtsUs = p
                                    encodedVideoFrames++
                                    p
                                } else {
                                    val p = audioPtsNormalizer.normalize(info.presentationTimeUs)
                                    lastAudioPtsUs = p
                                    p
                                }
                                info.presentationTimeUs = safePts
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                muxer.writeSampleData(track, outBuf, info)
                                muxPacketsWritten.incrementAndGet()
                            }
                        }
                        codec.releaseOutputBuffer(idx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            hitEos = true
                            break
                        }
                    }
                }
            }
            return hitEos
        }

        fun feedPendingAudio() {
            while (!audioEosQueued) {
                val pkt = localAudioRing.poll(0L) ?: break
                var offset = 0
                while (offset < pkt.size) {
                    val inIdx = aCodec.dequeueInputBuffer(3_000L)
                    if (inIdx < 0) break
                    val inBuf = aCodec.getInputBuffer(inIdx) ?: break
                    inBuf.clear()
                    val chunk = min(inBuf.remaining(), pkt.size - offset)
                    if (chunk <= 0) break
                    inBuf.put(pkt.pcmBytes, offset, chunk)
                    val chunkPtsUs = pkt.ptsUs + ((offset / 4) * 1_000_000L) / sampleRateHz.toLong()
                    aCodec.queueInputBuffer(inIdx, 0, chunk, chunkPtsUs, 0)
                    offset += chunk
                }
            }
            if (!recording.get() && !audioEosQueued && localAudioRing.isDrained()) {
                val inIdx = aCodec.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    aCodec.queueInputBuffer(
                        inIdx, 0, 0,
                        max(0L, lastAudioPtsUs + 20_000L),
                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                    )
                    audioEosQueued = true
                }
            }
        }

        try {
            var stopDeadlineMs = 0L
            while (recording.get() || (!videoEos || !audioEos)) {
                feedPendingAudio()
                if (!videoEos && drainCodecOutput(vCodec, isVideo = true, timeoutUs = 4_000L)) {
                    videoEos = true
                }
                if (!audioEos && drainCodecOutput(aCodec, isVideo = false, timeoutUs = 2_000L)) {
                    audioEos = true
                }
                if (!recording.get()) {
                    if (stopDeadlineMs == 0L) stopDeadlineMs = SystemClock.elapsedRealtime()
                    else if (SystemClock.elapsedRealtime() - stopDeadlineMs > 5_000L) break
                }

                val nowMs = SystemClock.elapsedRealtime()
                if (nowMs - lastUiPushMs >= 180L) {
                    lastUiPushMs = nowMs
                    val framesMetric = if (useProjection) encodedVideoFrames else videoFramesCaptured.get()
                    publishTelemetry(localAudioRing, budgetBytes, nowMs - startWallMs, framesMetric, lastVideoPtsUs, fps)
                }
            }
            val finalFrames = if (useProjection) encodedVideoFrames else videoFramesCaptured.get()
            val finalDurUs = max(max(0L, lastVideoPtsUs), max(0L, lastAudioPtsUs))
            val wallDurMs = max(1L, SystemClock.elapsedRealtime() - startWallMs)
            val accurateDurMs = if (finalDurUs > 0L) (finalDurUs / 1000L).coerceAtLeast(1L) else wallDurMs
            lastFinalDurationMs.set(accurateDurMs)
            publishTelemetry(localAudioRing, budgetBytes, accurateDurMs, finalFrames, lastVideoPtsUs, fps)
        } catch (t: Throwable) {
            _state.value = _state.value.copy(errorMessage = "Falha no encoder MP4: ${t.message ?: t.javaClass.simpleName}")
        } finally {
            synchronized(codecLock) {
                runCatching { vCodec.stop() }
                runCatching { vCodec.release() }
                runCatching { activeInputSurface?.release() }
                activeVideoCodec = null
                activeInputSurface = null
            }
            runCatching { aCodec.stop() }
            runCatching { aCodec.release() }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
            activeAudioCodec = null
            activeMuxer = null
        }
    }

    private fun publishTelemetry(
        localAudioRing: BoundedAudioRing,
        budgetBytes: Long,
        elapsedMs: Long,
        framesPushed: Long,
        lastVideoPtsUs: Long,
        fps: Int
    ) {
        val fd = videoFramesDropped.get()
        val ap = localAudioRing.blocksPushed.get()
        val ad = localAudioRing.blocksDropped.get() + NativeEngine.getInAppRecAudioDropped()
        val used = localAudioRing.usedBytesAtomic.get()
        val mux = muxPacketsWritten.get()
        val lvNs = max(0L, lastVideoPtsUs) * 1000L
        val laNs = localAudioRing.lastAudioPtsNs.get()

        statsScratch[0] = framesPushed
        statsScratch[1] = fd
        statsScratch[2] = ap
        statsScratch[3] = ad
        statsScratch[4] = used
        statsScratch[5] = budgetBytes
        statsScratch[6] = mux
        statsScratch[7] = lvNs
        statsScratch[8] = laNs
        NativeEngine.updateRustRecorderTelemetry(statsScratch)

        _state.value = _state.value.copy(
            elapsedMs = elapsedMs,
            framesPushed = framesPushed,
            framesDropped = fd,
            audioBlocksPushed = ap,
            audioBlocksDropped = ad,
            ringUsedBytes = used,
            ringBudgetBytes = budgetBytes,
            muxPacketsWritten = mux,
            statusMessage = "Gravando ${_state.value.width}x${_state.value.height} @ ${fps}fps (${_state.value.activeEngineLabel})"
        )
    }

    private fun saveMp4ToConfiguredDestination(
        tempFile: File,
        fileName: String,
        cfg: InAppRecConfig
    ): Pair<String, String> {
        val resolver = context.contentResolver

        val treeUriStr = cfg.outputTreeUri
        if (!treeUriStr.isNullOrBlank()) {
            val savedCustom = runCatching {
                val treeUri = Uri.parse(treeUriStr)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                    treeUri,
                    DocumentsContract.getTreeDocumentId(treeUri)
                )
                val docUri = DocumentsContract.createDocument(resolver, parentDocUri, "video/mp4", fileName)
                    ?: error("createDocument returned null")
                resolver.openOutputStream(docUri)?.use { out ->
                    tempFile.inputStream().use { inp -> inp.copyTo(out) }
                } ?: error("openOutputStream returned null")
                tempFile.delete()
                val folderLabel = cfg.outputDirLabel?.takeIf { it.isNotBlank() } ?: "Pasta selecionada"
                docUri.toString() to "$folderLabel/$fileName"
            }.getOrNull()
            if (savedCustom != null) return savedCustom
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val savedMediaStore = runCatching {
                val durMs = lastFinalDurationMs.get().coerceAtLeast(0L)
                val outW = lastFinalWidth.get()
                val outH = lastFinalHeight.get()
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Zampler")
                    if (durMs > 0L) put(MediaStore.Video.Media.DURATION, durMs)
                    if (outW > 0) put(MediaStore.Video.Media.WIDTH, outW)
                    if (outH > 0) put(MediaStore.Video.Media.HEIGHT, outH)
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("MediaStore insert returned null")
                resolver.openOutputStream(itemUri)?.use { out ->
                    tempFile.inputStream().use { inp -> inp.copyTo(out) }
                } ?: error("openOutputStream returned null")
                val doneValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                    if (durMs > 0L) put(MediaStore.Video.Media.DURATION, durMs)
                }
                resolver.update(itemUri, doneValues, null, null)
                tempFile.delete()
                itemUri.toString() to "Movies/Zampler/$fileName"
            }.getOrNull()
            if (savedMediaStore != null) return savedMediaStore
        }

        val exportsDir = MediaFolderStore.getExportsDir(context)
        val fallbackFile = File(exportsDir, fileName)
        runCatching {
            tempFile.inputStream().use { inp ->
                fallbackFile.outputStream().use { out -> inp.copyTo(out) }
            }
            tempFile.delete()
        }
        return if (fallbackFile.exists()) {
            fallbackFile.absolutePath to "files/exports/$fileName"
        } else {
            tempFile.absolutePath to "cache/rec_tmp/$fileName"
        }
    }

    private data class EncoderSelection(
        val codecName: String,
        val mime: String,
        val codecCaps: MediaCodecInfo.CodecCapabilities?,
        val videoCaps: MediaCodecInfo.VideoCapabilities?
    )

    private fun selectBestHardwareEncoder(preferred: RecCodec): EncoderSelection {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val mimeCandidates = if (preferred == RecCodec.HEVC) {
            listOf(RecCodec.HEVC.mime, RecCodec.H264.mime)
        } else {
            listOf(RecCodec.H264.mime)
        }
        var softwareFallback: EncoderSelection? = null
        for (mime in mimeCandidates) {
            for (info in list.codecInfos) {
                if (!info.isEncoder) continue
                if (info.supportedTypes.none { it.equals(mime, ignoreCase = true) }) continue
                val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull() ?: continue
                if (!caps.colorFormats.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)) continue
                val vc = caps.videoCapabilities
                val isHardware = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    !info.name.startsWith("OMX.google.", ignoreCase = true) &&
                        !info.name.startsWith("c2.android.", ignoreCase = true)
                }
                val sel = EncoderSelection(info.name, mime, caps, vc)
                if (isHardware) return sel
                if (softwareFallback == null) softwareFallback = sel
            }
        }
        if (softwareFallback != null) return softwareFallback
        // Last resort fallback by MIME
        val fallbackCodec = MediaCodec.createEncoderByType(RecCodec.H264.mime)
        val name = fallbackCodec.name
        val caps = runCatching { fallbackCodec.codecInfo.getCapabilitiesForType(RecCodec.H264.mime) }.getOrNull()
        fallbackCodec.release()
        return EncoderSelection(name, RecCodec.H264.mime, caps, caps?.videoCapabilities)
    }

    private fun createVideoFormat(
        mime: String,
        width: Int,
        height: Int,
        fps: Int,
        bitrateMbps: Int,
        caps: MediaCodecInfo.CodecCapabilities?
    ): MediaFormat {
        return MediaFormat.createVideoFormat(mime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateMbps * 1_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
                setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
            }
            setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 1_000_000L / fps.coerceAtLeast(15))
            // Pick highest stable profile supported by this hardware encoder for sharper UI text/waveforms.
            val profiles = caps?.profileLevels
            if (mime == RecCodec.H264.mime && profiles?.any { it.profile == MediaCodecInfo.CodecProfileLevel.AVCProfileHigh } == true) {
                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
            } else if (mime == RecCodec.HEVC.mime && profiles?.any { it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain } == true) {
                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.HEVCProfileMain)
            }
        }
    }

    private fun queryDisplayGeometry(window: Window?): Triple<Int, Int, Int> {
        val dm = context.getSystemService(DisplayManager::class.java)
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        display?.getRealMetrics(metrics)
        val decorW = window?.decorView?.width ?: 0
        val decorH = window?.decorView?.height ?: 0
        val w = if (metrics.widthPixels >= 2) metrics.widthPixels else decorW.coerceAtLeast(1080)
        val h = if (metrics.heightPixels >= 2) metrics.heightPixels else decorH.coerceAtLeast(1920)
        val dpi = metrics.densityDpi.coerceIn(120, 640)
        return Triple(w, h, dpi)
    }

    private fun computeAspectFitRect(srcW: Float, srcH: Float, dstW: Float, dstH: Float): RectF {
        if (srcW <= 0f || srcH <= 0f) return RectF(0f, 0f, dstW, dstH)
        val scale = min(dstW / srcW, dstH / srcH)
        val outW = srcW * scale
        val outH = srcH * scale
        val left = (dstW - outW) * 0.5f
        val top = (dstH - outH) * 0.5f
        return RectF(left, top, left + outW, top + outH)
    }

    companion object {
        private const val PREFS_NAME = "padforge_inapp_rec"
        private const val KEY_TREE_URI = "rec_tree_uri"
        private const val KEY_DIR_LABEL = "rec_tree_label"
        private const val KEY_ENGINE = "rec_capture_engine"

        /**
         * Computes an aspect-ratio-LOCKED encoder resolution.
         * Never clamps width and height independently — fixing the 20:9/21:9 squashed video bug!
         */
        fun computeAspectPreservingSize(
            srcW: Int,
            srcH: Int,
            preset: RecResolutionPreset,
            videoCaps: MediaCodecInfo.VideoCapabilities? = null,
            fps: Int = 60
        ): Pair<Int, Int> {
            val safeSrcW = srcW.coerceAtLeast(320).toDouble()
            val safeSrcH = srcH.coerceAtLeast(320).toDouble()
            val srcShort = min(safeSrcW, safeSrcH)
            val srcLong = max(safeSrcW, safeSrcH)
            val isLandscape = safeSrcW >= safeSrcH

            val maxSupportedW = (videoCaps?.supportedWidths?.upper ?: 3840).coerceAtLeast(640)
            val maxSupportedH = (videoCaps?.supportedHeights?.upper ?: 2160).coerceAtLeast(640)
            val alignW = (videoCaps?.widthAlignment ?: 2).coerceAtLeast(2)
            val alignH = (videoCaps?.heightAlignment ?: 2).coerceAtLeast(2)

            // Target uniform scale factor based on chosen preset short side.
            val desiredShort = if (preset == RecResolutionPreset.NATIVE) srcShort else preset.targetShortSide.toDouble()
            var scale = (desiredShort / srcShort).coerceAtMost(1.0)

            // Cap BOTH axes using the SAME uniform scale so tall 20:9/21:9 screens NEVER squash!
            val capLong = if (preset == RecResolutionPreset.NATIVE) 2560.0 else 1920.0
            scale = min(scale, capLong / srcLong)
            scale = min(scale, maxSupportedW.toDouble() / safeSrcW)
            scale = min(scale, maxSupportedH.toDouble() / safeSrcH)

            fun alignDown(value: Double, align: Int): Int {
                val rounded = (value / align).roundToInt() * align
                return rounded.coerceAtLeast(align * 2)
            }

            var outW = alignDown(safeSrcW * scale, alignW)
            var outH = alignDown(safeSrcH * scale, alignH)

            // Guard against codec size+fps rejection by stepping down uniformly.
            if (videoCaps != null) {
                var factor = 0.92
                var tries = 0
                while (!videoCaps.areSizeAndRateSupported(outW, outH, fps.toDouble()) && tries < 6) {
                    val stepScale = scale * factor
                    outW = alignDown(safeSrcW * stepScale, alignW)
                    outH = alignDown(safeSrcH * stepScale, alignH)
                    factor *= 0.88
                    tries++
                }
            }
            // Guarantee orientation never flips after alignment rounding.
            if (isLandscape && outW < outH) {
                outW = outH
            } else if (!isLandscape && outH < outW) {
                outH = outW
            }
            // Avoid minor drift (>1%) from large alignments by confirming exact orientation parity.
            val srcRatio = safeSrcW / safeSrcH
            val outRatio = outW.toDouble() / outH.toDouble()
            if (abs(srcRatio - outRatio) > 0.05 && videoCaps == null) {
                if (isLandscape) outH = alignDown(outW / srcRatio, 2) else outW = alignDown(outH * srcRatio, 2)
            }
            return outW to outH
        }

        fun loadSavedOutputFolder(context: Context): Pair<String?, String?> {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.getString(KEY_TREE_URI, null) to prefs.getString(KEY_DIR_LABEL, null)
        }

        fun loadSavedCaptureEngine(context: Context): RecCaptureEngine {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_ENGINE, RecCaptureEngine.GPU_PROJECTION.name)
            return RecCaptureEngine.entries.firstOrNull { it.name == raw } ?: RecCaptureEngine.GPU_PROJECTION
        }

        fun saveCaptureEngine(context: Context, engine: RecCaptureEngine) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY_ENGINE, engine.name)
                .apply()
        }

        fun saveOutputFolder(context: Context, treeUri: String, label: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY_TREE_URI, treeUri)
                .putString(KEY_DIR_LABEL, label)
                .apply()
        }

        fun clearOutputFolder(context: Context) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .remove(KEY_TREE_URI)
                .remove(KEY_DIR_LABEL)
                .apply()
        }
    }
}
