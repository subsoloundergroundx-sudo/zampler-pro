package com.example.shizuku

import android.content.Context
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.Process
import androidx.annotation.Keep
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Privileged Shizuku UserService executed by Shizuku server under shell (UID 2000)
 * or root (UID 0). Intentionally avoids AIDL generation and UI dependencies.
 *
 * Wire contract:
 * - [TRANSACTION_EXEC]:    (cmd: String, timeoutMs: Int) -> (exitCode: Int, stdout: String, stderr: String)
 * - [TRANSACTION_GET_UID]: () -> (uid: Int)
 * - [TRANSACTION_DESTROY]: Shizuku server teardown code (16777115) -> exits daemon cleanly
 */
@Keep
class ShizukuShellService : Binder {

    @Suppress("unused")
    private val serviceContext: Context?

    @Keep
    constructor() : super() {
        this.serviceContext = null
    }

    @Keep
    constructor(context: Context) : super() {
        this.serviceContext = context
    }

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        return when (code) {
            TRANSACTION_DESTROY -> {
                reply?.writeNoException()
                // Shizuku does not kill the UserService process automatically on unbind/remove.
                exitProcess(0)
            }
            TRANSACTION_GET_UID -> {
                data.enforceInterface(DESCRIPTOR)
                reply?.writeNoException()
                reply?.writeInt(Process.myUid())
                true
            }
            TRANSACTION_EXEC -> {
                data.enforceInterface(DESCRIPTOR)
                val cmd = data.readString().orEmpty()
                val timeoutMs = data.readInt().coerceIn(500, 15_000)
                val res = executeShellCommand(cmd, timeoutMs.toLong())
                reply?.writeNoException()
                reply?.writeInt(res.exitCode)
                reply?.writeString(res.stdout)
                reply?.writeString(res.stderr)
                true
            }
            else -> super.onTransact(code, data, reply, flags)
        }
    }

    private data class ExecOutput(val exitCode: Int, val stdout: String, val stderr: String)

    private fun executeShellCommand(command: String, timeoutMs: Long): ExecOutput {
        if (command.isBlank()) {
            return ExecOutput(-1, "", "Empty command")
        }
        return try {
            val process = ProcessBuilder("sh", "-c", command).start()
            val outBuf = ByteArrayOutputStream()
            val errBuf = ByteArrayOutputStream()
            val outThread = Thread { readBounded(process.inputStream, outBuf, MAX_OUTPUT_BYTES) }
            val errThread = Thread { readBounded(process.errorStream, errBuf, MAX_OUTPUT_BYTES) }
            outThread.start()
            errThread.start()

            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                outThread.join(400)
                errThread.join(400)
                return ExecOutput(
                    exitCode = 124,
                    stdout = outBuf.toString(Charsets.UTF_8.name()),
                    stderr = "Timeout after ${timeoutMs}ms"
                )
            }
            outThread.join(600)
            errThread.join(600)
            ExecOutput(
                exitCode = process.exitValue(),
                stdout = outBuf.toString(Charsets.UTF_8.name()).trim(),
                stderr = errBuf.toString(Charsets.UTF_8.name()).trim()
            )
        } catch (t: Throwable) {
            ExecOutput(-2, "", t.message ?: t::class.java.simpleName)
        }
    }

    private fun readBounded(stream: InputStream, sink: ByteArrayOutputStream, maxBytes: Int) {
        val buf = ByteArray(1024)
        var total = 0
        try {
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                val remaining = maxBytes - total
                if (remaining > 0) {
                    val toWrite = minOf(read, remaining)
                    sink.write(buf, 0, toWrite)
                    total += toWrite
                }
            }
        } catch (_: Throwable) {
            // Stream closed on process termination.
        } finally {
            try {
                stream.close()
            } catch (_: Throwable) {
            }
        }
    }

    companion object {
        const val DESCRIPTOR = "com.example.shizuku.IShizukuShellService"
        const val TRANSACTION_EXEC = IBinder.FIRST_CALL_TRANSACTION
        const val TRANSACTION_GET_UID = IBinder.FIRST_CALL_TRANSACTION + 1
        // Required Shizuku UserService teardown transaction code (16777114 in AIDL -> 16777115 on wire).
        const val TRANSACTION_DESTROY = 16777115
        private const val MAX_OUTPUT_BYTES = 12 * 1024
    }
}
