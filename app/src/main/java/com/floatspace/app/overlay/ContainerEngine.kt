package com.floatspace.app.overlay

import android.os.Binder
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Parcel
import android.view.InputEvent
import android.view.MotionEvent
import android.view.Surface
import com.floatspace.app.data.FloatLog
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/** Satu layar virtual yang menampung satu aplikasi. */
class VDisplay(val id: Int, val callback: Any, val dm: Any, var w: Int, var h: Int, var dpi: Int, val remote: Boolean = false)

/**
 * Mesin jendela "kontainer": aplikasi dijalankan di layar virtual (dibuat dengan izin shell lewat
 * Shizuku), lalu gambarnya ditampilkan di jendela FloatSpace sendiri. Semua pemanggilan memakai
 * refleksi ke API tersembunyi Android dan dicatat di FloatLog supaya mudah dilacak.
 */
object ContainerEngine {
    private const val SHELL_PKG = "com.android.shell"

    private const val F_PUBLIC = 1
    private const val F_OWN_CONTENT_ONLY = 1 shl 3
    private const val F_SUPPORTS_TOUCH = 1 shl 6
    private const val F_DESTROY_ON_REMOVAL = 1 shl 8
    private const val F_TRUSTED = 1 shl 10
    private const val F_OWN_DISPLAY_GROUP = 1 shl 11
    private const val F_ALWAYS_UNLOCKED = 1 shl 12
    private const val F_OWN_FOCUS = 1 shl 14

    /** true saat berjalan di proses server (sudah izin shell, tidak perlu ShizukuBinderWrapper). */
    @Volatile var direct = false
    private var bypassed = false
    private var dmCache: Any? = null
    private var inputCache: Any? = null
    private var injectMethod: Method? = null
    private var setDisplayId: Method? = null

    private val inputThread = HandlerThread("fs-input").apply { start() }
    private val inputHandler = Handler(inputThread.looper)

    fun prepare() = bypass()

    /** Diisi FloatService; dipakai mode layar "ala Mi-Freeform" (layar virtual dibuat dengan API publik di proses aplikasi). */
    @Volatile var appCtx: android.content.Context? = null

    private fun createPublic(name: String, w: Int, h: Int, dpi: Int, surface: Surface): VDisplay? = try {
        val ctx = appCtx ?: throw IllegalStateException("konteks belum ada")
        val dmgr = ctx.getSystemService(android.content.Context.DISPLAY_SERVICE) as android.hardware.display.DisplayManager
        val vd = dmgr.createVirtualDisplay(name, w, h, dpi, null, android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION)
        if (vd == null) { FloatLog.add("Layar publik: createVirtualDisplay mengembalikan null"); null }
        else {
            vd.surface = surface
            val id = vd.display.displayId
            FloatLog.add("Layar virtual dibuat (mode publik): id $id (${w}x$h, ${dpi}dpi, flag PRESENTATION)")
            VDisplay(id, vd, Unit, w, h, dpi)
        }
    } catch (t: Throwable) {
        FloatLog.add("Layar publik gagal: " + describe(t)); null
    }

    fun systemStub(binderName: String, iface: String): Any = stubOf(binderName, iface)

    private fun bypass() {
        if (bypassed) return
        bypassed = true
        runCatching { HiddenApiBypass.addHiddenApiExemptions("L") }
            .onFailure { FloatLog.add("Hidden API bypass gagal: ${it.javaClass.simpleName}") }
    }

    private fun stubOf(binderName: String, iface: String): Any {
        val raw = SystemServiceHelper.getSystemService(binderName)
            ?: throw IllegalStateException("layanan $binderName tidak ditemukan")
        val wrapped = if (direct) raw else ShizukuBinderWrapper(raw)
        val stub = Class.forName("$iface\$Stub")
        return stub.getMethod("asInterface", IBinder::class.java).invoke(null, wrapped)!!
    }

    private fun dm(): Any = dmCache ?: stubOf("display", "android.hardware.display.IDisplayManager").also { dmCache = it }

