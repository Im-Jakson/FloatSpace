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
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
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
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Sidebar di tepi layar + pengelola jendela mengambang.
 *
 * Jendela aplikasi dibuka lewat Shizuku (`am start --windowingMode 5`), lalu posisi dan ukurannya
 * diatur dengan `am task resize`. FloatSpace menggambar handle ala Samsung (geser untuk memindah,
 * ketuk untuk toolbar) dan pegangan ukuran sebagai overlay. Status jendela dipantau berkala:
 * kalau diminimalkan lewat tombol sistem, bubble muncul; kalau ditutup, overlay dilepas.
 */
class FloatService : Service() {
    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val poller: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()
    private val sessions = CopyOnWriteArrayList<Session>()
    private var handleView: View? = null
    private var handleLp: WindowManager.LayoutParams? = null
    private var panelView: View? = null
    private var targetView: View? = null
    private var pendingOpens = 0
    private var stopping = false

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        main.post { renderSidebar(); maybeStop() }
    }

    private class Session(val pkg: String, val label: String, val component: String) {
        var taskId = -1
        var bounds = Rect()
        var minimized = false
        var systemMin = false
        var missing = 0
        var dragging = false
        var lastChange = SystemClock.uptimeMillis()
        var pill: View? = null
        var pillLp: WindowManager.LayoutParams? = null
        var toolbar: View? = null
        var toolbarLp: WindowManager.LayoutParams? = null
        var grip: View? = null
        var gripLp: WindowManager.LayoutParams? = null
        var bubble: View? = null
        var pending: Rect? = null
        var resizing = false
        var cw: ContainerWindow? = null
        var landscape = false
    }

    private data class TaskBlock(val id: Int, val mode: String?, val visible: Boolean?, val text: String, val bounds: Rect?)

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
        poller.scheduleWithFixedDelay({
            try { pollTasks() } catch (t: Throwable) { FloatLog.add("Poll gagal: " + t.javaClass.simpleName) }
        }, 2000, 1500, TimeUnit.MILLISECONDS)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopping = true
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

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        FloatLog.add("Aplikasi dihapus dari recents, sidebar dijaga tetap hidup")
        if (Prefs(this).sidebarOn) {
            runCatching { startForegroundService(Intent(this, FloatService::class.java)) }
            RestartReceiver.schedule(this, 1500)
        }
    }

    override fun onDestroy() {
        if (!stopping && Prefs(this).sidebarOn) RestartReceiver.schedule(this, 1500)
        getSharedPreferences(Prefs.NAME, MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(prefListener)
        teardown()
        poller.shutdownNow()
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
        sessions.toList().forEach { removeOverlays(it); removeBubble(it); it.cw?.release() }
        sessions.clear()
    }

    // ---------------------------------------------------------------- util

    /** Persen keburaman (15-100) jadi byte alfa 0-255. */
    private fun opacityByte(pct: Int, scale: Float): Int = (pct.coerceIn(15, 100) * 2.55f * scale).toInt().coerceIn(0, 255)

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

    private fun touch(s: Session) { s.lastChange = SystemClock.uptimeMillis() }

    // ---------------------------------------------------------------- sidebar

    private fun removeSidebar() {
        removeView(panelView); panelView = null
        removeView(handleView); handleView = null; handleLp = null
    }

    /** Handle: garis tipis di tepi layar dengan area sentuh lebar. Geser vertikal untuk memindah, ketuk atau geser ke dalam untuk membuka. */
    private fun renderSidebar() {
        removeSidebar()
        val p = Prefs(this)
        if (!p.sidebarOn || !Settings.canDrawOverlays(this)) return
        val left = p.sidebarSide == "left"
        val sc = screen()
        val zoneW = dp(32)
        val zoneH = dp(110)
        val zone = FrameLayout(this)
        val rt = dp(10).toFloat()
        val tabRadii = if (left) floatArrayOf(0f, 0f, rt, rt, rt, rt, 0f, 0f) else floatArrayOf(rt, rt, 0f, 0f, 0f, 0f, rt, rt)
        val tab = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                cornerRadii = tabRadii
                setColor(Color.parseColor(String.format("#%02X222733", opacityByte(Prefs(this@FloatService).sidebarOpacity, 0.8f))))
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
        }
        tab.addView(
            View(this).apply { background = shape(Color.parseColor("#CCFFFFFF"), dp(2).toFloat()) },
            FrameLayout.LayoutParams(dp(3), dp(24), Gravity.CENTER),
        )
        zone.addView(
            tab,
            FrameLayout.LayoutParams(dp(13), dp(64), (if (left) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL),
        )
        val startY = (p.sidebarY * sc.y).toInt().coerceIn(dp(24), max(dp(24), sc.y - zoneH - dp(24)))
        val lp = overlayLp(zoneW, zoneH, 0, startY, (if (left) Gravity.START else Gravity.END) or Gravity.TOP)
        zone.setOnTouchListener(object : View.OnTouchListener {
            var downX = 0f
            var downY = 0f
            var baseY = 0
            var dragging = false
            var opened = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX; downY = e.rawY; baseY = lp.y; dragging = false; opened = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        val inward = if (left) dx else -dx
                        if (!dragging && !opened && abs(dy) > dp(8) && abs(dy) > abs(dx)) dragging = true
                        if (dragging) {
                            val s2 = screen()
                            lp.y = (baseY + dy).toInt().coerceIn(dp(24), max(dp(24), s2.y - zoneH - dp(24)))
                            runCatching { wm.updateViewLayout(v, lp) }
                        } else if (!opened && inward > dp(14)) {
                            opened = true
                            showPanel()
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (dragging) {
                            Prefs(this@FloatService).updateSidebarY(lp.y.toFloat() / screen().y)
                        } else if (!opened && abs(e.rawX - downX) < dp(10) && abs(e.rawY - downY) < dp(10)) {
                            showPanel()
                        }
                    }
                }
                return true
            }
        })
        if (addView(zone, lp)) { handleView = zone; handleLp = lp }
    }

    private fun hidePanel() {
        removeView(panelView); panelView = null
        handleView?.visibility = View.VISIBLE
    }

    /** Kartu gelap bersudut bulat dengan tombol aplikasi bulat (gaya Game Space), hanya untuk aplikasi mengambang. */
    private fun showPanel() {
        if (panelView != null) return
        val p = Prefs(this)
        val left = p.sidebarSide == "left"
        val sc = screen()
        val pm = packageManager
        val circle = dp(intArrayOf(44, 52, 60)[p.sidebarSize.coerceIn(0, 2)])
        val cell = circle + dp(18)
        val cols = 3
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(6), dp(10), dp(10))
        }
        col.addView(
            TextView(this).apply {
                text = "Jendela mengambang"
                setTextColor(Color.parseColor("#9AA3B2"))
                textSize = 11f
                setPadding(dp(4), dp(4), 0, dp(8))
            },
        )
        fun makeItem(iconView: View, label: String, onClick: () -> Unit): View {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setOnClickListener { onClick() }
            }
            val disc = FrameLayout(this).apply {
                background = shape(Color.parseColor(String.format("#%02X2B313D", opacityByte(p.sidebarOpacity, 1f))), 0f, oval = true)
                clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(v: View, o: Outline) { o.setOval(0, 0, v.width, v.height) }
                }
            }
            val pad = circle / 6
            disc.addView(iconView, FrameLayout.LayoutParams(-1, -1).apply { setMargins(pad, pad, pad, pad) })
            box.addView(disc, LinearLayout.LayoutParams(circle, circle))
            box.addView(
                TextView(this).apply {
                    text = label
                    setTextColor(Color.parseColor("#D7DCE5"))
                    textSize = 9.5f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                },
                LinearLayout.LayoutParams(cell, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(3) },
            )
            return box
        }
        val items = ArrayList<View>()
        p.sidebarApps.forEach { pkg ->
            val icon = runCatching { pm.getApplicationIcon(pkg) }.getOrNull() ?: return@forEach
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
            val iv = ImageView(this).apply { setImageDrawable(icon); scaleType = ImageView.ScaleType.FIT_CENTER }
            items.add(makeItem(iv, label) { hidePanel(); openApp(pkg) })
        }
        val plus = TextView(this).apply {
            text = "+"
            setTextColor(Color.WHITE)
            textSize = 24f
            gravity = Gravity.CENTER
        }
        items.add(
            makeItem(plus, "Tambah") {
                hidePanel()
                startActivity(
                    Intent(this, MainActivity::class.java).putExtra("open", "sidebar").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            },
        )
        var rows = 0
        items.chunked(cols).forEach { chunk ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            chunk.forEach { row.addView(it, LinearLayout.LayoutParams(cell, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }) }
            col.addView(row)
            rows++
        }
        val r = dp(22).toFloat()
        val root = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            background = shape(Color.parseColor(String.format("#%02X191D26", opacityByte(p.sidebarOpacity, 1f))), r, dp(1), Color.parseColor("#33FFFFFF"))
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, r) }
            }
            elevation = dp(10).toFloat()
            addView(col)
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) { hidePanel(); true } else false
            }
        }
        val panelW = cell * cols + dp(20)
        val contentH = dp(34) + rows * (circle + dp(34)) + dp(10)
        val ph = min(contentH, (sc.y * 0.72f).toInt())
        val handleCenter = (handleLp?.y ?: (sc.y * 0.36f).toInt()) + dp(55)
        val top = (handleCenter - ph / 2).coerceIn(dp(24), max(dp(24), sc.y - ph - dp(24)))
        val lp = overlayLp(panelW, ph, dp(10), top, (if (left) Gravity.START else Gravity.END) or Gravity.TOP, watchOutside = true)
        if (addView(root, lp)) {
            panelView = root
            handleView?.visibility = View.INVISIBLE
            root.pivotX = if (left) 0f else panelW.toFloat()
            root.pivotY = ph / 2f
            root.scaleX = 0.7f; root.scaleY = 0.7f; root.alpha = 0f
            root.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(160).start()
        }
    }

    // ---------------------------------------------------------------- membuka jendela

    private fun initialBounds(index: Int): Rect {
        val sc = screen()
        val size = Prefs(this).windowSize.coerceIn(0, 2)
        val w = (sc.x * floatArrayOf(0.66f, 0.78f, 0.9f)[size]).toInt()
        val h = (sc.y * floatArrayOf(0.46f, 0.58f, 0.7f)[size]).toInt()
        val off = (index % 4) * dp(28)
        val left = ((sc.x - w) / 2 + off).coerceIn(0, sc.x - w)
        val top = (sc.y * 0.1f).toInt() + dp(70) + off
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
        openContainer(s)
    }

    private val containerListener = object : ContainerWindow.Listener {
        private fun find(w: ContainerWindow) = sessions.firstOrNull { it.cw === w }
        override fun onMinimize(w: ContainerWindow) { find(w)?.let { minimize(it) } }
        override fun onClose(w: ContainerWindow) { find(w)?.let { close(it) } }
        override fun onRotate(w: ContainerWindow) {
            val s = find(w) ?: return
            s.landscape = !s.landscape
            val r = fit(screen(), sessions.indexOf(s), s.landscape)
            w.refit(r.left, r.top, r.width(), r.height())
        }
        override fun onFullscreen(w: ContainerWindow) {
            val s = find(w) ?: return
            w.close()
            sessions.remove(s)
            io.execute {
                Thread.sleep(500)
                Shizu.exec("am start -n ${s.component}")
            }
            maybeStop()
        }
        override fun onFailed(w: ContainerWindow, reason: String) {
            FloatLog.add("Kontainer gagal: $reason")
            find(w)?.let { sessions.remove(it) }
            w.release()
            toast("Mode kontainer gagal: $reason. Buka Setup > Log lalu kirim ke Claude, atau pilih mode Sistem di Setelan.")
            maybeStop()
        }
    }

    /** Aplikasi yang mewajibkan layar mendatar (umumnya game). */
    private fun needsLandscape(component: String): Boolean = runCatching {
        val cn = android.content.ComponentName.unflattenFromString(component)!!
        packageManager.getActivityInfo(cn, 0).screenOrientation in intArrayOf(0, 6, 8, 11)
    }.getOrDefault(false)

    /** Ukuran dan posisi isi jendela (piksel). Jendela mendatar untuk game, tegak untuk aplikasi biasa. */
    private fun fit(sc: Point, index: Int, win: Boolean): Rect {
        val size = Prefs(this).windowSize.coerceIn(0, 2)
        val phoneLand = sc.x > sc.y
        val aspect = if (win) 16f / 9f else 0.62f
        val fh = when {
            phoneLand -> floatArrayOf(0.70f, 0.80f, 0.88f)
            win -> floatArrayOf(0.26f, 0.30f, 0.34f)
            else -> floatArrayOf(0.46f, 0.58f, 0.70f)
        }[size]
        var h = (sc.y * fh).toInt()
        var w = (h * aspect).toInt()
        val maxW = (sc.x * 0.94f).toInt()
        val maxH = if (phoneLand) sc.y - dp(60) else sc.y - dp(120)
        if (w > maxW) { w = maxW; h = (w / aspect).toInt() }
        if (h > maxH) { h = maxH; w = (h * aspect).toInt() }
        if (w < dp(236)) w = min(dp(236), maxW)
        val off = (index % 4) * dp(28)
        val x = ((sc.x - w) / 2 + off).coerceIn(0, max(0, sc.x - w))
        val y0 = if (phoneLand) dp(30) else (sc.y * 0.08f).toInt() + dp(40)
        val y = (y0 + off).coerceIn(0, max(0, sc.y - h - dp(60)))
        return Rect(x, y, x + w, y + h)
    }

    private fun openContainer(s: Session) {
        s.landscape = needsLandscape(s.component)
        val r = fit(screen(), sessions.size, s.landscape)
        val cw = ContainerWindow(this, wm, main, io, s.pkg, s.component, containerListener)
        s.cw = cw
        FloatLog.add("Buka ${s.pkg} dalam kontainer ${r.width()}x${r.height()}")
        if (cw.show(r.width(), r.height(), r.left, r.top)) {
            touch(s)
            sessions.add(s)
        } else {
            toast("Jendela kontainer tidak bisa ditampilkan. Pastikan izin tampil di atas aplikasi lain aktif.")
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        main.postDelayed({
            val sc = screen()
            FloatLog.add("Layar berubah: ${sc.x}x${sc.y}")
            renderSidebar()
            hidePanel()
            sessions.forEachIndexed { i, s ->
                val r = fit(sc, i, s.landscape)
                s.cw?.refit(r.left, r.top, r.width(), r.height())
                if (s.bubble != null) { removeBubble(s); addBubble(s) }
            }
        }, 250)
    }

    private fun waitForTask(pkg: String): TaskBlock? {
        for (i in 0 until 6) {
            Thread.sleep(450)
            val t = findTask(pkg)
            if (t != null) return t
        }
        return null
    }

    private fun parseRect(text: String): Rect? {
        val m = Regex("""[bB]ounds=Rect\((-?\d+), (-?\d+) - (-?\d+), (-?\d+)\)""").find(text) ?: return null
        val v = m.groupValues.drop(1).map { it.toInt() }
        return Rect(v[0], v[1], v[2], v[3])
    }

    private fun parseTasks(dump: String): List<TaskBlock> {
        val header = Regex("""Task\{[0-9a-fA-F]+ #(\d+)""")
        val lines = dump.lines()
        val starts = lines.indices.filter { header.containsMatchIn(lines[it]) }
        return starts.mapIndexed { n, start ->
            val end = if (n + 1 < starts.size) starts[n + 1] else min(lines.size, start + 30)
            val text = lines.subList(start, end).joinToString("\n")
            val head = lines[start]
            TaskBlock(
                id = header.find(head)!!.groupValues[1].toInt(),
                mode = Regex("""mode=(\w+)""").find(head)?.groupValues?.get(1),
                visible = Regex("""visible=(true|false)""").find(head)?.groupValues?.get(1)?.toBooleanStrictOrNull(),
                text = text,
                bounds = parseRect(text),
            )
        }
    }

    private fun findTask(pkg: String): TaskBlock? {
        val dump = Shizu.exec("dumpsys activity recents", 12_000, log = false).out
        val hit = parseTasks(dump).firstOrNull {
            it.text.contains("$pkg/") || it.text.contains(":$pkg ") || it.text.contains("=$pkg ")
        }
        if (hit != null) FloatLog.add("Tugas $pkg: id=${hit.id} mode=${hit.mode} visible=${hit.visible} bounds=${hit.bounds}")
        return hit
    }

    private fun applyBounds(s: Session, r: Rect): Boolean {
        fun bad(out: String) = listOf("error", "exception", "unknown", "usage").any { out.contains(it, ignoreCase = true) }
        val first = Shizu.exec("am task resize ${s.taskId} ${r.left} ${r.top} ${r.right} ${r.bottom}")
        if (!bad(first.out)) return true
        val second = Shizu.exec("am task resize ${s.taskId} ${r.left},${r.top},${r.right},${r.bottom}")
        return !bad(second.out)
    }

    private fun requestResize(s: Session, r: Rect) {
        touch(s)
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
        if (s.cw != null) return
        io.execute { Shizu.exec("am start -n ${s.component} --windowingMode 5") }
        requestResize(s, s.bounds)
    }

    // ---------------------------------------------------------------- pemantauan status jendela

    private fun pollTasks() {
        if (sessions.isEmpty() || !Shizu.granted()) return
        val blocks = parseTasks(Shizu.exec("dumpsys activity recents", 12_000, log = false).out)
        if (blocks.isEmpty()) return
        main.post { reconcile(blocks) }
    }

    private fun reconcile(blocks: List<TaskBlock>) {
        val now = SystemClock.uptimeMillis()
        for (s in sessions.toList()) {
            if (s.taskId < 0) continue
            val b = blocks.firstOrNull { it.id == s.taskId }
            if (b == null) {
                s.missing++
                if (s.missing >= 2) {
                    FloatLog.add("Tugas ${s.pkg} (#${s.taskId}) sudah tertutup, overlay dilepas")
                    dropSession(s)
                }
                continue
            }
            s.missing = 0
            if (now - s.lastChange < 3000 || s.dragging) continue
            val nb = b.bounds
            if (!s.minimized && b.visible == false) {
                FloatLog.add("${s.pkg} diminimalkan (tidak terlihat), bubble ditampilkan")
                s.minimized = true
                s.systemMin = true
                removeOverlays(s)
                addBubble(s)
            } else if (s.minimized && s.systemMin && b.visible == true) {
                FloatLog.add("${s.pkg} terlihat lagi, overlay dipulihkan")
                s.minimized = false
                s.systemMin = false
                removeBubble(s)
                addOverlays(s)
            } else if (!s.minimized && nb != null) {
                val moved = abs(nb.left - s.bounds.left) > dp(6) || abs(nb.top - s.bounds.top) > dp(6) ||
                    abs(nb.right - s.bounds.right) > dp(6) || abs(nb.bottom - s.bounds.bottom) > dp(6)
                if (moved && nb.width() > dp(100) && nb.height() > dp(100)) {
                    s.bounds.set(nb)
                    layoutOverlays(s)
                }
            }
        }
    }

    private fun dropSession(s: Session) {
        s.cw?.release()
        removeOverlays(s)
        removeBubble(s)
        sessions.remove(s)
        maybeStop()
    }

    // ---------------------------------------------------------------- handle ala Samsung, toolbar, pegangan ukuran

    private fun addOverlays(s: Session) {
        addPill(s)
        addGrip(s)
    }

    private fun removeOverlays(s: Session) {
        removeView(s.pill); s.pill = null; s.pillLp = null
        removeView(s.toolbar); s.toolbar = null; s.toolbarLp = null
        removeView(s.grip); s.grip = null; s.gripLp = null
    }

    private fun pillX(s: Session) = s.bounds.centerX() - dp(60)
    private fun pillY(s: Session) = max(0, s.bounds.top - dp(30))
    private fun toolbarX(s: Session) = (s.bounds.centerX() - dp(84)).coerceIn(dp(4), max(dp(4), screen().x - dp(172)))
    private fun toolbarY(s: Session) = max(dp(4), pillY(s) - dp(46))

    private fun addPill(s: Session) {
        if (!Settings.canDrawOverlays(this)) return
        val zone = FrameLayout(this)
        val inner = View(this).apply {
            background = shape(Color.parseColor("#F2FFFFFF"), dp(3).toFloat(), dp(1), Color.parseColor("#66000000"))
        }
        zone.addView(inner, FrameLayout.LayoutParams(dp(56), dp(5), Gravity.CENTER))
        zone.setOnTouchListener(object : View.OnTouchListener {
            var x0 = 0f
            var y0 = 0f
            var start = Rect()
            var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; start = Rect(s.bounds); moved = false }
                    MotionEvent.ACTION_MOVE -> {
                        if (!moved && (abs(e.rawX - x0) > dp(8) || abs(e.rawY - y0) > dp(8))) {
                            moved = true
                            s.dragging = true
                            hideToolbar(s)
                        }
                        if (moved) {
                            val sc = screen()
                            val w = start.width()
                            val h = start.height()
                            val nl = (start.left + (e.rawX - x0)).toInt().coerceIn(-w + dp(80), sc.x - dp(80))
                            val nt = (start.top + (e.rawY - y0)).toInt().coerceIn(dp(40), sc.y - dp(60))
                            s.bounds.set(nl, nt, nl + w, nt + h)
                            layoutOverlays(s)
                            requestResize(s, s.bounds)
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        s.dragging = false
                        touch(s)
                        if (!moved) toggleToolbar(s)
                    }
                    MotionEvent.ACTION_CANCEL -> { s.dragging = false; touch(s) }
                }
                return true
            }
        })
        val lp = overlayLp(dp(120), dp(30), pillX(s), pillY(s))
        if (addView(zone, lp)) { s.pill = zone; s.pillLp = lp }
    }

    private fun toolButton(label: String, color: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextColor(color)
        textSize = 20f
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
    }

    private fun toggleToolbar(s: Session) {
        if (s.toolbar != null) { hideToolbar(s); return }
        if (!Settings.canDrawOverlays(this)) return
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = shape(Color.parseColor("#F01A1F27"), dp(22).toFloat(), dp(1), Color.parseColor("#33FFFFFF"))
        }
        root.addView(toolButton("\u2013", Color.WHITE) { hideToolbar(s); minimize(s) }, LinearLayout.LayoutParams(dp(56), dp(44)))
        root.addView(toolButton("\u25A1", Color.WHITE) { maximize(s) }, LinearLayout.LayoutParams(dp(56), dp(44)))
        root.addView(toolButton("\u00D7", Color.parseColor("#FF8A80")) { close(s) }, LinearLayout.LayoutParams(dp(56), dp(44)))
        val lp = overlayLp(dp(168), dp(44), toolbarX(s), toolbarY(s))
        if (addView(root, lp)) {
            s.toolbar = root
            s.toolbarLp = lp
            main.postDelayed({ hideToolbar(s) }, 4500)
        }
    }

    private fun hideToolbar(s: Session) {
        removeView(s.toolbar); s.toolbar = null; s.toolbarLp = null
    }

    private fun addGrip(s: Session) {
        if (!Settings.canDrawOverlays(this)) return
        val size = dp(28)
        val g = View(this).apply {
            background = shape(Color.parseColor("#66FFFFFF"), 0f, dp(2), Color.parseColor("#CCFFFFFF"), oval = true)
        }
        g.setOnTouchListener(object : View.OnTouchListener {
            var x0 = 0f
            var y0 = 0f
            var start = Rect()
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; start = Rect(s.bounds); s.dragging = true }
                    MotionEvent.ACTION_MOVE -> {
                        val sc = screen()
                        val nr = (start.right + (e.rawX - x0)).toInt().coerceIn(start.left + dp(200), sc.x)
                        val nb = (start.bottom + (e.rawY - y0)).toInt().coerceIn(start.top + dp(260), sc.y)
                        s.bounds.set(start.left, start.top, nr, nb)
                        layoutOverlays(s)
                        requestResize(s, s.bounds)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { s.dragging = false; touch(s) }
                }
                return true
            }
        })
        val lp = overlayLp(size, size, s.bounds.right - dp(22), s.bounds.bottom - dp(22))
        if (addView(g, lp)) { s.grip = g; s.gripLp = lp }
    }

    private fun layoutOverlays(s: Session) {
        s.pillLp?.let { lp ->
            lp.x = pillX(s); lp.y = pillY(s)
            s.pill?.let { runCatching { wm.updateViewLayout(it, lp) } }
        }
        s.toolbarLp?.let { lp ->
            lp.x = toolbarX(s); lp.y = toolbarY(s)
            s.toolbar?.let { runCatching { wm.updateViewLayout(it, lp) } }
        }
        s.gripLp?.let { lp ->
            lp.x = s.bounds.right - dp(22); lp.y = s.bounds.bottom - dp(22)
            s.grip?.let { runCatching { wm.updateViewLayout(it, lp) } }
        }
    }

    private fun removeBubble(s: Session) {
        removeView(s.bubble); s.bubble = null
    }

    // ---------------------------------------------------------------- minimalkan, pulihkan, layar penuh, tutup

    private fun minimize(s: Session) {
        if (s.minimized) return
        s.minimized = true
        s.systemMin = false
        touch(s)
        val cwin = s.cw
        if (cwin != null) {
            cwin.moveOff()
            addBubble(s)
            return
        }
        removeOverlays(s)
        val sc = screen()
        val off = Rect(s.bounds)
        off.offsetTo(sc.x + dp(24), s.bounds.top)
        requestResize(s, off)
        addBubble(s)
    }

    private fun restore(s: Session) {
        if (!s.minimized) return
        s.minimized = false
        s.systemMin = false
        touch(s)
        removeBubble(s)
        val cwin = s.cw
        if (cwin != null) {
            cwin.moveBack()
            return
        }
        io.execute { Shizu.exec("am start -n ${s.component} --windowingMode 5") }
        requestResize(s, s.bounds)
        addOverlays(s)
    }

    private fun maximize(s: Session) {
        removeOverlays(s)
        removeBubble(s)
        sessions.remove(s)
        io.execute { Shizu.exec("am start -n ${s.component} --windowingMode 1") }
        maybeStop()
    }

    private fun close(s: Session) {
        s.cw?.close()
        removeOverlays(s)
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
        if (addView(view, lp)) {
            s.bubble = view
            view.scaleX = 0.3f; view.scaleY = 0.3f; view.alpha = 0f
            view.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(200)
                .setInterpolator(android.view.animation.OvershootInterpolator(1.4f)).start()
        }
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
                        val scale = if (nearTarget()) 1.25f else 1f
                        targetView?.scaleX = scale
                        targetView?.scaleY = scale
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
