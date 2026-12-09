package com.sleepclone.app

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.NumberPicker
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {
    private var screenStep = 0
    private var targetHour = 8
    private var targetMinute = 0
    private var selectedMelody = 0
    private val melodies = arrayOf("Мягкая арфа", "Утренний рассвет", "Системный рингтон")

    private lateinit var bgWaves: SleepGraphView
    private lateinit var contentBox: View
    private lateinit var tvHeadline: TextView
    private lateinit var tvSubline: TextView
    private lateinit var pickerBox: View
    private lateinit var npHour: NumberPicker
    private lateinit var npMinute: NumberPicker
    private lateinit var tvPhaseStatus: TextView
    private lateinit var btnPrimary: Button
    private lateinit var btnSecondary: Button

    private val updateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val level = intent?.getFloatExtra("LEVEL", 0.3f) ?: 0.3f
            val phase = intent?.getStringExtra("PHASE") ?: "Глубокий сон"
            bgWaves.pushLive(level)
            tvPhaseStatus.text = "Сейчас: $phase"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val prefs = getSharedPreferences("sleep_prefs", MODE_PRIVATE)
        targetHour = prefs.getInt("hour", 8)
        targetMinute = prefs.getInt("min", 0)
        selectedMelody = prefs.getInt("melody", 0)
        if (prefs.getBoolean("onboarded", false)) screenStep = 2

        bgWaves = findViewById(R.id.bgWaves)
        contentBox = findViewById(R.id.contentBox)
        tvHeadline = findViewById(R.id.tvHeadline)
        tvSubline = findViewById(R.id.tvSubline)
        pickerBox = findViewById(R.id.pickerBox)
        npHour = findViewById(R.id.npHour)
        npMinute = findViewById(R.id.npMinute)
        tvPhaseStatus = findViewById(R.id.tvPhaseStatus)
        btnPrimary = findViewById(R.id.btnPrimary)
        btnSecondary = findViewById(R.id.btnSecondary)

        setupPicker(npHour, 0, 23, targetHour) { targetHour = it; prefs.edit().putInt("hour", it).apply(); refreshTimeTexts() }
        setupPicker(npMinute, 0, 59, targetMinute) { targetMinute = it; prefs.edit().putInt("min", it).apply(); refreshTimeTexts() }

        findViewById<View>(R.id.btnInfo).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Как работает умный будильник")
                .setMessage("• Сон идёт циклами по 90 минут (глубокий и лёгкий сон).\n\n• За 30 минут до времени подъёма датчики ловят движения.\n\n• В лёгкой фазе плавно включается мелодия — вы встаёте без тяжести.\n\n• Встряхните телефон утром для повтора через 5 минут.")
                .setPositiveButton("Понятно", null).show()
        }

        btnPrimary.setOnClickListener {
            when (screenStep) {
                0 -> animateToStep(1)
                1 -> { prefs.edit().putBoolean("onboarded", true).apply(); animateToStep(2) }
                2 -> startSleepTracking()
                3 -> stopSleepTracking()
            }
        }

        btnSecondary.setOnClickListener {
            when (screenStep) {
                0, 1 -> { prefs.edit().putBoolean("onboarded", true).apply(); animateToStep(2) }
                2 -> AlertDialog.Builder(this).setTitle("Мелодия пробуждения")
                    .setSingleChoiceItems(melodies, selectedMelody) { d, w ->
                        selectedMelody = w; prefs.edit().putInt("melody", w).apply()
                        btnSecondary.text = "Звук: ${melodies[w]}"; d.dismiss()
                    }.show()
                3 -> animateToStep(0)
            }
        }
        applyStepUI()
    }

    private fun setupPicker(np: NumberPicker, min: Int, max: Int, value: Int, onChange: (Int) -> Unit) {
        np.minValue = min
        np.maxValue = max
        np.value = value
        np.wrapSelectorWheel = true
        np.setFormatter { String.format("%02d", it) }
        try {
            val field = NumberPicker::class.java.getDeclaredField("mSelectionDivider")
            field.isAccessible = true
            field.set(np, ColorDrawable(Color.TRANSPARENT))
        } catch (_: Exception) {}
        np.setOnValueChangedListener { _, _, newVal -> onChange(newVal) }
    }

    private fun animateToStep(next: Int) {
        contentBox.animate().alpha(0f).translationY(20f).setDuration(180).withEndAction {
            screenStep = next
            applyStepUI()
            contentBox.translationY = -20f
            contentBox.animate().alpha(1f).translationY(0f).setDuration(240).start()
        }.start()
    }

    private fun refreshTimeTexts() {
        tvSubline.text = String.format("Помогите мне проснуться в фазе\nлёгкого сна, не позднее %02d:%02d.", targetHour, targetMinute)
        bgWaves.centerMinutes = targetHour * 60 + targetMinute
        bgWaves.invalidate()
    }

    private fun applyStepUI() {
        refreshTimeTexts()
        when (screenStep) {
            0 -> {
                bgWaves.mode = 0
                tvHeadline.text = "Проснувшись во время\nглубокого сна, вы\nбудете уставшим."
                tvSubline.visibility = View.GONE; pickerBox.visibility = View.GONE; tvPhaseStatus.visibility = View.GONE
                btnPrimary.text = "Далее"; btnSecondary.text = "Пропустить"
            }
            1 -> {
                bgWaves.mode = 1
                tvHeadline.text = "Проснувшись во время\nлёгкого сна, вы\nпочувствуете себя\nболее отдохнувшим."
                tvSubline.visibility = View.GONE; pickerBox.visibility = View.GONE; tvPhaseStatus.visibility = View.GONE
                btnPrimary.text = "Начать"; btnSecondary.text = "Пропустить"
            }
            2 -> {
                bgWaves.mode = 2
                tvHeadline.text = "Установите время\nпробуждения на\nзавтра"
                tvSubline.visibility = View.VISIBLE; pickerBox.visibility = View.VISIBLE; tvPhaseStatus.visibility = View.GONE
                btnPrimary.text = "Начать сон"; btnSecondary.text = "Звук: ${melodies[selectedMelody]}"
            }
            3 -> {
                bgWaves.mode = 3
                tvHeadline.text = "Спокойной ночи"
                tvSubline.visibility = View.VISIBLE; pickerBox.visibility = View.VISIBLE; tvPhaseStatus.visibility = View.VISIBLE
                btnPrimary.text = "Проснуться"; btnSecondary.text = "Обучение"
            }
        }
        bgWaves.invalidate()
    }

    private fun startSleepTracking() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
            ActivityCompat.requestPermissions(this, perms.toTypedArray(), 101)
            return
        }
        val intent = Intent(this, SleepService::class.java).apply {
            putExtra("HOUR", targetHour); putExtra("MINUTE", targetMinute); putExtra("MELODY", selectedMelody)
        }
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        animateToStep(3)
    }

    private fun stopSleepTracking() {
        stopService(Intent(this, SleepService::class.java))
        animateToStep(2)
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter("SLEEP_UPDATE")
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(updateReceiver, filter, RECEIVER_NOT_EXPORTED)
        else registerReceiver(updateReceiver, filter)
    }

    override fun onPause() { super.onPause(); unregisterReceiver(updateReceiver) }
}
