package com.sleepclone.app

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.TimePickerDialog
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private var targetHour = 7
    private var targetMinute = 30
    private var selectedMelody = 0
    private var isTracking = false
    private lateinit var sleepGraph: SleepGraphView
    private lateinit var tvPhaseLabel: TextView
    private lateinit var tvGraphTitle: TextView
    private val melodies = arrayOf("Мягкая арфа", "Утренний рассвет", "Системный рингтон")

    private val updateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val level = intent?.getFloatExtra("LEVEL", 0.5f) ?: 0.5f
            val phase = intent?.getStringExtra("PHASE") ?: "Лёгкий сон"
            sleepGraph.addPoint(level)
            tvPhaseLabel.text = phase
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val prefs = getSharedPreferences("sleep_prefs", MODE_PRIVATE)
        targetHour = prefs.getInt("hour", 7)
        targetMinute = prefs.getInt("min", 30)
        selectedMelody = prefs.getInt("melody", 0)

        val tvClock = findViewById<TextView>(R.id.tvClock)
        val tvWindow = findViewById<TextView>(R.id.tvWindow)
        val tvStatus = findViewById<TextView>(R.id.tvStatus)
        val btnPick = findViewById<Button>(R.id.btnPickTime)
        val btnMelody = findViewById<Button>(R.id.btnMelody)
        val btnStart = findViewById<Button>(R.id.btnStart)
        sleepGraph = findViewById(R.id.sleepGraph)
        tvPhaseLabel = findViewById(R.id.tvPhaseLabel)
        tvGraphTitle = findViewById(R.id.tvGraphTitle)

        ObjectAnimator.ofPropertyValuesHolder(
            btnStart,
            PropertyValuesHolder.ofFloat("scaleX", 1f, 1.03f),
            PropertyValuesHolder.ofFloat("scaleY", 1f, 1.03f)
        ).apply {
            duration = 1400; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE; start()
        }

        fun updateLabels() {
            tvClock.text = String.format(Locale.getDefault(), "%02d:%02d", targetHour, targetMinute)
            var sMin = targetMinute - 30
            var sHour = targetHour
            if (sMin < 0) { sMin += 60; sHour = if (sHour == 0) 23 else sHour - 1 }
            tvWindow.text = String.format(Locale.getDefault(), "Умное окно: %02d:%02d – %02d:%02d", sHour, sMin, targetHour, targetMinute)
            btnMelody.text = "Звук: ${melodies[selectedMelody]}"
            prefs.edit().putInt("hour", targetHour).putInt("min", targetMinute).putInt("melody", selectedMelody).apply()
        }
        updateLabels()

        btnPick.setOnClickListener {
            TimePickerDialog(this, { _, h, m -> targetHour = h; targetMinute = m; updateLabels() }, targetHour, targetMinute, true).show()
        }

        btnMelody.setOnClickListener {
            AlertDialog.Builder(this).setTitle("Мелодия пробуждения")
                .setSingleChoiceItems(melodies, selectedMelody) { d, which -> selectedMelody = which; updateLabels(); d.dismiss() }.show()
        }

        btnStart.setOnClickListener {
            if (!isTracking) {
                if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
                    ActivityCompat.requestPermissions(this, perms.toTypedArray(), 101)
                    return@setOnClickListener
                }
                val intent = Intent(this, SleepService::class.java).apply {
                    putExtra("HOUR", targetHour); putExtra("MINUTE", targetMinute); putExtra("MELODY", selectedMelody)
                }
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
                isTracking = true; sleepGraph.resetLive()
                tvGraphTitle.text = "ЗВУКОВЫЕ ВОЛНЫ (LIVE)"
                btnStart.text = "ПРОСНУТЬСЯ И ОСТАНОВИТЬ"
                tvPhaseLabel.text = "Анализ фаз..."
                tvStatus.text = "Ночной режим активен. Волны реагируют на движения. Можно заблокировать экран."
            } else {
                stopService(Intent(this, SleepService::class.java))
                isTracking = false; sleepGraph.isLiveMode = false; sleepGraph.invalidate()
                tvGraphTitle.text = "ГРАФИК ПРОШЕДШЕЙ НОЧИ"
                btnStart.text = "НАЧАТЬ СОН"
                tvPhaseLabel.text = "Сон завершён"
                tvStatus.text = "Доброе утро! График фаз сна построен."
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter("SLEEP_UPDATE")
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(updateReceiver, filter, RECEIVER_NOT_EXPORTED)
        else registerReceiver(updateReceiver, filter)
    }

    override fun onPause() { super.onPause(); unregisterReceiver(updateReceiver) }
}
