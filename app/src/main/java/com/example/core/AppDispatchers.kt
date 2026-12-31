package com.example.core

import android.os.Process
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors

/**
 * Dedicated thread lanes so UI, media/video/GIF decoding, JNI timeline sync,
 * and real-time meter/FFT telemetry never starve each other or the C++ audio thread.
 */
object AppDispatchers {
    val Main: CoroutineDispatcher = Dispatchers.Main.immediate
    val IO: CoroutineDispatcher = Dispatchers.IO
    val DSP: CoroutineDispatcher = Dispatchers.Default

    val Media: CoroutineDispatcher by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread({
                runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
                runnable.run()
            }, "padforge-media").apply {
                isDaemon = true
            }
        }.asCoroutineDispatcher()
    }

    val EngineSync: CoroutineDispatcher by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread({
                runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT) }
                runnable.run()
            }, "padforge-engine-sync").apply {
                isDaemon = true
                priority = Thread.NORM_PRIORITY + 1
            }
        }.asCoroutineDispatcher()
    }

    val Telemetry: CoroutineDispatcher by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread({
                runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_LOWEST) }
                runnable.run()
            }, "padforge-telemetry").apply {
                isDaemon = true
            }
        }.asCoroutineDispatcher()
    }
}

data class EngineTelemetrySnapshot(
    val peak: Float,
    val hold: Float,
    val playing: Boolean,
    val recording: Boolean,
    val metro: Boolean,
    val stepFloat: Float,
    val beat: Float,
    val autos: Map<com.example.ui.components.AutomationParamKey, Float>?,
    val patVersion: Int,
    val notes: List<com.example.project.SequenceNote>?,
    val prevPlaying: Boolean,
    val prevPos: Float,
    val cpuVal: Float,
    val xruns: Int,
    val latency: Float,
    val rate: Int,
    val buffer: Int,
    val voiceCount: Int,
    val bpmVal: Float,
    val padPlaybackMask: Long = 0L
)
