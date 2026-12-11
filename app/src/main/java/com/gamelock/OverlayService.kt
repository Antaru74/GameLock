package com.gamelock

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.*
import android.view.*
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var lock: RootLock
    private val handler = Handler(Looper.getMainLooper())
    private var overlay: View? = null
    private var gOn = false; private var sOn = false
    private var inGame = false
    private lateinit var gBtn: Button; private lateinit var sBtn: Button

    private val prefs get() = getSharedPreferences("gamelock", Context.MODE_PRIVATE)
    private val games get() = prefs.getStringSet("games", emptySet()) ?: emptySet()

    private val poll = object : Runnable {
        override fun run() {
            val fg = foregroundPkg()
            val isGame = fg != null && games.contains(fg)
            if (isGame && !inGame) enterGame()
            else if (!isGame && inGame) leaveGame()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        lock = RootLock(applicationInfo.sourceDir)
        startForeground(1, buildNotif())
        if (!lock.start()) Toast.makeText(this, "Root gagal! Beri izin root.", Toast.LENGTH_LONG).show()
        handler.postDelayed(poll, 800)
    }

    private fun enterGame() {
        inGame = true
        gOn = prefs.getBoolean("lock_gesture", true)
        sOn = prefs.getBoolean("lock_status", true)
        apply(); showOverlay()
    }
    private fun leaveGame() {
        inGame = false; gOn = false; sOn = false
        lock.gesture(false); lock.statusBar(false); hideOverlay()
    }
    private fun apply() { lock.gesture(gOn); lock.statusBar(sOn); refreshBtns() }

    private fun foregroundPkg(): String? = try {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c",
            "dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity'"))
        val out = p.inputStream.bufferedReader().readText(); p.waitFor()
        Regex("([A-Za-z0-9_.]+)/[A-Za-z0-9_.$]+").find(out)?.groupValues?.get(1)
    } catch (e: Exception) { null }

    private fun showOverlay() {
        if (overlay != null) return
        val ctx = this
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(200, 20, 20, 20))
            setPadding(8, 8, 8, 8)
        }
        gBtn = Button(ctx).apply { setOnClickListener { gOn = !gOn; apply() } }
        sBtn = Button(ctx).apply { setOnClickListener { sOn = !sOn; apply() } }
        val hide = Button(ctx).apply { text = "✕"; setOnClickListener { hideOverlay() } }
        root.addView(gBtn); root.addView(sBtn); root.addView(hide)
        refreshBtns()

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 0; y = 300 }

        root.setOnTouchListener(object : View.OnTouchListener {
            var dx = 0f; var dy = 0f; var tx = 0; var ty = 0
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { dx = e.rawX; dy = e.rawY; tx = lp.x; ty = lp.y }
                    MotionEvent.ACTION_MOVE -> {
                        lp.x = tx + (e.rawX - dx).toInt(); lp.y = ty + (e.rawY - dy).toInt()
                        try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
                    }
                }
                return false
            }
        })
        try { wm.addView(root, lp); overlay = root } catch (_: Exception) {}
    }
    private fun refreshBtns() {
        if (!::gBtn.isInitialized) return
        gBtn.text = if (gOn) "GESTUR: LOCK" else "GESTUR: off"
        sBtn.text = if (sOn) "STATUS: LOCK" else "STATUS: off"
        gBtn.setBackgroundColor(if (gOn) Color.GREEN else Color.DKGRAY)
        sBtn.setBackgroundColor(if (sOn) Color.GREEN else Color.DKGRAY)
    }
    private fun hideOverlay() { overlay?.let { try { wm.removeView(it) } catch (_: Exception) {} }; overlay = null }

    private fun buildNotif(): Notification {
        val ch = NotificationChannel("gl", "GameLock", NotificationManager.IMPORTANCE_LOW)
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        val stop = PendingIntent.getService(this, 0,
            Intent(this, OverlayService::class.java).setAction("STOP"),
            PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "gl")
            .setContentTitle("GameLock aktif")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .addAction(Notification.Action.Builder(null, "Matikan", stop).build())
            .build()
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        lock.gesture(false); lock.statusBar(false); lock.stop(); hideOverlay()
        super.onDestroy()
    }
    override fun onBind(i: Intent?) = null
}
