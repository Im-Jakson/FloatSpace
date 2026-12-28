package com.floatspace.app.data

import android.content.Context
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Catatan singkat perintah dan hasilnya, ditampilkan di Setup supaya mudah dilaporkan kalau ada masalah. */
object FloatLog {
    private val lines = ArrayDeque<String>()

    @Synchronized
    fun add(text: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        lines.addLast("$time $text")
        while (lines.size > 120) lines.removeFirst()
    }

    @Synchronized
    fun dump(): String = lines.joinToString("\n")

    @Synchronized
    fun clear() = lines.clear()
}

data class ShellResult(val code: Int, val out: String)

/** Jembatan ke Shizuku: menjalankan perintah shell dengan izin shell lewat Shizuku. */
object Shizu {
    const val PACKAGE = "moe.shizuku.privileged.api"
    private const val REQUEST_CODE = 4201

    fun installed(context: Context): Boolean =
        runCatching { context.packageManager.getPackageInfo(PACKAGE, 0); true }.getOrDefault(false)

    fun running(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun granted(): Boolean = runCatching {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun requestPermission() {
        runCatching { Shizuku.requestPermission(REQUEST_CODE) }
    }

    /** Jalankan perintah lewat `sh -c`. Jangan panggil dari thread utama. */
    fun exec(cmd: String, timeoutMs: Long = 10_000, log: Boolean = true): ShellResult {
        if (log) FloatLog.add("$ " + cmd.take(180))
        return try {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java,
            )
            method.isAccessible = true
            val process = method.invoke(null, arrayOf("sh", "-c", "$cmd 2>&1"), null, null) as Process
            val out = StringBuilder()
            val reader = Thread { runCatching { process.inputStream.bufferedReader().forEachLine { out.appendLine(it) } } }
            reader.start()
            val exit = intArrayOf(-3)
            val waiter = Thread { exit[0] = runCatching { process.waitFor() }.getOrDefault(-1) }
            waiter.start()
            waiter.join(timeoutMs)
            val finished = !waiter.isAlive
            if (!finished) runCatching { process.destroy() }
            reader.join(1500)
            val code = if (finished) exit[0] else -2
            val text = out.toString()
            if (log) FloatLog.add("-> kode $code " + text.trim().take(300).replace('\n', ' '))
            ShellResult(code, text)
        } catch (t: Throwable) {
            val cause = t.cause ?: t
            val msg = "Gagal: " + (cause.localizedMessage ?: cause.javaClass.simpleName)
            if (log) FloatLog.add(msg)
            ShellResult(-1, msg)
        }
    }
}
