package com.floatspace.app.overlay

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.floatspace.app.MainActivity
import com.floatspace.app.data.FloatLog
import com.floatspace.app.data.Prefs
import com.floatspace.app.data.Shizu
import com.floatspace.app.launch.FloatLauncher
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.min

/**
 * Sidebar di tepi layar + pengelola jendela mengambang.
 *
 * Jendela aplikasi dibuka lewat Shizuku (perintah `am start --windowingMode 5`), lalu posisi dan
 * ukurannya diatur dengan `am task resize`. FloatSpace menggambar bar kontrol (geser, minimalkan,
 * tutup) dan pegangan ukuran sebagai overlay di atas jendela itu. Jendela yang diminimalkan
 * dipindah ke luar layar dan diwakili bubble.
 */
class FloatService : Service() {
    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val sessions = mutableListOf<Session>()
    private var handleView: View? = null
    private var panelView: View? = null
    private var targetView: View? = null
    private var pendingOpens = 0

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        main.post { renderSidebar(); maybeStop() }
    }

    private class Session(val pkg: String, val label: String, val component: String) {
        var taskId = -1
        var bounds = Rect()
        var minimized = false
        var bar: View? = null
        var barLp: WindowManager.LayoutParams? = null
        var grip: View? = null
        var gripLp: WindowManager.LayoutParams? = null
        var bubble: View? = null
        var pending: Rect? = null
        var resizing = false
    }

    private data class TaskInfo(val id: Int, val mode: String?)

    // ---------------------------------------------------------------- siklus hidup

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "FloatSpace", NotificationManager.IMPORTANCE_MIN))
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        getSharedPreferences(Prefs.NAME, MODE_PRIVATE).registerOnSharedPreferenceChangeListener(prefListener)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                Prefs(this).updateSidebarOn(false)
                teardown()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_OPEN -> intent?.getStringExtra(EXTRA_PKG)?.let { openApp(it) }
        }
        renderSidebar()
        return START_STICKY
    }

    override fun onDestroy() {
        getSharedPreferences(Prefs.NAME, MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(prefListener)
        teardown()
        io.shutdown()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val stop = PendingIntent.getService(this, 1, Intent(this, FloatService::class.java).setAction(ACTION_STOP), flags)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_more)
            .setContentTitle("FloatSpace aktif")
            .setContentText("Sidebar dan jendela mengambang berjalan.")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), "Matikan", stop,
                ).build(),
            )
            .build()
    }

    private fun maybeStop() {
        if (pendingOpens == 0 && sessions.isEmpty() && !Prefs(this).sidebarOn) {
            teardown()
            stopSelf()
        }
    }

    private fun teardown() {
        removeSidebar()
        hideTarget()
        sessions.toList().forEach { removeBarAndGrip(it); removeBubble(it) }
        sessions.clear()
    }

    // ---------------------------------------------------------------- util

    private val density get() = resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    @Suppress("DEPRECATION")
    private fun screen(): Point {
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            return Point(b.width(), b.height())
        }
        val p = Point()
        wm.defaultDisplay.getRealSize(p)
        return p
    }

    private fun toast(msg: String) {
        main.post { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
    }

    private fun overlayLp(
        w: Int, h: Int, x: Int, y: Int,
        gravity: Int = Gravity.TOP or Gravity.START,
        watchOutside: Boolean = false,
    ): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (watchOutside) flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        return WindowManager.LayoutParams(
            w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT,
        ).apply {
            this.gravity = gravity
            this.x = x
            this.y = y
            if (Build.VERSION.SDK_INT >= 30) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun shape(color: Int, radius: Float, strokePx: Int = 0, strokeColor: Int = 0, oval: Boolean = false) =
        GradientDrawable().apply {
            if (oval) shape = GradientDrawable.OVAL else cornerRadius = radius
            setColor(color)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }

    private fun addView(v: View, lp: WindowManager.LayoutParams): Boolean =
        runCatching { wm.addView(v, lp) }.isSuccess

    private fun removeView(v: View?) {
        if (v != null) runCatching { wm.removeView(v) }
    }

    // ---------------------------------------------------------------- sidebar

    private fun removeSidebar() {
        removeView(panelView); panelView = null
        removeView(handleView); handleView = null
    }

    private fun renderSidebar() {
        removeSidebar()
        val p = Prefs(this)
        if (!p.sidebarOn || !Settings.canDrawOverlays(this)) return
        val left = p.sidebarSide == "left"
        val sc = screen()
        val handle = View(this).apply {
            val pill = shape(Color.parseColor("#99FFFFFF"), dp(3).toFloat())
            background = InsetDrawable(pill, if (left) 0 else dp(15), 0, if (left) dp(15) else 0, 0)
        }
        handle.setOnTouchListener(object : View.OnTouchListener {
            var downX = 0f
            var downY = 0f
            var opened = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; opened = false }
                    MotionEvent.ACTION_MOVE -> {
                        val inward = if (left) e.rawX - downX else downX - e.rawX
                        if (!opened && inward > dp(18)) { opened = true; showPanel() }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!opened && abs(e.rawX - downX) < dp(10) && abs(e.rawY - downY) < dp(10)) showPanel()
                    }
                }
                return true
            }
        })
        val lp = overlayLp(dp(20), dp(120), 0, (sc.y * 0.36f).toInt(), (if (left) Gravity.START else Gravity.END) or Gravity.TOP)
        if (addView(handle, lp)) handleView = handle
    }

    private fun hidePanel() {
        removeView(panelView); panelView = null
    }

    private fun showPanel() {
        if (panelView != null) return
        val p = Prefs(this)
        val left = p.sidebarSide == "left"
        val sc = screen()
        val pm = packageManager
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(6), dp(8), dp(6), dp(8))
        }
        var count = 0
        p.sidebarApps.forEach { pkg ->
            val icon = runCatching { pm.getApplicationIcon(pkg) }.getOrNull() ?: return@forEach
            val iv = ImageView(this).apply {
                setImageDrawable(icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setOnClickListener { hidePanel(); openApp(pkg) }
            }
            col.addView(iv, LinearLayout.LayoutParams(dp(46), dp(46)).apply { setMargins(0, dp(5), 0, dp(5)) })
            count++
        }
        val plus = TextView(this).apply {
            text = "+"
            setTextColor(Color.WHITE)
            textSize = 24f
            gravity = Gravity.CENTER
            background = shape(Color.parseColor("#33FFFFFF"), 0f, oval = true)
            setOnClickListener {
                hidePanel()
                startActivity(
                    Intent(this@FloatService, MainActivity::class.java)
                        .putExtra("open", "sidebar")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
        col.addView(plus, LinearLayout.LayoutParams(dp(46), dp(46)).apply { setMargins(0, dp(5), 0, dp(5)) })
        val root = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            background = shape(Color.parseColor("#EB151B24"), dp(24).toFloat(), dp(1), Color.parseColor("#33FFFFFF"))
            addView(col)
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) { hidePanel(); true } else false
            }
        }
        val contentH = (count + 1) * dp(56) + dp(16)
        val ph = min(contentH, (sc.y * 0.72f).toInt())
        val lp = overlayLp(dp(62), ph, dp(6), 0, (if (left) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL, watchOutside = true)
        if (addView(root, lp)) panelView = root
    }

    // ---------------------------------------------------------------- membuka jendela

    private fun initialBounds(index: Int): Rect {
        val sc = screen()
        val size = Prefs(this).windowSize.coerceIn(0, 2)
        val w = (sc.x * floatArrayOf(0.66f, 0.78f, 0.9f)[size]).toInt()
        val h = (sc.y * floatArrayOf(0.46f, 0.58f, 0.7f)[size]).toInt()
        val off = (index % 4) * dp(28)
        val left = ((sc.x - w) / 2 + off).coerceIn(0, sc.x - w)
        val top = (sc.y * 0.1f).toInt() + dp(34) + off
        return Rect(left, top, left + w, (top + h).coerceAtMost(sc.y - dp(40)))
    }

    private fun openApp(pkg: String) {
        val existing = sessions.firstOrNull { it.pkg == pkg }
        if (existing != null) {
            if (existing.minimized) restore(existing) else focus(existing)
            return
        }
        if (!Shizu.granted()) {
            FloatLauncher.launch(this, pkg, Prefs(this).windowSize)
                .onFailure { toast("Tidak bisa membuka aplikasi: " + (it.localizedMessage ?: "kesalahan")) }
            toast("Shizuku belum aktif. Jendela mungkin layar penuh. Atur di Setelan > Setup.")
            return
        }
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        val component = intent?.component?.flattenToShortString()
        if (component == null) {
            toast("Aplikasi ini tidak punya layar utama")
            return
        }
        val label = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
        val s = Session(pkg, label, component)
        s.bounds = initialBounds(sessions.size)
        pendingOpens++
        io.execute {
            Shizu.exec("am start -n $component --windowingMode 5")
            val task = waitForTask(pkg)
            if (task == null) {
                FloatLog.add("Jendela $pkg tidak ditemukan di daftar tugas")
                main.post {
                    pendingOpens--
                    toast("Aplikasi dibuka tapi jendelanya tidak terdeteksi. Lihat Log di Setup.")
                    maybeStop()
                }
                return@execute
            }
            if (task.mode != null && task.mode != "freeform") {
                FloatLog.add("Mode jendela = ${task.mode}, bukan freeform")
                main.post {
                    pendingOpens--
                    toast("Aplikasi terbuka, tapi bukan jendela mengambang (mode ${task.mode}). Cek langkah mode jendela bebas di Setup.")
                    maybeStop()
                }
                return@execute
            }
            s.taskId = task.id
            applyBounds(s, s.bounds)
            main.post {
                pendingOpens--
                sessions.add(s)
                addBar(s)
                addGrip(s)
            }
        }
    }

    private fun waitForTask(pkg: String): TaskInfo? {
        for (i in 0 until 6) {
            Thread.sleep(450)
            val t = findTask(pkg)
            if (t != null) return t
        }
        return null
    }

    private fun findTask(pkg: String): TaskInfo? {
        val dump = Shizu.exec("dumpsys activity recents", 12_000, log = false).out
        val header = Regex("""Task\{[0-9a-fA-F]+ #(\d+)""")
        val lines = dump.lines()
        val starts = lines.indices.filter { header.containsMatchIn(lines[it]) }
        for ((n, start) in starts.withIndex()) {
            val end = if (n + 1 < starts.size) starts[n + 1] else min(lines.size, start + 30)
            val block = lines.subList(start, end)
            val hit = block.any { it.contains("$pkg/") || it.contains(":$pkg ") || it.contains("=$pkg ") }
            if (!hit) continue
            val id = header.find(lines[start])?.groupValues?.get(1)?.toIntOrNull() ?: continue
            val mode = Regex("""mode=(\w+)""").find(lines[start])?.groupValues?.get(1)
            FloatLog.add("Tugas $pkg: id=$id mode=$mode")
            return TaskInfo(id, mode)
        }
        return null
    }

    private fun applyBounds(s: Session, r: Rect): Boolean {
        fun bad(out: String) = listOf("error", "exception", "unknown", "usage").any { out.contains(it, ignoreCase = true) }
        val first = Shizu.exec("am task resize ${s.taskId} ${r.left} ${r.top} ${r.right} ${r.bottom}")
        if (!bad(first.out)) return true
        val second = Shizu.exec("am task resize ${s.taskId} ${r.left},${r.top},${r.right},${r.bottom}")
        return !bad(second.out)
    }

    private fun requestResize(s: Session, r: Rect) {
        synchronized(s) {
            s.pending = Rect(r)
            if (s.resizing) return
            s.resizing = true
        }
        io.execute {
            while (true) {
                val next = synchronized(s) {
                    val n = s.pending
                    s.pending = null
                    if (n == null) s.resizing = false
                    n
                } ?: break
                applyBounds(s, next)
            }
        }
    }

    private fun focus(s: Session) {
        io.execute { Shizu.exec("am start -n ${s.component} --windowingMode 5") }
        requestResize(s, s.bounds)
    }

    // ---------------------------------------------------------------- bar kontrol dan pegangan ukuran

    private fun barButton(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 18f
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
    }

    private fun addBar(s: Session) {
        if (!Settings.canDrawOverlays(this)) return
        val barH = dp(34)
        val r = dp(14).toFloat()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setColor(Color.parseColor("#E6141B24"))
            }
            setPadding(dp(10), 0, 0, 0)
        }
        val iconView = ImageView(this).apply { runCatching { setImageDrawable(packageManager.getApplicationIcon(s.pkg)) } }
        root.addView(iconView, LinearLayout.LayoutParams(dp(20), dp(20)))
        val title = TextView(this).apply {
            text = s.label
            setTextColor(Color.WHITE)
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), 0)
        }
        root.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        root.addView(barButton("\u2013") { minimize(s) }, LinearLayout.LayoutParams(dp(42), ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(barButton("\u00D7") { close(s) }, LinearLayout.LayoutParams(dp(42), ViewGroup.LayoutParams.MATCH_PARENT))

        title.setOnTouchListener(object : View.OnTouchListener {
            var x0 = 0f
            var y0 = 0f
            var start = Rect()
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; start = Rect(s.bounds) }
                    MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                        val sc = screen()
                        val w = start.width()
                        val h = start.height()
                        val nl = (start.left + (e.rawX - x0)).toInt().coerceIn(-w + dp(80), sc.x - dp(80))
                        val nt = (start.top + (e.rawY - y0)).toInt().coerceIn(barH + dp(8), sc.y - dp(60))
                        s.bounds.set(nl, nt, nl + w, nt + h)
                        layoutOverlays(s)
                        requestResize(s, s.bounds)
                    }
                }
                return true
            }
        })
        val lp = overlayLp(s.bounds.width(), barH, s.bounds.left, s.bounds.top - barH)
        if (addView(root, lp)) { s.bar = root; s.barLp = lp }
    }

    private fun addGrip(s: Session) {
        if (!Settings.canDrawOverlays(this)) return
        val size = dp(26)
        val g = View(this).apply {
            background = shape(Color.parseColor("#66FFFFFF"), 0f, dp(2), Color.parseColor("#CCFFFFFF"), oval = true)
        }
        g.setOnTouchListener(object : View.OnTouchListener {
            var x0 = 0f
            var y0 = 0f
            var start = Rect()
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; start = Rect(s.bounds) }
                    MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                        val sc = screen()
                        val nr = (start.right + (e.rawX - x0)).toInt().coerceIn(start.left + dp(200), sc.x)
                        val nb = (start.bottom + (e.rawY - y0)).toInt().coerceIn(start.top + dp(260), sc.y)
                        s.bounds.set(start.left, start.top, nr, nb)
                        layoutOverlays(s)
                        requestResize(s, s.bounds)
                    }
                }
                return true
            }
        })
        val lp = overlayLp(size, size, s.bounds.right - dp(20), s.bounds.bottom - dp(20))
        if (addView(g, lp)) { s.grip = g; s.gripLp = lp }
    }

    private fun layoutOverlays(s: Session) {
        val barH = dp(34)
        s.barLp?.let { lp ->
            lp.x = s.bounds.left; lp.y = s.bounds.top - barH; lp.width = s.bounds.width()
            s.bar?.let { runCatching { wm.updateViewLayout(it, lp) } }
        }
        s.gripLp?.let { lp ->
            lp.x = s.bounds.right - dp(20); lp.y = s.bounds.bottom - dp(20)
            s.grip?.let { runCatching { wm.updateViewLayout(it, lp) } }
        }
    }

    private fun removeBarAndGrip(s: Session) {
        removeView(s.bar); s.bar = null; s.barLp = null
        removeView(s.grip); s.grip = null; s.gripLp = null
    }

    private fun removeBubble(s: Session) {
        removeView(s.bubble); s.bubble = null
    }

    // ---------------------------------------------------------------- minimalkan, pulihkan, tutup

    private fun minimize(s: Session) {
        if (s.minimized) return
        s.minimized = true
        removeBarAndGrip(s)
        val sc = screen()
        val off = Rect(s.bounds)
        off.offsetTo(sc.x + dp(24), s.bounds.top)
        requestResize(s, off)
        addBubble(s)
    }

    private fun restore(s: Session) {
        if (!s.minimized) return
        s.minimized = false
        removeBubble(s)
        io.execute { Shizu.exec("am start -n ${s.component} --windowingMode 5") }
        requestResize(s, s.bounds)
        addBar(s)
        addGrip(s)
    }

    private fun close(s: Session) {
        removeBarAndGrip(s)
        removeBubble(s)
        sessions.remove(s)
        io.execute { Shizu.exec("am force-stop ${s.pkg}") }
        maybeStop()
    }

    // ---------------------------------------------------------------- bubble untuk jendela yang diminimalkan

    private fun addBubble(s: Session) {
        if (!Settings.canDrawOverlays(this)) return
        val p = Prefs(this)
        val size = dp(when (p.bubbleSize) { 0 -> 44; 2 -> 68; else -> 56 })
        val circle = p.bubbleShape == "circle"
        val radius = dp(16).toFloat()
        val view = ImageView(this).apply {
            runCatching { setImageDrawable(packageManager.getApplicationIcon(s.pkg)) }
            scaleType = ImageView.ScaleType.FIT_CENTER
            val pad = dp(8)
            setPadding(pad, pad, pad, pad)
            background = shape(Color.parseColor("#1C2430"), radius, dp(2), Color.WHITE, oval = circle)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, outline: Outline) {
                    if (circle) outline.setOval(0, 0, v.width, v.height)
                    else outline.setRoundRect(0, 0, v.width, v.height, radius)
                }
            }
            elevation = dp(6).toFloat()
        }
        val sc = screen()
        val index = sessions.count { it.bubble != null }
        val lp = overlayLp(size, size, sc.x - size - dp(8), dp(140) + index * (size + dp(12)))
        view.setOnTouchListener(BubbleTouch(s, lp, size, p.snapToEdge))
        if (addView(view, lp)) s.bubble = view
    }

    private inner class BubbleTouch(
        private val s: Session,
        private val lp: WindowManager.LayoutParams,
        private val size: Int,
        private val snap: Boolean,
    ) : View.OnTouchListener {
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var moved = false

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val slop = dp(10)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!moved && (abs(dx) > slop || abs(dy) > slop)) { moved = true; showTarget() }
                    if (moved) {
                        lp.x = startX + dx.toInt()
                        lp.y = startY + dy.toInt()
                        runCatching { wm.updateViewLayout(v, lp) }
                        targetView?.scaleX = if (nearTarget()) 1.25f else 1f
                        targetView?.scaleY = if (nearTarget()) 1.25f else 1f
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val near = moved && nearTarget()
                    hideTarget()
                    when {
                        near -> close(s)
                        !moved -> { v.performClick(); restore(s) }
                        snap -> snapToEdge(v)
                    }
                }
                MotionEvent.ACTION_CANCEL -> hideTarget()
            }
            return true
        }

        private fun nearTarget(): Boolean {
            val sc = screen()
            val tx = sc.x / 2
            val ty = sc.y - dp(80)
            val bx = lp.x + size / 2
            val by = lp.y + size / 2
            val dx = (bx - tx).toLong()
            val dy = (by - ty).toLong()
            val limit = dp(90).toLong()
            return dx * dx + dy * dy < limit * limit
        }

        private fun snapToEdge(v: View) {
            val sc = screen()
            val target = if (lp.x + size / 2 < sc.x / 2) 0 else sc.x - size
            ValueAnimator.ofInt(lp.x, target).apply {
                duration = 180
                addUpdateListener {
                    lp.x = it.animatedValue as Int
                    runCatching { wm.updateViewLayout(v, lp) }
                }
                start()
            }
        }
    }

    private fun showTarget() {
        if (targetView != null) return
        val t = TextView(this).apply {
            text = "\u00D7"
            setTextColor(Color.WHITE)
            textSize = 28f
            gravity = Gravity.CENTER
            background = shape(Color.parseColor("#E6D93228"), 0f, oval = true)
        }
        val lp = overlayLp(dp(64), dp(64), 0, dp(48), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        if (addView(t, lp)) targetView = t
    }

    private fun hideTarget() {
        removeView(targetView); targetView = null
    }

    companion object {
        private const val CHANNEL = "floatspace_overlay"
        private const val NOTIF_ID = 1001
        private const val ACTION_STOP = "com.floatspace.app.action.STOP"
        private const val ACTION_OPEN = "com.floatspace.app.action.OPEN"
        private const val EXTRA_PKG = "pkg"

        fun start(context: Context) {
            context.startForegroundService(Intent(context, FloatService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatService::class.java))
        }

        fun open(context: Context, pkg: String) {
            context.startForegroundService(
                Intent(context, FloatService::class.java).setAction(ACTION_OPEN).putExtra(EXTRA_PKG, pkg),
            )
        }
    }
}
