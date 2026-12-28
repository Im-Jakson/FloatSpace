package com.floatspace.app.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.SurfaceTexture
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.hardware.display.DisplayManager
import android.os.Handler
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.floatspace.app.data.FloatLog
import com.floatspace.app.data.Prefs
import com.floatspace.app.data.Shizu
import java.util.concurrent.ExecutorService
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Tombol bergambar sederhana (tanpa file ikon). */
private class ToolIcon(context: Context, private val kind: Int) : View(context) {
    /** Hanya untuk tombol pegangan ukuran: true = pegangan disembunyikan (digambar dicoret). */
    var off = false
        set(v) { field = v; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density * 2f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2
        val cy = h / 2
        val r = min(w, h) * 0.22f
        when (kind) {
            0 -> c.drawPath(Path().apply { moveTo(cx + r * 0.5f, cy - r); lineTo(cx - r * 0.6f, cy); lineTo(cx + r * 0.5f, cy + r) }, paint)
            4 -> {
                c.drawArc(cx - r, cy - r, cx + r, cy + r, 30f, 280f, false, paint)
                val px = cx + r * 0.87f
                val py = cy + r * 0.5f
                c.drawLine(px, py, px + r * 0.6f, py - r * 0.1f, paint)
                c.drawLine(px, py, px + r * 0.05f, py - r * 0.65f, paint)
            }
            1 -> c.drawLine(cx - r, cy + r * 0.6f, cx + r, cy + r * 0.6f, paint)
            2 -> c.drawRoundRect(cx - r, cy - r, cx + r, cy + r, r * 0.3f, r * 0.3f, paint)
            5 -> {
                paint.alpha = if (off) 130 else 255
                c.drawLine(cx - r * 0.2f, cy + r, cx + r, cy - r * 0.2f, paint)
                c.drawLine(cx + r * 0.35f, cy + r, cx + r, cy + r * 0.35f, paint)
                if (off) { paint.alpha = 255; c.drawLine(cx - r, cy - r, cx + r, cy + r, paint) }
                paint.alpha = 255
            }
            else -> {
                c.drawLine(cx - r, cy - r, cx + r, cy + r, paint)
                c.drawLine(cx + r, cy - r, cx - r, cy + r, paint)
            }
        }
    }
}

/**
 * Jendela aplikasi yang digambar FloatSpace sendiri: isi aplikasi (di layar virtual) ditampilkan lewat
 * TextureView di dalam kartu bersudut bulat, tanpa bilah judul sistem. Handle di atas untuk memindah,
 * ketuk handle untuk toolbar, pegangan di sudut kanan bawah untuk mengubah ukuran.
 */
