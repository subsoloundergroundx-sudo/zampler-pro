package com.example.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Parcel
import com.example.BuildConfig
import com.example.ui.graphics.GraphicsBackend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val SHIZUKU_MANAGER_PACKAGE = "moe.shizuku.manager"
private const val SHIZUKU_PERMISSION_REQ_CODE = 4410

enum class ShizukuAuthStatus(val label: String) {
    NOT_INSTALLED("Shizuku não instalado"),
    SERVICE_STOPPED("Shizuku instalado (inativo)"),
    PERMISSION_REQUIRED("Aguardando autorização"),
    READY_SHELL("Autorizado (ADB Shell • UID 2000)"),
    READY_ROOT("Autorizado (Root • UID 0)"),
    READY_OTHER("Autorizado")
}

data class ShizukuCommandResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
) {
    val isSuccess: Boolean get() = exitCode == 0
}

data class ShizukuCommandLogEntry(
    val timestamp: String,
    val label: String,
    val command: String,
    val exitCode: Int,
    val output: String
) {
    val isSuccess: Boolean get() = exitCode == 0
}

data class ShizukuDevSnapshot(
    val hwuiRenderer: String = "",
    val hwuiProfile: String = "",
    val hwuiOverdraw: String = "",
    val debugLayout: String = "",
    val aaudioMmapPolicy: String = "",
    val aaudioMmapExclusivePolicy: String = "",
    val aaudioHwBurstMinUsec: String = "",
    val audioOffloadDisable: String = "",
    val windowAnimScale: String = "",
    val transitionAnimScale: String = "",
    val animatorDurationScale: String = "",
    val peakRefreshRate: String = "",
    val minRefreshRate: String = "",
    val stayOnSetting: String = "",
    val isDozeWhitelisted: Boolean = false,
    val gfxPipelineReport: String = "",
    val audioTelemetryReport: String = "",
    val lastRefreshedAt: String = ""
)

data class ShizukuState(
    val isInstalled: Boolean = false,
    val isBinderAlive: Boolean = false,
    val isPermissionGranted: Boolean = false,
    val shizukuUid: Int = -1,
    val isServiceConnected: Boolean = false,
    val isBusy: Boolean = false,
    val snapshot: ShizukuDevSnapshot = ShizukuDevSnapshot(),
    val logs: List<ShizukuCommandLogEntry> = emptyList()
) {
    val authStatus: ShizukuAuthStatus
        get() = when {
            !isInstalled -> ShizukuAuthStatus.NOT_INSTALLED
            !isBinderAlive -> ShizukuAuthStatus.SERVICE_STOPPED
            !isPermissionGranted -> ShizukuAuthStatus.PERMISSION_REQUIRED
            shizukuUid == 0 -> ShizukuAuthStatus.READY_ROOT
            shizukuUid == 2000 -> ShizukuAuthStatus.READY_SHELL
            else -> ShizukuAuthStatus.READY_OTHER
        }

    val canExecute: Boolean get() = isBinderAlive && isPermissionGranted
}

/**
 * Central Shizuku controller for privileged ADB/shell developer tweaks.
 * Keeps every command curated, validated, and transparently logged with real stdout/stderr.
 */
object ShizukuBridge {
    private val _state = MutableStateFlow(ShizukuState())
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    private val bindMutex = Mutex()
    private val execMutex = Mutex()

    @Volatile
    private var initialized = false

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var shellBinder: IBinder? = null