    private fun unwrap(t: Throwable): Throwable = if (t is InvocationTargetException) (t.targetException ?: t) else t

    private fun describe(t: Throwable): String {
        val c = unwrap(t)
        return c.javaClass.simpleName + ": " + (c.localizedMessage ?: "").take(160)
    }

    private fun newCallback(): Any {
        val cls = Class.forName("android.hardware.display.IVirtualDisplayCallback")
        val binder = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                reply?.writeNoException()
                return true
            }
        }
        lateinit var proxy: Any
        proxy = Proxy.newProxyInstance(cls.classLoader, arrayOf(cls)) { _, m, args ->
            when (m.name) {
                "asBinder" -> binder
                "hashCode" -> System.identityHashCode(binder)
                "equals" -> args?.getOrNull(0) === proxy
                "toString" -> "FloatSpaceCallback"
                else -> null
            }
        }
        return proxy
    }

    private fun buildConfig(name: String, w: Int, h: Int, dpi: Int, flags: Int, surface: Surface): Any {
        val bCls = Class.forName("android.hardware.display.VirtualDisplayConfig\$Builder")
        val b = bCls.getConstructor(String::class.java, Int::class.java, Int::class.java, Int::class.java)
            .newInstance(name, w, h, dpi)
        bCls.getMethod("setFlags", Int::class.java).invoke(b, flags)
        bCls.getMethod("setSurface", Surface::class.java).invoke(b, surface)
        return bCls.getMethod("build").invoke(b)!!
    }

    /** Buat layar virtual. Jangan panggil dari thread utama. */
    fun createLocal(name: String, w: Int, h: Int, dpi: Int, surface: Surface): VDisplay? {
        return try {
            bypass()
            val dm = dm()
            val cb = newCallback()
            val methods = dm.javaClass.methods.filter { it.name == "createVirtualDisplay" }
            if (methods.isEmpty()) {
                FloatLog.add("createVirtualDisplay tidak ada di IDisplayManager")
                return null
            }
            val sets = listOf(
                F_PUBLIC or F_OWN_CONTENT_ONLY or F_SUPPORTS_TOUCH or F_DESTROY_ON_REMOVAL or F_TRUSTED or
                    F_OWN_DISPLAY_GROUP or F_ALWAYS_UNLOCKED or F_OWN_FOCUS,
                F_PUBLIC or F_OWN_CONTENT_ONLY or F_SUPPORTS_TOUCH or F_DESTROY_ON_REMOVAL or F_TRUSTED,
                F_PUBLIC or F_OWN_CONTENT_ONLY or F_SUPPORTS_TOUCH or F_DESTROY_ON_REMOVAL,
            )
            for ((i, flags) in sets.withIndex()) {
                for (m in methods) {
                    try {
                        FloatLog.add("Layar virtual: coba ${m.parameterTypes.joinToString { it.simpleName }} flag#$i")
                        val cfg = buildConfig(name, w, h, dpi, flags, surface)
                        val args = m.parameterTypes.map { t ->
                            when {
                                t.name.endsWith("VirtualDisplayConfig") -> cfg
                                t.name.endsWith("IVirtualDisplayCallback") -> cb
                                t.name.endsWith("IMediaProjection") -> null
                                t == String::class.java -> SHELL_PKG
                                else -> throw IllegalStateException("parameter tak dikenal: ${t.name}")
                            }
                        }.toTypedArray()
                        val id = m.invoke(dm, *args) as Int
                        if (id > 0) {
                            FloatLog.add("Layar virtual dibuat: id $id (${w}x$h, ${dpi}dpi, flag#$i)")
                            return VDisplay(id, cb, dm, w, h, dpi)
                        }
                        FloatLog.add("createVirtualDisplay mengembalikan $id")
                    } catch (t: Throwable) {
                        FloatLog.add("Layar virtual gagal: " + describe(t))
                    }
                }
            }
            null
        } catch (t: Throwable) {
            FloatLog.add("Mesin kontainer gagal: " + describe(t))
            null
        }
    }

    /**
     * Keyboard tampil di dalam layar virtual (ikut tergambar di jendela), bukan di bawah layar utama.
     * Memakai kebijakan IME layar "lokal". Mengembalikan true kalau berhasil.
     */
    fun setImeLocalLocal(vd: VDisplay): Boolean = try {
        bypass()
        val wmSvc = stubOf("window", "android.view.IWindowManager")
        val m = wmSvc.javaClass.methods.firstOrNull {
            it.name == "setDisplayImePolicy" && it.parameterTypes.size == 2
        } ?: throw NoSuchMethodException("setDisplayImePolicy")
        m.invoke(wmSvc, vd.id, 0)
        FloatLog.add("Keyboard layar ${vd.id}: kebijakan lokal aktif")
        true
    } catch (t: Throwable) {
        FloatLog.add("Keyboard lokal gagal: " + describe(t))
        false
    }

    /** Kunci rotasi layar virtual di [rotation] (0 = tegak) supaya isinya tidak diputar miring. */
    fun freezeRotationLocal(vd: VDisplay, rotation: Int): Boolean = try {
        bypass()
        val wmSvc = stubOf("window", "android.view.IWindowManager")
        val m = wmSvc.javaClass.methods.firstOrNull { it.name == "freezeDisplayRotation" }
            ?: throw NoSuchMethodException("freezeDisplayRotation")
        when (m.parameterTypes.size) {
            3 -> m.invoke(wmSvc, vd.id, rotation, "FloatSpace")
            2 -> m.invoke(wmSvc, vd.id, rotation)
            else -> m.invoke(wmSvc, rotation)
        }
        true
    } catch (t: Throwable) {
        FloatLog.add("Kunci rotasi gagal: " + describe(t))
        false
    }

    private fun call(vd: VDisplay, name: String, vararg extra: Any?): Boolean = try {
        val m = vd.dm.javaClass.methods.firstOrNull { it.name == name && it.parameterTypes.size == extra.size + 1 }
            ?: throw NoSuchMethodException(name)
        m.invoke(vd.dm, vd.callback, *extra)
        true
    } catch (t: Throwable) {
        FloatLog.add("$name gagal: " + describe(t))
        false
    }

    fun resizeLocal(vd: VDisplay, w: Int, h: Int, dpi: Int) {
        (vd.callback as? android.hardware.display.VirtualDisplay)?.let {
            runCatching { it.resize(w, h, dpi); vd.w = w; vd.h = h; vd.dpi = dpi }
                .onFailure { e -> FloatLog.add("resize publik gagal: " + describe(e)) }
            return
        }
        if (call(vd, "resizeVirtualDisplay", w, h, dpi)) { vd.w = w; vd.h = h; vd.dpi = dpi }
    }

    fun setSurfaceLocal(vd: VDisplay, surface: Surface?) {
        (vd.callback as? android.hardware.display.VirtualDisplay)?.let { runCatching { it.surface = surface }; return }
        call(vd, "setVirtualDisplaySurface", surface)
    }

    fun releaseLocal(vd: VDisplay) {
        (vd.callback as? android.hardware.display.VirtualDisplay)?.let {
            runCatching { it.release() }; FloatLog.add("Layar virtual ${vd.id} dilepas"); return
        }
        if (call(vd, "releaseVirtualDisplay")) FloatLog.add("Layar virtual ${vd.id} dilepas")
    }

    // ---------------------------------------------------------------- input

    private fun prepareInput(): Boolean {
        if (injectMethod != null) return true
        return try {
            bypass()
            val im = inputCache ?: stubOf("input", "android.hardware.input.IInputManager").also { inputCache = it }
            injectMethod = im.javaClass.methods.firstOrNull {
                it.name == "injectInputEvent" && it.parameterTypes.size == 2 &&
                    InputEvent::class.java.isAssignableFrom(it.parameterTypes[0])
            } ?: throw NoSuchMethodException("injectInputEvent(InputEvent,int)")
            setDisplayId = InputEvent::class.java.getMethod("setDisplayId", Int::class.java)
            true
        } catch (t: Throwable) {
            FloatLog.add("Input kontainer gagal disiapkan: " + describe(t))
            false
        }
    }

    private var inputErrors = 0

    /** Teruskan sentuhan (sudah dalam piksel layar virtual) ke layar virtual. [ev] akan didaur ulang. */
    fun injectTouchLocal(vd: VDisplay, ev: MotionEvent) {
        inputHandler.post {
            try {
                if (prepareInput()) {
                    setDisplayId!!.invoke(ev, vd.id)
                    val im = inputCache!!
                    injectMethod!!.invoke(im, ev, 0)
                }
            } catch (t: Throwable) {
                if (inputErrors++ < 3) FloatLog.add("Injeksi sentuhan gagal: " + describe(t))
            } finally {
                ev.recycle()
            }
        }
    }

    // ---------------------------------------------------------------- pintu masuk: server kalau ada, kalau tidak lokal

    private inline fun <T> viaServer(vd: VDisplay, fallback: T, block: (com.floatspace.app.server.IFloatServer) -> T): T {
        val s = com.floatspace.app.server.ServerLink.srv ?: return fallback
        return try { block(s) } catch (t: Throwable) { com.floatspace.app.server.ServerLink.lost(t); fallback }
    }

    fun create(name: String, w: Int, h: Int, dpi: Int, surface: Surface): VDisplay? {
        val pub = appCtx?.getSharedPreferences(com.floatspace.app.data.Prefs.NAME, android.content.Context.MODE_PRIVATE)
            ?.getBoolean("display_public", false) == true
        if (pub) {
            createPublic(name, w, h, dpi, surface)?.let { return it }
            FloatLog.add("Mode publik gagal, pakai mode server")
        }
        val s = com.floatspace.app.server.ServerLink.await(2500)
        if (s != null) {
            try {
                val id = s.create(name, w, h, dpi, surface)
                com.floatspace.app.server.ServerLink.pullLog()
                if (id > 0) return VDisplay(id, Unit, Unit, w, h, dpi, true)
                FloatLog.add("Server gagal membuat layar, pakai cara lokal")
            } catch (t: Throwable) {
                com.floatspace.app.server.ServerLink.lost(t)
            }
        } else {
            FloatLog.add("Server Shizuku belum tersambung, pakai cara lokal")
        }
        return createLocal(name, w, h, dpi, surface)
    }

    fun setImeLocal(vd: VDisplay): Boolean =
        if (!vd.remote) setImeLocalLocal(vd) else viaServer(vd, false) { it.imeLocal(vd.id) }

    fun freezeRotation(vd: VDisplay, rotation: Int): Boolean =
        if (!vd.remote) freezeRotationLocal(vd, rotation) else viaServer(vd, false) { it.freeze(vd.id, rotation) }

    fun resize(vd: VDisplay, w: Int, h: Int, dpi: Int) {
        if (!vd.remote) { resizeLocal(vd, w, h, dpi); return }
        viaServer(vd, Unit) { it.resize(vd.id, w, h, dpi); vd.w = w; vd.h = h; vd.dpi = dpi }
    }

    fun setSurface(vd: VDisplay, surface: Surface?) {
        if (!vd.remote) { setSurfaceLocal(vd, surface); return }
        viaServer(vd, Unit) { it.setSurface(vd.id, surface) }
    }

    fun release(vd: VDisplay) {
        if (!vd.remote) { releaseLocal(vd); return }
        viaServer(vd, Unit) { it.release(vd.id) }
        com.floatspace.app.server.ServerLink.pullLog()
    }

    fun injectTouch(vd: VDisplay, ev: MotionEvent) {
        if (!vd.remote) { injectTouchLocal(vd, ev); return }
        inputHandler.post {
            try {
                com.floatspace.app.server.ServerLink.srv?.touch(vd.id, ev)
            } catch (t: Throwable) {
                if (inputErrors++ < 3) FloatLog.add("Sentuhan ke server gagal: " + describe(t))
            } finally {
                ev.recycle()
            }
        }
    }
}