class ContainerWindow(
    private val ctx: Context,
    private val wm: WindowManager,
    private val main: Handler,
    private val io: ExecutorService,
    val pkg: String,
    private val component: String,
    private val listener: Listener,
    private val adoptId: Int = -1,
    private val adoptW: Int = 0,
    private val adoptH: Int = 0,
    private val adoptDpi: Int = 0,
) {
    interface Listener {
        fun onMinimize(w: ContainerWindow)
        fun onRotate(w: ContainerWindow)
        fun onOrientation(w: ContainerWindow, landscape: Boolean)
        fun onFullscreen(w: ContainerWindow)
        fun onClose(w: ContainerWindow)
        fun onFailed(w: ContainerWindow, reason: String)
    }

    private val density = ctx.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()
    private fun dp(v: Float) = v * density
    private val handleH = dp(40)
    private val radius = dp(18).toFloat()

    private var root: FrameLayout? = null
    private var lp: WindowManager.LayoutParams? = null
    private var texture: TextureView? = null
    private var surface: Surface? = null
    private var toolbar: View? = null
    private var pill: View? = null
    private var vd: VDisplay? = null
    @Volatile var lastTouch = 0L
    fun displayId(): Int? = vd?.id
    fun componentText(): String = component
    private var closed = false
    private var offscreen = false
    private var savedX = 0
    private var savedY = 0
    private var creating = false
    @Volatile private var frozen = false
    private val resizeRunnable = Runnable { applyResize() }

    val displayId: Int get() = vd?.id ?: -1

    private fun screen(): Point {
        val p = Point()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealSize(p)
        return p
    }

    private fun shape(color: Int, r: Float, stroke: Int = 0, strokeColor: Int = 0) = GradientDrawable().apply {
        cornerRadius = r
        setColor(color)
        if (stroke > 0) setStroke(stroke, strokeColor)
    }

    /** Tampilkan jendela. [contentW]/[contentH] = ukuran isi aplikasi dalam piksel. */
    fun show(contentW: Int, contentH: Int, x: Int, y: Int): Boolean {
        val rootView = FrameLayout(ctx)
        val card = FrameLayout(ctx).apply {
            background = shape(Color.BLACK, radius, dp(1), Color.parseColor("#44FFFFFF"))
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, radius) }
            }
        }
        val tv = TextureView(ctx).apply { isOpaque = false }
        texture = tv
        card.addView(tv, FrameLayout.LayoutParams(-1, -1))
        tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                val (vw, vh) = vdSize(w, h)
                st.setDefaultBufferSize(vw, vh)
                val sf = Surface(st)
                val old = surface
                surface = sf
                val d = vd
                if (d != null) {
                    // Gambar dibuat ulang oleh sistem (mis. setelah diminimalkan): sambungkan layar virtual ke permukaan baru.
                    io.execute { ContainerEngine.setSurface(d, sf); runCatching { old?.release() } }
                    return
                }
                startDisplay(sf, vw, vh)
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                val (vw, vh) = vdSize(w, h)
                st.setDefaultBufferSize(vw, vh)
                main.removeCallbacks(resizeRunnable)
                main.postDelayed(resizeRunnable, 180)
            }

            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                if (!closed && !frozen) vd?.let { d -> io.execute { ContainerEngine.setSurface(d, null) } }
                return true
            }

            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
        tv.setOnTouchListener { v, e ->
            val d = vd
            lastTouch = System.currentTimeMillis()
            if (!frozen && d != null && v.width > 0 && v.height > 0) {
                val c = MotionEvent.obtain(e)
                c.transform(Matrix().apply { setScale(d.w.toFloat() / v.width, d.h.toFloat() / v.height) })
                ContainerEngine.injectTouch(d, c)
            }
            true
        }
        rootView.addView(card, FrameLayout.LayoutParams(-1, -1).apply { topMargin = handleH })

        // handle + toolbar
        val handle = FrameLayout(ctx)
        val pillView = View(ctx).apply { background = shape(Color.parseColor("#E6FFFFFF"), dp(3).toFloat(), dp(1), Color.parseColor("#55000000")) }
        pill = pillView
        handle.addView(pillView, FrameLayout.LayoutParams(dp(56), dp(5), Gravity.CENTER or Gravity.BOTTOM).apply { bottomMargin = dp(8) })
        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = shape(Color.parseColor("#F01A1F27"), dp(20).toFloat(), dp(1), Color.parseColor("#33FFFFFF"))
            visibility = View.GONE
            fun btn(kind: Int, action: () -> Unit) {
                val b = ToolIcon(ctx, kind)
                b.setOnClickListener { action() }
                addView(b, LinearLayout.LayoutParams(dp(44), dp(34)))
            }
            btn(0) { back() }
            btn(4) { listener.onRotate(this@ContainerWindow) }
            val gb = ToolIcon(ctx, 5)
            gb.setOnClickListener { gripOn = !gripOn; gb.off = !gripOn; gripView?.visibility = if (gripOn) View.VISIBLE else View.GONE }
            addView(gb, LinearLayout.LayoutParams(dp(44), dp(34)))
            btn(1) { listener.onMinimize(this@ContainerWindow) }
            btn(2) { listener.onFullscreen(this@ContainerWindow) }
            btn(3) { listener.onClose(this@ContainerWindow) }
        }
        toolbar = bar
        handle.addView(bar, FrameLayout.LayoutParams(-2, dp(34), Gravity.CENTER or Gravity.BOTTOM).apply { bottomMargin = dp(3) })
        rootView.addView(handle, FrameLayout.LayoutParams(-1, handleH, Gravity.TOP))
        handle.setOnTouchListener(DragTouch())

        // pegangan ukuran: hanya sudut kanan bawah (bisa disembunyikan lewat toolbar); tidak ada area ubah ukuran lain
        val z = dp(16).toFloat()
        val grip = object : View(ctx) {
            private val pt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#B3FFFFFF"); style = Paint.Style.STROKE
                strokeWidth = dp(1.6f); strokeCap = Paint.Cap.ROUND
            }
            override fun onDraw(c: Canvas) {
                val w = width.toFloat(); val h = height.toFloat()
                c.drawLine(w * 0.35f, h * 0.9f, w * 0.9f, h * 0.35f, pt)
                c.drawLine(w * 0.6f, h * 0.9f, w * 0.9f, h * 0.6f, pt)
            }
        }
        rootView.addView(grip, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(4), dp(4)) })
        grip.setOnTouchListener(ResizeTouch(true, true))
        grip.visibility = if (gripOn) View.VISIBLE else View.GONE
        gripView = grip

        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        val params = WindowManager.LayoutParams(
            contentW, contentH + handleH, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
            if (Build.VERSION.SDK_INT >= 30) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        lp = params
        root = rootView
        val ok = runCatching { wm.addView(rootView, params) }.onFailure {
            FloatLog.add("Jendela kontainer gagal ditambahkan: " + it.javaClass.simpleName)
        }.isSuccess
        if (ok) popIn(rootView)
        return ok
    }

    /** Kedip kecil untuk menandai jendela yang sudah terbuka. */
    fun pulse() {
        val r = root ?: return
        if (offscreen) return
        r.animate().cancel()
        r.animate().scaleX(1.04f).scaleY(1.04f).setDuration(110).withEndAction {
            r.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
        }.start()
    }

    private fun popIn(v: View) {
        v.pivotX = (lp?.width ?: 0) / 2f
        v.pivotY = 0f
        v.alpha = 0f; v.scaleX = 0.88f; v.scaleY = 0.88f
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(190)
            .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
    }

    /** Muat ulang ukuran dan posisi (misalnya setelah layar diputar). */
    fun refit(x: Int, y: Int, contentW: Int, contentH: Int) {
        val p = lp ?: return
        val r = root ?: return
        p.width = contentW
        p.height = contentH + handleH
        p.x = if (offscreen) screen().x + dp(60) else x
        p.y = y
        savedX = x; savedY = y
        runCatching { wm.updateViewLayout(r, p) }
    }

    /**
     * Tutup dengan animasi singkat. Isi jendela dibekukan dulu (layar virtual dilepas dari jendela) supaya
     * tidak ada kedipan hitam; [onDone] dipanggil setelah layar virtual dilepas.
     */
    fun close(before: (() -> Unit)? = null, after: (() -> Unit)? = null) {
        val r = root
        if (closed || r == null) { release(before, after); return }
        // hentikan penerusan sentuhan dan bekukan gambar terakhir
        frozen = true
        r.animate().cancel()
        r.animate().alpha(0f).scaleX(0.92f).scaleY(0.92f).setDuration(170)
            .setInterpolator(android.view.animation.AccelerateInterpolator(1.2f))
            .withEndAction { release(before, after) }.start()
    }

    /**
     * Ukuran layar virtual: aplikasi melihat layar sebesar layar HP (kerapatan sama), dengan bentuk jendela.
     * Jendela hanya menampilkannya lebih kecil, jadi aplikasi bekerja seperti di layar penuh (tata letak,
     * resolusi siaran/rekam layar, dll tidak ikut mengecil).
     */
    private fun vdSize(w: Int, h: Int): Pair<Int, Int> {
        val dm = ctx.resources.displayMetrics
        val short = min(dm.widthPixels, dm.heightPixels).toFloat()
        var k = (short / max(1, min(w, h))).coerceIn(1f, 2.6f)
        val maxSide = 2560f
        if (max(w, h) * k > maxSide) k = maxSide / max(w, h)
        k = max(1f, k)
        return Pair((w * k).toInt() and 1.inv(), (h * k).toInt() and 1.inv())
    }

    private fun startDisplay(sf: Surface, w: Int, h: Int) {
        if (creating || vd != null) return
        creating = true
        if (adoptId >= 0) {
            // Layar virtual sudah ada di server (aplikasi sempat mati): sambungkan lagi gambarnya, tanpa meluncurkan ulang.
            io.execute {
                val d = VDisplay(adoptId, Unit, Unit, adoptW, adoptH, adoptDpi, true)
                creating = false
                if (closed) return@execute
                vd = d
                ContainerEngine.setSurface(d, sf)
                FloatLog.add("Kontainer $pkg: tersambung lagi ke layar $adoptId")
                main.post { watchRotation(adoptId); applyResize() }
            }
            return
        }
        val imeInside = Prefs(ctx).keyboardInside
        val dpi = ctx.resources.displayMetrics.densityDpi
        io.execute {
            FloatLog.add("Kontainer $pkg: buat layar virtual ${w}x$h")
            val d = ContainerEngine.create("FloatSpace-$pkg", w, h, dpi, sf)
            creating = false
            if (d == null) {
                main.post { if (!closed) listener.onFailed(this, "Layar virtual gagal dibuat") }
                return@execute
            }
            if (closed) { ContainerEngine.release(d); return@execute }
            vd = d
            if (imeInside) ContainerEngine.setImeLocal(d)
            main.post { watchRotation(d.id) }
            fun bad(r: com.floatspace.app.data.ShellResult) =
                r.code != 0 || r.out.contains("Error", true) || r.out.contains("Exception", true)
            var r = Shizu.exec("am start --display ${d.id} -n '$component'")
            if (bad(r)) FloatLog.add("Peluncuran di layar ${d.id} bermasalah")
            // Kalau belum tampil di layar virtual (aplikasi sudah jalan di layar utama), coba sebagai tugas baru.
            Thread { runCatching {
                Thread.sleep(2200)
                if (!closed && !onDisplay(d.id)) {
                    FloatLog.add("$pkg belum tampil di layar ${d.id}, coba sebagai tugas baru")
                    Shizu.exec("am start --display ${d.id} -f 0x18000000 -n '$component'")
                    Thread.sleep(2200)
                    FloatLog.add("Hasil: " + if (onDisplay(d.id)) "tampil" else "tetap tidak tampil")
                }
            } }.start()
        }
    }

    /** Apakah ada aktivitas aplikasi ini di layar virtual [id]? Kalau format dump tak dikenali, anggap ya. */
    private fun onDisplay(id: Int): Boolean {
        val out = Shizu.exec("dumpsys activity activities", timeoutMs = 9000, log = false).out
        val marks = Regex("Display #(\\d+)").findAll(out).toList()
        if (marks.isEmpty()) return true
        for ((i, m) in marks.withIndex()) {
            if (m.groupValues[1].toIntOrNull() != id) continue
            val end = if (i + 1 < marks.size) marks[i + 1].range.first else out.length
            return out.substring(m.range.first, end).contains("$pkg/")
        }
        return false
    }

    private fun applyResize() {
        val tv = texture ?: return
        val d = vd ?: return
        if (tv.width <= 0 || tv.height <= 0 || closed) return
        val (w, h) = vdSize(tv.width, tv.height)
        if (w == d.w && h == d.h) return
        val dpi = d.dpi
        io.execute { ContainerEngine.resize(d, w, h, dpi) }
    }

    private fun back() {
        val id = vd?.id ?: return
        io.execute { Shizu.exec("input -d $id keyevent 4", log = false) }
    }

    private fun toggleToolbar() {
        val bar = toolbar ?: return
        val show = bar.visibility != View.VISIBLE
        bar.visibility = if (show) View.VISIBLE else View.GONE
        pill?.visibility = if (show) View.INVISIBLE else View.VISIBLE
    }

    fun hideToolbar() {
        toolbar?.visibility = View.GONE
        pill?.visibility = View.VISIBLE
    }

    /** Minimalkan: pindahkan jendela ke luar layar, layar virtual tetap hidup. */
    fun moveOff() {
        val p = lp ?: return
        val r = root ?: return
        if (offscreen) return
        hideToolbar()
        savedX = p.x; savedY = p.y
        offscreen = true
        r.animate().alpha(0f).scaleX(0.5f).scaleY(0.5f).setDuration(150).withEndAction {
            if (offscreen) {
                p.x = screen().x + dp(60)
                runCatching { wm.updateViewLayout(r, p) }
            }
        }.start()
    }

    fun moveBack() {
        val p = lp ?: return
        val r = root ?: return
        if (!offscreen) return
        p.x = savedX; p.y = savedY
        offscreen = false
        r.animate().cancel()
        runCatching { wm.updateViewLayout(r, p) }
        popIn(r)
        // Setelah dipulihkan dari minimal, paksa layar virtual menggambar ulang ke permukaan (kalau tidak, bisa hitam).
        main.postDelayed({ refreshSurface() }, 250)
        main.postDelayed({ refreshSurface() }, 900)
    }

    /** Sambungkan ulang permukaan ke layar virtual supaya isinya digambar ulang. */
    fun refreshSurface() {
        if (closed || offscreen) return
        val d = vd ?: return
        val sf = surface ?: return
        io.execute {
            if (closed || !sf.isValid) return@execute
            ContainerEngine.setSurface(d, null)
            Thread.sleep(60)
            if (!closed && sf.isValid) ContainerEngine.setSurface(d, sf)
        }
        texture?.invalidate()
    }

    /**
     * [before] jalan sebelum layar virtual dilepas (mis. mematikan aplikasi supaya tidak lompat ke layar utama),
     * [after] jalan sesudahnya.
     */
    private var dispListener: DisplayManager.DisplayListener? = null
    private var lastRot = 0

    /** Kalau aplikasi di dalam jendela minta landscape (atau kembali potret), jendela ikut berubah tanpa hilang. */
    private fun watchRotation(id: Int) {
        if (closed) return
        val dmgr = ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val l = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {}
            override fun onDisplayRemoved(displayId: Int) {}
            override fun onDisplayChanged(displayId: Int) {
                if (displayId != id || closed) return
                val rot = dmgr.getDisplay(id)?.rotation ?: return
                if (rot == lastRot) return
                lastRot = rot
                FloatLog.add("Layar $id berputar ke $rot")
                val land = rot == 1 || rot == 3
                val d = vd
                if (d != null) io.execute { ContainerEngine.freezeRotation(d, 0) }
                lastRot = 0
                listener.onOrientation(this@ContainerWindow, land)
            }
        }
        dispListener = l
        dmgr.registerDisplayListener(l, main)
    }

    private fun unwatchRotation() {
        val l = dispListener ?: return
        dispListener = null
        runCatching { (ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).unregisterDisplayListener(l) }
    }

    /** Lepas jendela tanpa melepas layar virtual yang ada di server, supaya aplikasi tetap jalan dan bisa disambung lagi. */
    fun detach() {
        val d = vd
        if (d == null || !d.remote) { release(); return }
        if (closed) return
        closed = true
        unwatchRotation()
        main.removeCallbacks(resizeRunnable)
        root?.let { v -> runCatching { wm.removeView(v) } }
        root = null
        val sf = surface
        io.execute {
            runCatching { ContainerEngine.setSurface(d, null) }
            runCatching { sf?.release() }
        }
        vd = null
    }

    fun release(before: (() -> Unit)? = null, after: (() -> Unit)? = null) {
        if (closed) { io.execute { before?.invoke(); after?.invoke() }; return }
        closed = true
        unwatchRotation()
        main.removeCallbacks(resizeRunnable)
        root?.let { v -> runCatching { wm.removeView(v) } }
        root = null
        val d = vd
        val sf = surface
        io.execute {
            runCatching { before?.invoke() }
            if (d != null) ContainerEngine.release(d)
            runCatching { sf?.release() }
            runCatching { after?.invoke() }
        }
        vd = null
    }

    private inner class DragTouch : View.OnTouchListener {
        private var dx = 0f
        private var dy = 0f
        private var sx = 0
        private var sy = 0
        private var moved = false

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val p = lp ?: return true
            val r = root ?: return true
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { dx = e.rawX; dy = e.rawY; sx = p.x; sy = p.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val mx = e.rawX - dx
                    val my = e.rawY - dy
                    if (!moved && (abs(mx) > dp(8) || abs(my) > dp(8))) moved = true
                    if (moved) {
                        val sc = screen()
                        p.x = (sx + mx).toInt().coerceIn(-p.width + dp(80), sc.x - dp(80))
                        p.y = (sy + my).toInt().coerceIn(0, max(0, sc.y - dp(60)))
                        runCatching { wm.updateViewLayout(r, p) }
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) toggleToolbar()
            }
            return true
        }
    }

    private var gripOn = true
    private var gripView: View? = null

    private inner class ResizeTouch(private val horiz: Boolean, private val vert: Boolean) : View.OnTouchListener {
        private var dx = 0f
        private var dy = 0f
        private var sw = 0
        private var sh = 0

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val p = lp ?: return true
            val r = root ?: return true
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { dx = e.rawX; dy = e.rawY; sw = p.width; sh = p.height }
                MotionEvent.ACTION_MOVE -> {
                    val sc = screen()
                    if (horiz) p.width = (sw + e.rawX - dx).toInt().let { max(min(dp(236), sc.x), min(it, sc.x)) }
                    if (vert) p.height = (sh + e.rawY - dy).toInt().let { max(min(handleH + dp(220), sc.y), min(it, sc.y)) }
                    runCatching { wm.updateViewLayout(r, p) }
                }
            }
            return true
        }
    }
}