    @Volatile
    private var pendingConnect: CompletableDeferred<IBinder?>? = null

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, ShizukuShellService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shizuku_dev")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service != null && service.pingBinder()) {
                shellBinder = service
                _state.update { it.copy(isServiceConnected = true) }
                pendingConnect?.complete(service)
            } else {
                shellBinder = null
                _state.update { it.copy(isServiceConnected = false) }
                pendingConnect?.complete(null)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellBinder = null
            _state.update { it.copy(isServiceConnected = false) }
            pendingConnect?.complete(null)
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        shellBinder = null
        _state.update {
            it.copy(
                isBinderAlive = false,
                isPermissionGranted = false,
                isServiceConnected = false,
                shizukuUid = -1
            )
        }
        refreshStatus()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == SHIZUKU_PERMISSION_REQ_CODE) {
                val granted = grantResult == PackageManager.PERMISSION_GRANTED
                appendLog(
                    label = "Autorização Shizuku",
                    command = "Shizuku.requestPermission",
                    exitCode = if (granted) 0 else -1,
                    output = if (granted) "Permissão concedida pelo usuário." else "Permissão negada pelo usuário."
                )
                refreshStatus()
            }
        }

    fun init(context: Context) {
        appContext = context.applicationContext
        if (!initialized) {
            initialized = true
            runCatching { Shizuku.addBinderReceivedListenerSticky(binderReceivedListener) }
            runCatching { Shizuku.addBinderDeadListener(binderDeadListener) }
            runCatching { Shizuku.addRequestPermissionResultListener(permissionResultListener) }
        }
        refreshStatus()
    }

    fun release() {
        runCatching {
            if (shellBinder != null) {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
            }
        }
        shellBinder = null
        if (initialized) {
            runCatching { Shizuku.removeBinderReceivedListener(binderReceivedListener) }
            runCatching { Shizuku.removeBinderDeadListener(binderDeadListener) }
            runCatching { Shizuku.removeRequestPermissionResultListener(permissionResultListener) }
            initialized = false
        }
        _state.update { it.copy(isServiceConnected = false) }
    }

    fun refreshStatus() {
        val ctx = appContext
        val installed = ctx?.let { isPackageInstalled(it, SHIZUKU_MANAGER_PACKAGE) } ?: false
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val granted = if (alive) {
            runCatching {
                !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else {
            false
        }
        val uid = if (alive) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1
        _state.update {
            it.copy(
                isInstalled = installed,
                isBinderAlive = alive,
                isPermissionGranted = granted,
                shizukuUid = uid,
                isServiceConnected = shellBinder?.pingBinder() == true
            )
        }
    }

    fun requestPermission(): Boolean {
        refreshStatus()
        val s = _state.value
        if (!s.isBinderAlive) return false
        if (s.isPermissionGranted) return true
        return runCatching {
            if (Shizuku.isPreV11()) {
                false
            } else {
                Shizuku.requestPermission(SHIZUKU_PERMISSION_REQ_CODE)
                true
            }
        }.getOrDefault(false)
    }

    fun openShizukuManager(context: Context): Boolean {
        return runCatching {
            val launch = context.packageManager.getLaunchIntentForPackage(SHIZUKU_MANAGER_PACKAGE)
                ?: return false
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            true
        }.getOrDefault(false)
    }

    private fun isPackageInstalled(context: Context, pkg: String): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }

    private suspend fun ensureBinderConnected(): IBinder? = bindMutex.withLock {
        val current = shellBinder
        if (current != null && current.pingBinder()) return@withLock current
        if (!_state.value.canExecute) return@withLock null

        val deferred = CompletableDeferred<IBinder?>()
        pendingConnect = deferred
        val boundOk = runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
            true
        }.getOrDefault(false)
        if (!boundOk) {
            pendingConnect = null
            return@withLock null
        }
        val binder = withTimeoutOrNull(4_500L) { deferred.await() }
        pendingConnect = null
        binder
    }

    private suspend fun execRaw(command: String, timeoutMs: Int = 6_000): ShizukuCommandResult =
        withContext(Dispatchers.IO) {
            execMutex.withLock {
                val binder = ensureBinderConnected()
                    ?: return@withLock ShizukuCommandResult(-1, "", "Serviço Shizuku indisponível ou sem permissão.")
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try {
                    data.writeInterfaceToken(ShizukuShellService.DESCRIPTOR)
                    data.writeString(command)
                    data.writeInt(timeoutMs)
                    val ok = binder.transact(ShizukuShellService.TRANSACTION_EXEC, data, reply, 0)
                    if (!ok) {
                        return@withLock ShizukuCommandResult(-1, "", "Falha na transação Binder Shizuku.")
                    }
                    reply.readException()
                    ShizukuCommandResult(
                        exitCode = reply.readInt(),
                        stdout = reply.readString().orEmpty(),
                        stderr = reply.readString().orEmpty()
                    )
                } catch (t: Throwable) {
                    shellBinder = null
                    _state.update { it.copy(isServiceConnected = false) }
                    ShizukuCommandResult(-2, "", t.message ?: "Erro IPC Shizuku")
                } finally {
                    data.recycle()
                    reply.recycle()
                }
            }
        }

    private suspend fun runAndLog(label: String, command: String, refreshAfter: Boolean = true): ShizukuCommandResult {
        _state.update { it.copy(isBusy = true) }
        return try {
            val res = execRaw(command)
            val combined = buildString {
                if (res.stdout.isNotBlank()) append(res.stdout)
                if (res.stderr.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append("stderr: ").append(res.stderr)
                }
                if (isEmpty()) append(if (res.isSuccess) "OK" else "(sem saída)")
            }
            appendLog(label, command, res.exitCode, combined)
            if (refreshAfter) refreshDevSnapshotInternal()
            res
        } finally {
            _state.update { it.copy(isBusy = false) }
        }
    }

    private fun appendLog(label: String, command: String, exitCode: Int, output: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val entry = ShizukuCommandLogEntry(
            timestamp = ts,
            label = label,
            command = command,
            exitCode = exitCode,
            output = output.take(1500)
        )
        _state.update { prev ->
            prev.copy(logs = (listOf(entry) + prev.logs).take(14))
        }
    }

    fun clearLogs() {
        _state.update { it.copy(logs = emptyList()) }
    }

    suspend fun refreshDevSnapshot() {
        refreshStatus()
        if (!_state.value.canExecute) return
        _state.update { it.copy(isBusy = true) }
        try {
            refreshDevSnapshotInternal()
        } finally {
            _state.update { it.copy(isBusy = false) }
        }
    }

    private suspend fun refreshDevSnapshotInternal() {
        val pkg = safePackageName()
        val script = buildString {
            append("echo \"hwui_r=$(getprop debug.hwui.renderer)\";")
            append("echo \"hwui_p=$(getprop debug.hwui.profile)\";")
            append("echo \"hwui_o=$(getprop debug.hwui.overdraw)\";")
            append("echo \"d_lay=$(getprop debug.layout)\";")
            append("echo \"aa_mmap=$(getprop aaudio.mmap_policy)\";")
            append("echo \"aa_ex=$(getprop aaudio.mmap_exclusive_policy)\";")
            append("echo \"aa_burst=$(getprop aaudio.hw_burst_min_usec)\";")
            append("echo \"aud_off=$(getprop audio.offload.disable)\";")
            append("echo \"anim_w=$(settings get global window_animation_scale)\";")
            append("echo \"anim_t=$(settings get global transition_animation_scale)\";")
            append("echo \"anim_d=$(settings get global animator_duration_scale)\";")
            append("echo \"hz_peak=$(settings get system peak_refresh_rate)\";")
            append("echo \"hz_min=$(settings get system min_refresh_rate)\";")
            append("echo \"stayon=$(settings get global stay_on_while_plugged_in)\";")
            append("echo \"doze=$(dumpsys deviceidle whitelist | grep -c '$pkg')\"")
        }
        val res = execRaw(script, timeoutMs = 8_000)
        if (!res.isSuccess) return

        val map = mutableMapOf<String, String>()
        res.stdout.lineSequence().forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                map[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
            }
        }
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        _state.update { prev ->
            prev.copy(
                snapshot = prev.snapshot.copy(
                    hwuiRenderer = map["hwui_r"].orEmpty(),
                    hwuiProfile = map["hwui_p"].orEmpty(),
                    hwuiOverdraw = map["hwui_o"].orEmpty(),
                    debugLayout = map["d_lay"].orEmpty(),
                    aaudioMmapPolicy = map["aa_mmap"].orEmpty(),
                    aaudioMmapExclusivePolicy = map["aa_ex"].orEmpty(),
                    aaudioHwBurstMinUsec = map["aa_burst"].orEmpty(),
                    audioOffloadDisable = map["aud_off"].orEmpty(),
                    windowAnimScale = map["anim_w"].orEmpty(),
                    transitionAnimScale = map["anim_t"].orEmpty(),
                    animatorDurationScale = map["anim_d"].orEmpty(),
                    peakRefreshRate = map["hz_peak"].orEmpty(),
                    minRefreshRate = map["hz_min"].orEmpty(),
                    stayOnSetting = map["stayon"].orEmpty(),
                    isDozeWhitelisted = (map["doze"]?.toIntOrNull() ?: 0) > 0,
                    lastRefreshedAt = ts
                )
            )
        }
    }

    private fun safePackageName(): String {
        val raw = appContext?.packageName ?: BuildConfig.APPLICATION_ID
        return raw.filter { it.isLetterOrDigit() || it == '.' || it == '_' }
    }

    private fun pokeSystemProps() = "service call activity 1599295570 >/dev/null 2>&1 || true"

    // ── Graphics / HWUI / Layout Actions ───────────────────────────────────

    suspend fun applyGraphicsBackend(backend: GraphicsBackend): ShizukuCommandResult {
        val value = backend.hwuiPropValue.orEmpty()
        val cmd = "setprop debug.hwui.renderer '$value' && getprop debug.hwui.renderer"
        return runAndLog("HWUI Renderer → ${backend.label}", cmd)
    }

    suspend fun setHwuiProfileBars(enabled: Boolean): ShizukuCommandResult {
        val v = if (enabled) "visual_bars" else "false"
        return runAndLog("Barras GPU (HWUI)", "setprop debug.hwui.profile $v && ${pokeSystemProps()}")
    }

    suspend fun setHwuiOverdraw(enabled: Boolean): ShizukuCommandResult {
        val v = if (enabled) "show" else "false"
        return runAndLog("GPU Overdraw", "setprop debug.hwui.overdraw $v && ${pokeSystemProps()}")
    }

    suspend fun setDebugLayoutBounds(enabled: Boolean): ShizukuCommandResult {
        val v = if (enabled) "true" else "false"
        return runAndLog("Limites de Layout", "setprop debug.layout $v && ${pokeSystemProps()}")
    }

    suspend fun setDisableHwOverlays(disableOverlays: Boolean): ShizukuCommandResult {
        val code = if (disableOverlays) 1 else 0
        return runAndLog(
            "HW Overlays (${if (disableOverlays) "GPU" else "Auto"})",
            "service call SurfaceFlinger 1008 i32 $code"
        )
    }

    suspend fun setAnimationScale(scale: Float): ShizukuCommandResult {
        val clamped = scale.coerceIn(0f, 2f)
        val s = String.format(Locale.US, "%.1f", clamped)
        val cmd = "settings put global window_animation_scale $s && " +
            "settings put global transition_animation_scale $s && " +
            "settings put global animator_duration_scale $s"
        return runAndLog("Escala de Animação → ${s}x", cmd)
    }

    suspend fun setSystemRefreshRate(hz: Int): ShizukuCommandResult {
        val cmd = if (hz <= 0) {
            "settings delete system peak_refresh_rate; settings delete system min_refresh_rate"
        } else {
            val safeHz = hz.coerceIn(30, 240)
            "settings put system peak_refresh_rate $safeHz.0 && settings put system min_refresh_rate $safeHz.0"
        }
        return runAndLog(
            label = if (hz <= 0) "Refresh Rate → Auto" else "Refresh Rate → ${hz}Hz",
            command = cmd
        )
    }

    suspend fun readGfxPipelineDiagnostics(): ShizukuCommandResult {
        val pkg = safePackageName()
        val cmd = "dumpsys gfxinfo $pkg | grep -iE 'pipeline|total frames|janky frames|50th|90th|95th|99th|number missed' | head -n 24"
        val res = runAndLog("Diagnóstico GPU / Pipeline", cmd, refreshAfter = false)
        _state.update { prev ->
            prev.copy(snapshot = prev.snapshot.copy(gfxPipelineReport = res.stdout.ifBlank { res.stderr }))
        }
        return res
    }

    // ── Audio / Oboe / AAudio / Low-Latency Actions ────────────────────────

    suspend fun setAaudioMmapPolicy(policy: Int): ShizukuCommandResult {
        val p = policy.coerceIn(1, 3)
        val label = when (p) {
            1 -> "NEVER (1)"
            2 -> "AUTO (2)"
            else -> "ALWAYS (3)"
        }
        val cmd = "setprop aaudio.mmap_policy $p && getprop aaudio.mmap_policy"
        return runAndLog("AAudio MMAP → $label", cmd)
    }

    suspend fun setAaudioMmapExclusivePolicy(policy: Int): ShizukuCommandResult {
        val p = policy.coerceIn(1, 3)
        val label = when (p) {
            1 -> "NEVER (1)"
            2 -> "AUTO (2)"
            else -> "ALWAYS (3)"
        }
        val cmd = "setprop aaudio.mmap_exclusive_policy $p && getprop aaudio.mmap_exclusive_policy"
        return runAndLog("AAudio Exclusive → $label", cmd)
    }

    suspend fun setAaudioHwBurstMinUsec(usec: Int): ShizukuCommandResult {
        val safe = usec.coerceIn(500, 10_000)
        val cmd = "setprop aaudio.hw_burst_min_usec $safe && getprop aaudio.hw_burst_min_usec"
        return runAndLog("AAudio HW Burst → ${safe}µs", cmd)
    }

    suspend fun setAudioOffloadDisable(disabled: Boolean): ShizukuCommandResult {
        val v = if (disabled) "true" else "false"
        val cmd = "setprop audio.offload.disable $v && getprop audio.offload.disable"
        return runAndLog("Audio Offload Disable → $v", cmd)
    }

    suspend fun readAudioFlingerDump(): ShizukuCommandResult {
        val cmd = "dumpsys media.audio_flinger | head -n 48"
        val res = runAndLog("Dumpsys AudioFlinger", cmd, refreshAfter = false)
        _state.update { prev ->
            prev.copy(snapshot = prev.snapshot.copy(audioTelemetryReport = res.stdout.ifBlank { res.stderr }))
        }
        return res
    }

    suspend fun readAaudioDump(): ShizukuCommandResult {
        val cmd = "dumpsys media.aaudio | head -n 48"
        val res = runAndLog("Dumpsys AAudio / Oboe", cmd, refreshAfter = false)
        _state.update { prev ->
            prev.copy(snapshot = prev.snapshot.copy(audioTelemetryReport = res.stdout.ifBlank { res.stderr }))
        }
        return res
    }

    // ── Studio Performance / Power / Background Actions ────────────────────

    suspend fun setFixedPerformanceMode(enabled: Boolean): ShizukuCommandResult {
        val cmd = "cmd power set-fixed-performance-mode-enabled $enabled"
        return runAndLog("Performance Fixa CPU/GPU → ${if (enabled) "ON" else "OFF"}", cmd)
    }

    suspend fun setDozeWhitelist(exempt: Boolean): ShizukuCommandResult {
        val pkg = safePackageName()
        val op = if (exempt) "+$pkg" else "-$pkg"
        val cmd = "dumpsys deviceidle whitelist $op"
        return runAndLog(
            label = if (exempt) "Isentar do Doze (Audio Estável)" else "Restaurar Doze Padrão",
            command = cmd
        )
    }

    suspend fun grantStudioAppOps(): ShizukuCommandResult {
        val pkg = safePackageName()
        val cmd = "cmd appops set $pkg RUN_IN_BACKGROUND allow && " +
            "cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow && " +
            "cmd appops set $pkg WAKE_LOCK allow"
        return runAndLog("AppOps Estúdio (Background + WakeLock)", cmd)
    }

    suspend fun setStayOnMode(mode: String): ShizukuCommandResult {
        val safe = when (mode) {
            "true", "usb", "false" -> mode
            else -> "false"
        }
        return runAndLog("Tela Ativa ($safe)", "svc power stayon $safe")
    }

    suspend fun readCpuGovernorSnapshot(): ShizukuCommandResult {
        val cmd = "for f in /sys/devices/system/cpu/cpu[0-9]/cpufreq/scaling_governor; do " +
            "[ -r \"\$f\" ] && echo \"\$(basename \$(dirname \$(dirname \$f))): \$(cat \$f)\"; done; " +
            "dumpsys thermalservice 2>/dev/null | grep -iE 'Thermal Status|mStatus' | head -n 6"
        val res = runAndLog("CPU Governors & Thermal", cmd, refreshAfter = false)
        _state.update { prev ->
            prev.copy(snapshot = prev.snapshot.copy(audioTelemetryReport = res.stdout.ifBlank { res.stderr }))
        }
        return res
    }

    suspend fun restartSelfViaShizuku(): ShizukuCommandResult {
        val pkg = safePackageName()
        val cmd = "sh -c '(sleep 0.5; am force-stop $pkg; monkey -p $pkg -c android.intent.category.LAUNCHER 1) >/dev/null 2>&1 &'"
        return runAndLog("Reiniciar App (Aplicar HWUI)", cmd, refreshAfter = false)
    }
}
