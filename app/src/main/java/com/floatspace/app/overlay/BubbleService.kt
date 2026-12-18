package com.floatspace.app.overlay

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.ImageView
import com.floatspace.app.MainActivity
import com.floatspace.app.data.Prefs
import com.floatspace.app.launch.FloatLauncher
import kotlin.math.abs

/** Menampilkan pintasan aplikasi terakhir sebagai bubble (bulat atau kotak) di atas layar. */
class BubbleService : Service() {
    private lateinit var wm: WindowManager
    private val heads = mutableListOf<View>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Bubble FloatSpace", NotificationManager.IMPORTANCE_MIN))
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Prefs(this).updateBubblesOn(false)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        render()
        return START_STICKY
    }

    override fun onDestroy() {
        clearHeads()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val stop = PendingIntent.getService(this, 1, Intent(this, BubbleService::class.java).setAction(ACTION_STOP), flags)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_more)
            .setContentTitle("FloatSpace aktif")
            .setContentText("Bubble tampil di layar. Ketuk untuk membuka aplikasi.")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), "Tutup bubble", stop,
                ).build(),
            )
            .build()
    }

    private fun clearHeads() {
        heads.forEach { runCatching { wm.removeView(it) } }
        heads.clear()
    }

    private fun render() {
        clearHeads()
        val prefs = Prefs(this)
        val pm = packageManager
        val d = resources.displayMetrics.density
        val screenW = resources.displayMetrics.widthPixels
        val size = ((when (prefs.bubbleSize) { 0 -> 44; 2 -> 68; else -> 56 }) * d).toInt()
        val gap = (12 * d).toInt()
        val circle = prefs.bubbleShape == "circle"
        val pkgs = prefs.recents.filter { runCatching { pm.getLaunchIntentForPackage(it) != null }.getOrDefault(false) }.take(4)
        pkgs.forEachIndexed { index, pkg ->
            val icon = runCatching { pm.getApplicationIcon(pkg) }.getOrNull() ?: return@forEachIndexed
            val view = ImageView(this).apply {
                setImageDrawable(icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                val pad = (8 * d).toInt()
                setPadding(pad, pad, pad, pad)
                background = GradientDrawable().apply {
                    shape = if (circle) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
                    if (!circle) cornerRadius = 16 * d
                    setColor(Color.parseColor("#1C2430"))
                    setStroke((2 * d).toInt(), Color.WHITE)
                }
                clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(v: View, outline: Outline) {
                        if (circle) outline.setOval(0, 0, v.width, v.height)
                        else outline.setRoundRect(0, 0, v.width, v.height, 16 * d)
                    }
                }
                elevation = 6 * d
            }
            val lp = WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = screenW - size - (8 * d).toInt()
                y = (140 * d).toInt() + index * (size + gap)
            }
            view.setOnTouchListener(DragListener(lp, pkg, size, prefs.snapToEdge, prefs.windowSize))
            runCatching { wm.addView(view, lp) }.onSuccess { heads.add(view) }
        }
    }

    private inner class DragListener(
        private val lp: WindowManager.LayoutParams,
        private val pkg: String,
        private val size: Int,
        private val snap: Boolean,
        private val windowSize: Int,
    ) : View.OnTouchListener {
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var moved = false

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val slop = 10 * resources.displayMetrics.density
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!moved && (abs(dx) > slop || abs(dy) > slop)) moved = true
                    if (moved) {
                        lp.x = startX + dx.toInt()
                        lp.y = startY + dy.toInt()
                        runCatching { wm.updateViewLayout(v, lp) }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        v.performClick()
                        FloatLauncher.launch(this@BubbleService, pkg, windowSize)
                    } else if (snap) {
                        val target = if (lp.x + size / 2 < resources.displayMetrics.widthPixels / 2) 0
                        else resources.displayMetrics.widthPixels - size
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
            }
            return true
        }
    }

    companion object {
        private const val CHANNEL = "floatspace_bubbles"
        private const val NOTIF_ID = 1001
        private const val ACTION_STOP = "com.floatspace.app.action.STOP_BUBBLES"

        fun start(context: Context) {
            context.startForegroundService(Intent(context, BubbleService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BubbleService::class.java))
        }
    }
}
