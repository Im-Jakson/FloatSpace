package com.floatspace.app.server

import android.app.ActivityManager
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

    @Volatile private var cb: IFloatCallback? = null
    private val taskDisplay = ConcurrentHashMap<Int, Int>()
    @Volatile private var touchId = -1
    @Volatile private var touchAt = 0L
    private var atm: Any? = null

    init {
        FloatLog.add("Server mulai: pid ${android.os.Process.myPid()}, uid ${android.os.Process.myUid()}")
        ContainerEngine.direct = true
        startWatching()
    }

    override fun setCallback(cb: IFloatCallback?) { this.cb = cb }

    // ---------------------------------------------------------------- pemantau tugas (seperti Mi-Freeform: ITaskStackListener)

    private val watcher = object : android.app.TaskStackListener() {
        override fun onTaskDisplayChanged(taskId: Int, newDisplayId: Int) = taskDisplayChanged(taskId, newDisplayId)
        override fun onTaskMovedToFront(taskInfo: ActivityManager.RunningTaskInfo) = movedToFront(taskInfo)
        override fun onTaskRemovalStarted(taskInfo: ActivityManager.RunningTaskInfo) = removalStarted(taskInfo)
        override fun onTaskRequestedOrientationChanged(taskId: Int, requestedOrientation: Int) = orientation(taskId, requestedOrientation)
        override fun onActivityRequestedOrientationChanged(taskId: Int, requestedOrientation: Int) = orientation(taskId, requestedOrientation)
    }

    private fun startWatching() {
        try {
            ContainerEngine.prepare()
            val a = ContainerEngine.systemStub("activity_task", "android.app.IActivityTaskManager")
            atm = a
            val m = a.javaClass.methods.first { it.name == "registerTaskStackListener" }
            m.invoke(a, watcher)
            FloatLog.add("Pemantau tugas aktif")
        } catch (t: Throwable) {
            FloatLog.add("Pemantau tugas gagal: " + t.javaClass.simpleName + " " + ((t.cause ?: t).localizedMessage ?: "").take(120))
        }
    }

    private fun moveTo(taskId: Int, display: Int): Boolean {
        val a = atm ?: return false
        val m = a.javaClass.methods.firstOrNull { it.name == "moveRootTaskToDisplay" && it.parameterTypes.size == 2 }
            ?: a.javaClass.methods.firstOrNull { it.name == "moveStackToDisplay" && it.parameterTypes.size == 2 }
            ?: return false
        return try {
            m.invoke(a, taskId, display)
            FloatLog.add("Tugas $taskId dipindah ke layar $display")
            true
        } catch (t: Throwable) {
            FloatLog.add("Pindah tugas $taskId gagal: " + t.javaClass.simpleName + " " + ((t.cause ?: t).localizedMessage ?: "").take(100))
            false
        }
    }

    private fun taskDisplayChanged(taskId: Int, newDisplayId: Int) {
        if (displays.containsKey(newDisplayId)) { taskDisplay[taskId] = newDisplayId; return }
        val old = taskDisplay[taskId] ?: return
        if (newDisplayId == 0 && displays.containsKey(old)) {
            FloatLog.add("Tugas $taskId keluar dari layar $old, dikembalikan")
            moveTo(taskId, old)
        }
    }

    private fun movedToFront(info: ActivityManager.RunningTaskInfo) {
        val tid = info.taskId
        val disp = try { ActivityManager.RunningTaskInfo::class.java.getField("displayId").getInt(info) } catch (_: Throwable) { -1 }
        if (displays.containsKey(disp)) { taskDisplay[tid] = disp; return }
        if (disp != 0 || taskDisplay.containsKey(tid)) return
        if (System.currentTimeMillis() - touchAt > 4000 || !displays.containsKey(touchId)) return
        val pkg = info.baseActivity?.packageName ?: return
        if (pkg == "com.floatspace.app" || pkg == "com.android.systemui" || pkg.contains("launcher") || pkg.contains("home")) return
        FloatLog.add("$pkg dibuka di layar utama setelah jendela disentuh, dipindah ke layar $touchId")
        if (moveTo(tid, touchId)) taskDisplay[tid] = touchId
    }

    private fun removalStarted(info: ActivityManager.RunningTaskInfo) {
        val d = taskDisplay.remove(info.taskId) ?: return
        if (displays.containsKey(d)) notify { it.onTaskGone(d) }
    }

    private fun orientation(taskId: Int, o: Int) {
        val d = taskDisplay[taskId] ?: return
        val land = o in intArrayOf(0, 6, 8, 11)
        val port = o in intArrayOf(1, 7, 9, 12)
        if (!land && !port) return
        FloatLog.add("Tugas $taskId di layar $d minta ${if (land) "landscape" else "potret"} ($o)")
        notify { it.onOrientation(d, land) }
    }

    private fun notify(block: (IFloatCallback) -> Unit) {
        val c = cb ?: return
        try { block(c) } catch (_: Throwable) { cb = null }
    }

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
        touchId = id
        touchAt = System.currentTimeMillis()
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
