package com.floatspace.app.server

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.IBinder
import com.floatspace.app.data.FloatLog
import com.floatspace.app.data.Shizu
import rikka.shizuku.Shizuku
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Sambungan dari aplikasi ke [FloatServer] (layanan pengguna Shizuku yang tetap hidup di luar aplikasi). */
object ServerLink {
    @Volatile var srv: IFloatServer? = null
    @Volatile private var latch = CountDownLatch(1)
    @Volatile private var binding = false
    private var appCtx: Context? = null
    var onConnected: (() -> Unit)? = null
    var onOrientation: ((Int, Boolean) -> Unit)? = null
    var onTaskGone: ((Int) -> Unit)? = null

    private val callback = object : IFloatCallback.Stub() {
        override fun onOrientation(displayId: Int, landscape: Boolean) { this@ServerLink.onOrientation?.invoke(displayId, landscape) }
        override fun onTaskGone(displayId: Int) { this@ServerLink.onTaskGone?.invoke(displayId) }
    }

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            srv = IFloatServer.Stub.asInterface(binder)
            runCatching { srv?.setCallback(callback) }
            binding = false
            FloatLog.add("Server Shizuku tersambung")
            latch.countDown()
            onConnected?.invoke()
        }

        override fun onServiceDisconnected(name: ComponentName) {
            srv = null
            binding = false
            latch = CountDownLatch(1)
            FloatLog.add("Server Shizuku terputus")
        }
    }

    fun connect(ctx: Context) {
        appCtx = ctx.applicationContext
        if (srv != null || binding) return
        if (!Shizu.granted()) return
        binding = true
        try {
            val ver = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode.toInt()
            val args = Shizuku.UserServiceArgs(ComponentName(ctx.packageName, FloatServer::class.java.name))
                .daemon(true)
                .processNameSuffix("server")
                .debuggable(false)
                .version(ver)
            Shizuku.bindUserService(args, conn)
            FloatLog.add("Menyambung ke server Shizuku")
        } catch (t: Throwable) {
            binding = false
            FloatLog.add("Server Shizuku gagal disambung: " + t.javaClass.simpleName + " " + (t.localizedMessage ?: "").take(120))
        }
    }

    /** Tunggu server tersambung (maksimal [ms]). Jangan dipanggil dari thread utama. */
    fun await(ms: Long): IFloatServer? {
        srv?.let { return it }
        appCtx?.let { connect(it) }
        runCatching { latch.await(ms, TimeUnit.MILLISECONDS) }
        return srv
    }

    fun lost(t: Throwable) {
        FloatLog.add("Server Shizuku bermasalah: " + t.javaClass.simpleName + " " + (t.localizedMessage ?: "").take(100))
        if (t is android.os.DeadObjectException || !(srv?.asBinder()?.pingBinder() ?: false)) srv = null
    }

    fun pullLog() {
        val s = srv ?: return
        runCatching {
            s.takeLog().lines().filter { it.isNotBlank() }.forEach { FloatLog.add("[server] $it") }
        }
    }
}
