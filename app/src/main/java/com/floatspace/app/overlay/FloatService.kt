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
import com.floatspace.app.data.A11yAuto
import com.floatspace.app.data.Watchdog
import com.floatspace.app.data.FloatLog
import com.floatspace.app.data.Prefs
import com.floatspace.app.data.Shizu
import com.floatspace.app.server.ServerLink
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
    /** Satu thread; tugas yang datang setelah layanan berhenti diabaikan (tidak membuat proses crash). */
    private val io: ExecutorService = java.util.concurrent.ThreadPoolExecutor(
        1, 1, 0L, java.util.concurrent.TimeUnit.MILLISECONDS,
        java.util.concurrent.LinkedBlockingQueue(), java.util.concurrent.ThreadPoolExecutor.DiscardPolicy(),
    )
    private var ticks = 0
    private val a11yCheck = object : Runnable {
        override fun run() {
            if (stopping) return
            if (Prefs(this@FloatService).sidebarOn) {
                val first = ticks == 0
                val watch = ticks % 4 == 0
                ticks++
                io.execute {
                    runCatching { A11yAuto.ensure(this@FloatService) }
                    runCatching { ServerLink.connect(this@FloatService) }
                    if (watch) runCatching { Watchdog.ensure() }
                    if (first) runCatching { logExitReasons(); Watchdog.readLog(); keepAlive() }
                    if (first) runCatching { FloatLog.add("Proses aplikasi pid ${android.os.Process.myPid()}"); ServerLink.pullLog() }
                }
            }
            main.postDelayed(this, 15_000)
        }
    }
    private val sessions = CopyOnWriteArrayList<Session>()
    private var handleView: View? = null
    private var handleLp: WindowManager.LayoutParams? = null
    private var panelView: View? = null
    private var targetView: View? = null
    private var pendingOpens = 0
    private var stopping = false

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        main.post {
            if (key == "sidebar_on" && !Prefs(this@FloatService).sidebarOn) io.execute { runCatching { Watchdog.stop() } }
            if (key == null || !key.startsWith("window")) renderSidebar()
            if (key != null && key.startsWith("bubble")) rebuildBubbles()
            maybeStop()
        }
    }

    private class Session(val pkg: String, val label: String, val component: String) {
        var minimized = false
        var bubble: View? = null
        var bubbleLp: WindowManager.LayoutParams? = null
        var cw: ContainerWindow? = null
        var landscape = false
        var lastAct = ""
    }

    // ---------------------------------------------------------------- siklus hidup

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        ContainerEngine.appCtx = applicationContext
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
        main.postDelayed(a11yCheck, 1500)
        main.postDelayed(jumpCheck, 2000)
        ServerLink.onConnected = { io.execute { runCatching { adoptAll() } } }
        ServerLink.onOrientation = { d, land ->
            main.post {
                val cw = sessions.firstOrNull { it.cw?.displayId() == d }?.cw
                if (cw != null) containerListener.onOrientation(cw, land)
            }
        }
        ServerLink.onTaskGone = { d -> main.postDelayed({ checkGone(d) }, 1500) }
        io.execute { ServerLink.connect(this) }
    }

    /** Server masih menyimpan layar virtual dari sesi sebelumnya (aplikasi sempat mati): tampilkan jendelanya lagi. */
    private fun adoptAll() {
        val srv = ServerLink.srv ?: return
        val lines = srv.list().lines().filter { it.isNotBlank() }
        for (ln in lines) {
            val p = ln.split('|')
            if (p.size < 5 || !p[1].startsWith("FloatSpace-")) continue
            val id = p[0].toIntOrNull() ?: continue
            val pkg = p[1].removePrefix("FloatSpace-")
            if (sessions.any { it.pkg == pkg }) continue
            val w = p[2].toIntOrNull() ?: continue
            val h = p[3].toIntOrNull() ?: continue
            val dpi = p[4].toIntOrNull() ?: continue
            main.post { openAdopted(pkg, id, w, h, dpi) }
        }
    }

    private fun openAdopted(pkg: String, id: Int, w: Int, h: Int, dpi: Int) {
        if (sessions.any { it.pkg == pkg }) return
        val component = packageManager.getLaunchIntentForPackage(pkg)?.component?.flattenToShortString() ?: return
        val s = Session(pkg, pkg, component)
        s.landscape = w > h
        val r = fit(screen(), sessions.size, s.landscape)
        val cw = ContainerWindow(this, wm, main, io, pkg, component, containerListener, id, w, h, dpi)
        s.cw = cw
        FloatLog.add("Jendela $pkg dipulihkan dari server (layar $id)")
        if (cw.show(r.width(), r.height(), r.left, r.top)) sessions.add(s)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val trusted = intent?.getStringExtra(EXTRA_TOKEN) == token(this)
        when (intent?.action) {
            ACTION_STOP -> if (trusted) {
                stopping = true
                Prefs(this).updateSidebarOn(false)
                io.execute { runCatching { Watchdog.stop() } }
                teardown()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_OPEN -> if (trusted) intent?.getStringExtra(EXTRA_PKG)?.let { openApp(it) }
            ACTION_REFRESH -> if (handleView?.isAttachedToWindow == true || panelView != null) return START_STICKY
        }
        renderSidebar()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        FloatLog.add("Aplikasi dihapus dari recents (pid ${android.os.Process.myPid()})")
        if (stopping || !Prefs(this).sidebarOn) return
        io.execute { runCatching { Watchdog.ensure() } }
        RestartReceiver.schedule(this, 3000)
    }

    override fun onDestroy() {
        main.removeCallbacks(a11yCheck)
        main.removeCallbacks(jumpCheck)
        ServerLink.onOrientation = null
        ServerLink.onTaskGone = null
        getSharedPreferences(Prefs.NAME, MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(prefListener)
        if (stopping || !Prefs(this).sidebarOn) {
            runCatching { teardown() }
        } else {
            // Layanan dimatikan sistem: lepas jendela saja, layar virtual tetap di server dan dipulihkan nanti.
            removeSidebar(); hideTarget()
            sessions.toList().forEach { removeBubble(it); it.cw?.detach() }
            sessions.clear()
        }
        io.shutdown()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val stop = PendingIntent.getService(this, 1, Intent(this, FloatService::class.java).setAction(ACTION_STOP).putExtra(EXTRA_TOKEN, token(this)), flags)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_more)
            .setContentTitle("FloatSpace Aktif")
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
        sessions.toList().forEach { removeBubble(it); it.cw?.release() }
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
        val len = dp(p.handleLength.coerceIn(40, 240))
        val thick = dp(p.handleThickness.coerceIn(8, 36))
        val zoneW = max(dp(32), thick + dp(20))
        val zoneH = max(dp(110), len + dp(46))
        val zone = FrameLayout(this)
        val rt = min(dp(10), thick).toFloat()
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
            FrameLayout.LayoutParams(min(dp(3), max(dp(2), thick / 3)), (len * 0.4f).toInt().coerceIn(dp(14), dp(80)), Gravity.CENTER),
        )
        zone.addView(
            tab,
            FrameLayout.LayoutParams(thick, len, (if (left) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL),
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

    /**
     * Dock ramping: tombol aplikasi bulat. Ukuran dan jumlah kolom menyesuaikan tinggi layar (misalnya
     * saat landscape) supaya semua aplikasi dan tombol + terlihat tanpa terpotong.
     */
    private fun showPanel() {
        if (panelView != null) return
        val p = Prefs(this)
        val left = p.sidebarSide == "left"
        val sc = screen()
        val pm = packageManager
        val pref = dp(p.dockButton.coerceIn(32, 64))
        val gap = dp(8)
        val pad = dp(p.dockPadding.coerceIn(4, 28))

        class Entry(val pkg: String, val label: String, val icon: android.graphics.drawable.Drawable)
        val entries = p.sidebarApps.mapNotNull { pkg ->
            val icon = runCatching { pm.getApplicationIcon(pkg) }.getOrNull() ?: return@mapNotNull null
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
            Entry(pkg, label, icon)
        }
        // Ukuran dock sama di potret dan landscape: persen dihitung dari sisi panjang layar, dibatasi tinggi layar saat ini.
        val maxH = minOf((max(sc.x, sc.y) * p.dockLength.coerceIn(30, 95) / 100f).toInt(), sc.y - dp(24))
        val cols = 1
        val circle = pref
        val total = entries.size + 1
        val rows = total

        fun disc(content: View, onClick: () -> Unit, onLong: (() -> Unit)? = null): View {
            val d = FrameLayout(this).apply {
                clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(v: View, o: Outline) { o.setOval(0, 0, v.width, v.height) }
                }
                setOnClickListener { onClick() }
                if (onLong != null) setOnLongClickListener { onLong(); true }
            }
            d.addView(content, FrameLayout.LayoutParams(-1, -1))
            return d
        }
        val items = ArrayList<View>()
        entries.forEach { e ->
            val iv = ImageView(this).apply { setImageDrawable(e.icon); scaleType = ImageView.ScaleType.FIT_CENTER }
            items.add(disc(iv, { hidePanel(); openApp(e.pkg) }, { toast(e.label) }))
        }
        val plus = TextView(this).apply {
            text = "+"
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
            background = shape(Color.parseColor("#33FFFFFF"), 0f, oval = true)
        }
        items.add(
            disc(plus, {
                hidePanel()
                startActivity(
                    Intent(this, MainActivity::class.java).putExtra("open", "sidebar").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }),
        )

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(pad, pad, pad, pad)
        }
        for (r in 0 until rows) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_HORIZONTAL }
            for (c in 0 until cols) {
                val i = r * cols + c
                if (i >= items.size) break
                row.addView(
                    items[i],
                    LinearLayout.LayoutParams(circle, circle).apply {
                        if (c > 0) marginStart = gap
                    },
                )
            }
            col.addView(row, LinearLayout.LayoutParams(-2, -2).apply { if (r > 0) topMargin = gap })
        }
        val r = if (cols == 1) (circle / 2 + pad).toFloat() else dp(22).toFloat()
        val root = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            background = shape(Color.parseColor(String.format("#%02X191D26", opacityByte(p.sidebarOpacity, 0.9f))), r, dp(1), Color.parseColor("#33FFFFFF"))
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, r) }
            }
            addView(col)
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) { hidePanel(); true } else false
            }
        }
        val panelW = cols * circle + (cols - 1) * gap + 2 * pad
        val contentH = rows * circle + (rows - 1) * gap + 2 * pad
        val ph = min(contentH, maxH)
        val top = ((sc.y - ph) / 2).coerceAtLeast(dp(12))
        val lp = overlayLp(panelW, ph, dp(6), top, (if (left) Gravity.START else Gravity.END) or Gravity.TOP, watchOutside = true)
        if (addView(root, lp)) {
            panelView = root
            handleView?.visibility = View.INVISIBLE
            root.pivotX = if (left) 0f else panelW.toFloat()
            root.pivotY = ph / 2f
            root.scaleX = 0.8f; root.scaleY = 0.8f; root.alpha = 0f
            root.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(150).start()
        }
    }

    // ---------------------------------------------------------------- membuka jendela

    private fun openApp(pkg: String) {
        val existing = sessions.firstOrNull { it.pkg == pkg }
        if (existing != null) {
            if (existing.minimized) restore(existing) else existing.cw?.pulse()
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
        override fun onOrientation(w: ContainerWindow, landscape: Boolean) {
            val s = find(w) ?: return
            if (s.landscape == landscape) return
            s.landscape = landscape
            val r = fit(screen(), sessions.indexOf(s), landscape)
            w.refit(r.left, r.top, r.width(), r.height())
        }
        override fun onFullscreen(w: ContainerWindow) {
            val s = find(w) ?: return
            removeBubble(s)
            sessions.remove(s)
            w.close(after = { Shizu.exec("am start -n '${s.component}'") })
            maybeStop()
        }
        override fun onFailed(w: ContainerWindow, reason: String) {
            FloatLog.add("Kontainer gagal: $reason")
            find(w)?.let { sessions.remove(it) }
            w.release()
            toast("Jendela gagal dibuka: $reason. Buka Setup > Log lalu kirim ke Claude.")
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
            phoneLand -> floatArrayOf(0.82f, 0.90f, 0.96f)
            win -> floatArrayOf(0.26f, 0.30f, 0.34f)
            else -> floatArrayOf(0.46f, 0.58f, 0.70f)
        }[size]
        var h = (sc.y * fh).toInt()
        var w = (h * aspect).toInt()
        val maxW = (sc.x * 0.94f).toInt()
        val maxH = if (phoneLand) sc.y - dp(46) else sc.y - dp(120)
        if (w > maxW) { w = maxW; h = (w / aspect).toInt() }
        if (h > maxH) { h = maxH; w = (h * aspect).toInt() }
        if (w < dp(236)) w = min(dp(236), maxW)
        val off = (index % 4) * dp(28)
        val x = ((sc.x - w) / 2 + off).coerceIn(0, max(0, sc.x - w))
        val y0 = if (phoneLand) dp(12) else (sc.y * 0.08f).toInt() + dp(40)
        val y = (y0 + off).coerceIn(0, max(0, sc.y - h - dp(50)))
        return Rect(x, y, x + w, y + h)
    }

    private fun openContainer(s: Session) {
        s.landscape = needsLandscape(s.component)
        val r = fit(screen(), sessions.size, s.landscape)
        val cw = ContainerWindow(this, wm, main, io, s.pkg, s.component, containerListener)
        s.cw = cw
        FloatLog.add("Buka ${s.pkg} dalam kontainer ${r.width()}x${r.height()}")
        if (cw.show(r.width(), r.height(), r.left, r.top)) {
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
            }
            rebuildBubbles()
        }, 250)
    }

    // ---------------------------------------------------------------- minimalkan, pulihkan, tutup

    private fun minimize(s: Session) {
        if (s.minimized) return
        s.minimized = true
        s.cw?.moveOff()
        addBubble(s)
    }

    private fun restore(s: Session) {
        if (!s.minimized) return
        s.minimized = false
        removeBubble(s)
        s.cw?.moveBack()
    }

    private fun close(s: Session) {
        removeBubble(s)
        sessions.remove(s)
        val pkg = s.pkg
        // Aplikasi tidak dimatikan (musik, siaran, dll tetap jalan); hanya jendelanya yang ditutup.
        s.cw?.close(after = { checkJump(pkg) })
        maybeStop()
    }

    /** Kalau aplikasi malah muncul penuh di layar utama setelah jendelanya ditutup, kembali ke layar awal. */
    private fun checkJump(pkg: String) {
        runCatching {
            Thread.sleep(700)
            val out = Shizu.exec("dumpsys activity activities | grep -E 'topResumedActivity|ResumedActivity'", log = false).out
            if (out.contains("$pkg/")) {
                FloatLog.add("$pkg muncul di layar utama setelah ditutup, kembali ke layar awal")
                Shizu.exec("input keyevent 3", log = false)
            }
        }
    }


    // ---------------------------------------------------------------- jaga hidup, tarik aplikasi yang melompat

    /** Catat kenapa proses FloatSpace berhenti sebelumnya (dimatikan sistem, force stop, memori, dll). */
    private fun logExitReasons() {
        try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val now = System.currentTimeMillis()
            am.getHistoricalProcessExitReasons(packageName, 0, 6).filter { now - it.timestamp < 3 * 3600_000L }.forEach {
                val r = when (it.reason) {
                    android.app.ApplicationExitInfo.REASON_USER_REQUESTED -> "dihentikan pengguna"
                    android.app.ApplicationExitInfo.REASON_SIGNALED -> "dimatikan sinyal ${it.status}"
                    android.app.ApplicationExitInfo.REASON_LOW_MEMORY -> "memori rendah"
                    android.app.ApplicationExitInfo.REASON_CRASH -> "crash"
                    android.app.ApplicationExitInfo.REASON_CRASH_NATIVE -> "crash native"
                    android.app.ApplicationExitInfo.REASON_ANR -> "tidak merespons"
                    android.app.ApplicationExitInfo.REASON_OTHER -> "lainnya"
                    android.app.ApplicationExitInfo.REASON_FREEZER -> "dibekukan sistem"
                    android.app.ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "izin berubah"
                    android.app.ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "layanan yang dipakai mati"
                    else -> "kode ${it.reason}"
                }
                val t = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date(it.timestamp))
                FloatLog.add("Proses berhenti $t: $r, pid ${it.pid}, kepentingan ${it.importance}, ${it.description ?: "-"}")
            }
            // Siapa pengirim force-stop? Ambil nama proses dari pid di deskripsi (kalau masih ada).
            val pids = am.getHistoricalProcessExitReasons(packageName, 0, 6)
                .mapNotNull { Regex("from pid (\\d+)").find(it.description ?: "")?.groupValues?.get(1) }.toSet()
            for (pid in pids) {
                val who = Shizu.exec("cat /proc/$pid/cmdline 2>/dev/null | tr '\\0' ' '; echo; cat /proc/$pid/status 2>/dev/null | grep -E '^(Name|Uid):' | tr '\\n' ' '", log = false).out.trim().replace('\n', ' ')
                FloatLog.add("Pengirim force-stop pid $pid: " + if (who.isBlank()) "sudah tidak ada" else who.take(160))
            }
        } catch (_: Throwable) {}
    }

    private fun keepAlive() {
        val p = packageName
        Shizu.exec("cmd deviceidle whitelist +$p; cmd appops set $p RUN_IN_BACKGROUND allow; cmd appops set $p RUN_ANY_IN_BACKGROUND allow; am set-standby-bucket $p active", log = false)
    }

    private var lastTop0 = ""
    private var watchBusy = false
    private val jumpCheck = object : Runnable {
        override fun run() {
            if (stopping) return
            val live = sessions.filter { !it.minimized && it.cw?.displayId() != null }
            if (live.isNotEmpty() && !watchBusy) {
                watchBusy = true
                io.execute {
                    try {
                        val out = Shizu.exec("dumpsys activity activities", timeoutMs = 9000, log = false).out
                        syncOrientation(out, live)
                        val recent = live.any { System.currentTimeMillis() - (it.cw?.lastTouch ?: 0L) < 5000 }
                        if (recent) pullJumped(out, live)
                    } catch (_: Throwable) {
                    } finally { watchBusy = false }
                }
            }
            main.postDelayed(this, 1500)
        }
    }

    /** Tugas aplikasi di layar [d] selesai (aplikasi ditutup dari dalam): tutup jendelanya kalau layar itu memang kosong. */
    private fun checkGone(d: Int) {
        val s = sessions.firstOrNull { it.cw?.displayId() == d } ?: return
        io.execute {
            val out = Shizu.exec("dumpsys activity activities", timeoutMs = 9000, log = false).out
            val sec = displaySection(out, d) ?: return@execute
            if (!sec.contains("ActivityRecord{")) main.post { if (sessions.contains(s)) close(s) }
        }
    }

    private fun displaySection(out: String, id: Int): String? {
        val marks = Regex("Display #(\\d+)").findAll(out).toList()
        for ((i, m) in marks.withIndex()) {
            if (m.groupValues[1].toIntOrNull() != id) continue
            val end = if (i + 1 < marks.size) marks[i + 1].range.first else out.length
            // Hanya isi yang menjorok di bawah judul layar; bagian global di akhir dump bukan milik layar ini.
            val lines = out.substring(m.range.first, end).lines()
            val sb = StringBuilder(lines[0])
            for (l in lines.drop(1)) {
                if (l.isNotEmpty() && !l[0].isWhitespace()) break
                sb.append('\n').append(l)
            }
            return sb.toString()
        }
        return null
    }

    /** Jendela mengikuti arah aplikasi: kalau aktivitas yang tampil minta landscape, jendela jadi landscape, dan sebaliknya. */
    private fun syncOrientation(out: String, live: List<Session>) {
        for (s in live) {
            val id = s.cw?.displayId() ?: continue
            val sec = displaySection(out, id) ?: continue
            val rec = Regex("ResumedActivity: ActivityRecord\\{\\S+ u\\d+ ([\\w.]+)/(\\S+) t\\d+").find(sec) ?: continue
            val comp = rec.groupValues[1] + "/" + rec.groupValues[2]
            val tid = Regex("ActivityRecord\\{\\S+ u\\d+ \\S+ t(\\d+)").find(rec.value)?.groupValues?.get(1)
            if (tid != null && !Regex("#$tid\\b").containsMatchIn(sec)) continue
            if (comp == s.lastAct) continue
            s.lastAct = comp
            val so = runCatching {
                val full = if (rec.groupValues[2].startsWith(".")) rec.groupValues[1] + rec.groupValues[2] else rec.groupValues[2]
                packageManager.getActivityInfo(android.content.ComponentName(rec.groupValues[1], full), 0).screenOrientation
            }.getOrDefault(-1)
            val fromDump = Regex("(?i)(reqorient|requestedorientation|screenorientation)[=: ]+\\S*").findAll(sec)
                .map { it.value.lowercase() }.firstOrNull { it.contains("landscape") || it.contains("portrait") }
            val want: Boolean? = when {
                so in intArrayOf(0, 6, 8, 11) -> true
                so in intArrayOf(1, 7, 9, 12) -> false
                fromDump != null -> fromDump.contains("landscape")
                else -> null
            }
            FloatLog.add("Layar $id menampilkan $comp (arah manifest=$so, dump=${fromDump ?: "-"} -> ${want ?: "tetap"})")
            if (!comp.startsWith(s.pkg + "/")) {
                val tasks = sec.lines().filter { it.contains("Task{") || it.contains("mResumedActivity") || it.contains("ResumedActivity") }.take(6).joinToString(" | ") { it.trim().take(110) }
                FloatLog.add("Isi layar $id: $tasks")
            }
            val w = s.cw ?: continue
            if (want != null && want != s.landscape) main.post { containerListener.onOrientation(w, want) }
        }
    }

    /** Aplikasi yang dibuka dari dalam jendela (pemilih file dll) kadang muncul di layar utama; tarik ke layar jendela yang sama. */
    private fun pullJumped(out: String, live: List<Session>) {
        val sec = displaySection(out, 0) ?: return
        val rec = Regex("ResumedActivity: ActivityRecord\\{\\S+ u\\d+ ([\\w.]+)/(\\S+) t(\\d+)").find(sec) ?: return
        val pkg = rec.groupValues[1]
        val cls = rec.groupValues[2]
        val task = rec.groupValues[3]
        val key = "$pkg/$cls"
        if (key == lastTop0) return
        lastTop0 = key
        if (pkg == packageName || pkg.contains("launcher") || pkg == "com.android.systemui" || pkg.contains("home")) return
        val s = live.maxByOrNull { it.cw?.lastTouch ?: 0L } ?: return
        if (pkg == s.pkg) return
        val id = s.cw?.displayId() ?: return
        val r = Shizu.exec("am display move-stack $task $id", log = false)
        FloatLog.add("$pkg muncul di layar utama, dipindah ke jendela ${s.pkg}: kode ${r.code} ${r.out.trim().take(100)}")
        if (r.out.contains("Error", true) || r.out.contains("Exception", true) || r.code != 0) {
            val r2 = Shizu.exec("am start --display $id -n '$pkg/$cls'", log = false)
            FloatLog.add("Cadangan: luncurkan di layar $id: kode ${r2.code} ${r2.out.trim().take(100)}")
        }
    }

    // ---------------------------------------------------------------- bubble untuk jendela yang diminimalkan

    private val outlineColors = intArrayOf(
        0x80FFFFFF.toInt(), 0x66000000.toInt(), 0x801E6BFF.toInt(), 0x80FF1F1F.toInt(), 0x8000C853.toInt(),
    )
    private var bubbleOnRight = true

    private fun bubblePx(p: Prefs) = dp(when (p.bubbleSize) { 0 -> 44; 2 -> 68; else -> 56 })

    /** Sisi layar yang dipakai handle sidebar, supaya bubble tidak menutupinya. */
    private fun handleInset(p: Prefs, right: Boolean): Int {
        if (!p.sidebarOn) return 0
        val handleRight = p.sidebarSide != "left"
        return 0
    }

    private fun bubbleX(p: Prefs, size: Int, right: Boolean): Int {
        val sc = screen()
        return if (right) sc.x - size - handleInset(p, true) else handleInset(p, false)
    }

    private fun bubbleLimitY(size: Int): IntRange {
        val sc = screen()
        val top = dp(64)
        return top..max(top, sc.y - size - dp(120))
    }

    /** Posisi Y bebas terdekat dari [wanted] supaya bubble tidak menumpuk bubble lain. */
    private fun freeY(self: Session?, x: Int, size: Int, wanted: Int): Int {
        val range = bubbleLimitY(size)
        val step = size + dp(10)
        fun clash(y: Int) = sessions.any { o ->
            val lp = o.bubbleLp
            o !== self && o.bubble != null && lp != null && abs(lp.x - x) < size && abs(lp.y - y) < step
        }
        val base = wanted.coerceIn(range.first, range.last)
        if (!clash(base)) return base
        for (k in 1..16) {
            val down = base + k * step
            val up = base - k * step
            if (down <= range.last && !clash(down)) return down
            if (up >= range.first && !clash(up)) return up
        }
        return base
    }

    private fun bubbleBackground(p: Prefs, circle: Boolean, radius: Float) =
        shape(Color.parseColor("#1C2430"), radius, dp(3), outlineColors[p.bubbleOutline.coerceIn(0, 4)], oval = circle)

    private fun addBubble(s: Session) {
        if (!Settings.canDrawOverlays(this)) return
        val p = Prefs(this)
        val size = bubblePx(p)
        val circle = p.bubbleShape == "circle"
        val radius = dp(16).toFloat()
        val view = ImageView(this).apply {
            runCatching { setImageDrawable(packageManager.getApplicationIcon(s.pkg)) }
            scaleType = ImageView.ScaleType.FIT_CENTER
            val pad = dp(9)
            setPadding(pad, pad, pad, pad)
            background = bubbleBackground(p, circle, radius)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, outline: Outline) {
                    if (circle) outline.setOval(0, 0, v.width, v.height)
                    else outline.setRoundRect(0, 0, v.width, v.height, radius)
                }
            }
        }
        val x = bubbleX(p, size, bubbleOnRight)
        val y = freeY(s, x, size, dp(110))
        val lp = overlayLp(size, size, x, y)
        s.bubbleLp = lp
        view.setOnTouchListener(BubbleTouch(s, lp, size, p.snapToEdge))
        if (addView(view, lp)) {
            s.bubble = view
            view.scaleX = 0.3f; view.scaleY = 0.3f; view.alpha = 0f
            view.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(200)
                .setInterpolator(android.view.animation.OvershootInterpolator(1.4f)).start()
        } else {
            s.bubbleLp = null
        }
    }

    private fun removeBubble(s: Session) {
        removeView(s.bubble); s.bubble = null; s.bubbleLp = null
    }

    /** Gambar ulang semua bubble (warna garis, bentuk, ukuran berubah, atau layar diputar). */
    private fun rebuildBubbles() {
        val list = sessions.filter { it.bubble != null }
        list.forEach { removeBubble(it) }
        list.forEach { addBubble(it) }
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
                        else -> settle(v)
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

        /** Menempel ke tepi terdekat (kalau diaktifkan) dan bergeser kalau menimpa bubble lain. */
        private fun settle(v: View) {
            val sc = screen()
            val p = Prefs(this@FloatService)
            val right = lp.x + size / 2 >= sc.x / 2
            val tx = if (snap) { bubbleOnRight = right; bubbleX(p, size, right) } else lp.x.coerceIn(0, sc.x - size)
            val ty = freeY(s, tx, size, lp.y)
            val fx = lp.x
            val fy = lp.y
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 200
                interpolator = android.view.animation.DecelerateInterpolator()
                addUpdateListener {
                    val t = it.animatedValue as Float
                    lp.x = (fx + (tx - fx) * t).toInt()
                    lp.y = (fy + (ty - fy) * t).toInt()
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
        private const val ACTION_REFRESH = "com.floatspace.app.action.REFRESH"
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_TOKEN = "token"

        /** Kunci acak milik aplikasi ini, supaya aplikasi lain tidak bisa menyuruh layanan berhenti atau membuka aplikasi. */
        private fun token(context: Context): String {
            val sp = context.getSharedPreferences("fs_sec", Context.MODE_PRIVATE)
            return sp.getString("t", null) ?: java.util.UUID.randomUUID().toString().also { sp.edit().putString("t", it).apply() }
        }

        fun start(context: Context) {
            context.startForegroundService(Intent(context, FloatService::class.java))
        }

        /** Pastikan layanan hidup dan handle sidebar terpasang. */
        fun ensure(context: Context) {
            runCatching {
                context.startForegroundService(Intent(context, FloatService::class.java).setAction(ACTION_REFRESH))
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatService::class.java))
        }

        fun open(context: Context, pkg: String) {
            context.startForegroundService(
                Intent(context, FloatService::class.java).setAction(ACTION_OPEN).putExtra(EXTRA_PKG, pkg).putExtra(EXTRA_TOKEN, token(context)),
            )
        }
    }
}
