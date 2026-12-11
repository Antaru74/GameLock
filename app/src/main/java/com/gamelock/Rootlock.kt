package com.gamelock

import java.io.BufferedWriter
import java.io.OutputStreamWriter

class RootLock(private val apkPath: String) {
    private var proc: Process? = null
    private var writer: BufferedWriter? = null
    @Volatile var ready = false

    fun start(): Boolean {
        if (proc != null) return true
        return try {
            val p = Runtime.getRuntime().exec(arrayOf("su"))
            proc = p
            writer = BufferedWriter(OutputStreamWriter(p.outputStream))
            Thread {
                try {
                    p.inputStream.bufferedReader().forEachLine {
                        if (it.contains("READY")) ready = true
                    }
                } catch (_: Exception) {}
            }.start()
            send("CLASSPATH=$apkPath app_process --nice-name=gamelock /system/bin com.gamelock.helper.LockDaemon")
            true
        } catch (e: Exception) { false }
    }

    fun send(cmd: String) {
        try { writer?.write(cmd + "\n"); writer?.flush() } catch (_: Exception) {}
    }
    fun gesture(on: Boolean) = send(if (on) "g1" else "g0")
    fun statusBar(on: Boolean) = send(if (on) "s1" else "s0")
    fun stop() {
        send("exit")
        try { proc?.destroy() } catch (_: Exception) {}
        proc = null; writer = null; ready = false
    }
}
