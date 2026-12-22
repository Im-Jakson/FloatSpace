package com.floatspace.app.server

import android.view.MotionEvent
import android.view.Surface
import com.floatspace.app.data.FloatLog
import com.floatspace.app.overlay.ContainerEngine
import com.floatspace.app.overlay.VDisplay
import java.util.concurrent.ConcurrentHashMap

/**
 * Mesin jendela yang berjalan di proses terpisah (izin shell, dijalankan Shizuku). Layar virtual dimiliki
 * proses ini, jadi tetap hidup walau aplikasi FloatSpace dihapus dari recents atau dimatikan sistem.
 */
class FloatServer : IFloatServer.Stub() {
    private val displays = ConcurrentHashMap<Int, VDisplay>()
    private val names = ConcurrentHashMap<Int, String>()

    init { ContainerEngine.direct = true }

    override fun destroy() {
        displays.values.forEach { runCatching { ContainerEngine.releaseLocal(it) } }
        displays.clear()
        System.exit(0)
    }

    override fun create(name: String, w: Int, h: Int, dpi: Int, surface: Surface?): Int {
        if (surface == null) return -1
        val d = ContainerEngine.createLocal(name, w, h, dpi, surface) ?: return -1
        displays[d.id] = d
        names[d.id] = name
        return d.id
    }

    override fun setSurface(id: Int, surface: Surface?) {
        displays[id]?.let { ContainerEngine.setSurfaceLocal(it, surface) }
    }

    override fun resize(id: Int, w: Int, h: Int, dpi: Int) {
        displays[id]?.let { ContainerEngine.resizeLocal(it, w, h, dpi) }
    }

    override fun release(id: Int) {
        val d = displays.remove(id) ?: return
        names.remove(id)
        ContainerEngine.releaseLocal(d)
    }

    override fun touch(id: Int, ev: MotionEvent?) {
        if (ev == null) return
        val d = displays[id]
        if (d == null) { ev.recycle(); return }
        ContainerEngine.injectTouchLocal(d, ev)
    }

    override fun imeLocal(id: Int): Boolean = displays[id]?.let { ContainerEngine.setImeLocalLocal(it) } ?: false

    override fun freeze(id: Int, rotation: Int): Boolean =
        displays[id]?.let { ContainerEngine.freezeRotationLocal(it, rotation) } ?: false

    override fun list(): String =
        displays.values.joinToString("\n") { "${it.id}|${names[it.id] ?: ""}|${it.w}|${it.h}|${it.dpi}" }

    override fun takeLog(): String {
        val s = FloatLog.dump()
        FloatLog.clear()
        return s
    }
}
