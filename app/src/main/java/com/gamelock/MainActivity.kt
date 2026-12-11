package com.gamelock

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.*

class MainActivity : Activity() {
    private val prefs get() = getSharedPreferences("gamelock", Context.MODE_PRIVATE)

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val ctx = this
        val pad = (16 * resources.displayMetrics.density).toInt()
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }

        col.addView(Button(ctx).apply {
            text = "1. Izinkan overlay"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        })
        col.addView(Button(ctx).apply {
            text = "2. Tes root"
            setOnClickListener {
                try {
                    val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
                    Toast.makeText(ctx, p.inputStream.bufferedReader().readText(), Toast.LENGTH_LONG).show()
                } catch (e: Exception) { Toast.makeText(ctx, "Root tidak ada: $e", Toast.LENGTH_LONG).show() }
            }
        })

        val master = Switch(ctx).apply {
            text = "Aktifkan GameLock"
            isChecked = prefs.getBoolean("enabled", false)
            setOnCheckedChangeListener { _, v ->
                prefs.edit().putBoolean("enabled", v).apply()
                val i = Intent(ctx, OverlayService::class.java)
                if (v) startForegroundService(i) else stopService(i)
            }
        }
        col.addView(master)

        col.addView(CheckBox(ctx).apply {
            text = "Lock gestur navigasi"
            isChecked = prefs.getBoolean("lock_gesture", true)
            setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean("lock_gesture", v).apply() }
        })
        col.addView(CheckBox(ctx).apply {
            text = "Lock status bar (tarik notif)"
            isChecked = prefs.getBoolean("lock_status", true)
            setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean("lock_status", v).apply() }
        })

        col.addView(Button(ctx).apply {
            text = "Tes lock 8 detik (tanpa game)"
            setOnClickListener {
                val rl = RootLock(applicationInfo.sourceDir)
                if (rl.start()) {
                    rl.gesture(true); rl.statusBar(true)
                    Toast.makeText(ctx, "Terkunci 8 detik…", Toast.LENGTH_SHORT).show()
                    col.postDelayed({ rl.gesture(false); rl.statusBar(false); rl.stop() }, 8000)
                } else Toast.makeText(ctx, "Root gagal", Toast.LENGTH_SHORT).show()
            }
        })
        col.addView(Button(ctx).apply {
            text = "PANIC: buka semua lock"
            setOnClickListener {
                val rl = RootLock(applicationInfo.sourceDir)
                if (rl.start()) { rl.gesture(false); rl.statusBar(false); rl.stop() }
            }
        })

        col.addView(TextView(ctx).apply { text = "Pilih game:"; textSize = 16f })
        val lv = ListView(ctx).apply { choiceMode = ListView.CHOICE_MODE_MULTIPLE }
        val apps = packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .distinctBy { it.first }.sortedBy { it.second }
        val names = apps.map { it.second }
        lv.adapter = ArrayAdapter(ctx, android.R.layout.simple_list_item_multiple_choice, names)
        val saved = prefs.getStringSet("games", emptySet()) ?: emptySet()
        apps.forEachIndexed { i, a -> if (saved.contains(a.first)) lv.setItemChecked(i, true) }
        lv.setOnItemClickListener { _, _, pos, _ ->
            val set = apps.filterIndexed { i, _ -> lv.isItemChecked(i) }.map { it.first }.toSet()
            prefs.edit().putStringSet("games", set).apply()
        }
        col.addView(lv, LinearLayout.LayoutParams(-1, 0, 1f))

        setContentView(ScrollView(ctx).apply { addView(col) })
    }
}
