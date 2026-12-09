package com.sleepclone.app

import android.app.*
import android.content.Context
import android.content.Intent
import android.hardware.*
import android.media.*
import android.os.*
import java.io.File
import java.util.Calendar
import kotlin.math.*

class SleepService : Service(), SensorEventListener {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var audioTrack: AudioTrack? = null
    private var sensorManager: SensorManager? = null
    private val handler = Handler(Looper.getMainLooper())
    private var targetHour = 7
    private var targetMinute = 30
    private var melodyType = 0
    private var alarmTriggered = false
    private var snoozeUntil = 0L
    private var lastAccel = 9.8f
    private var motionEnergy = 0f

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        targetHour = intent?.getIntExtra("HOUR", 7) ?: 7
        targetMinute = intent?.getIntExtra("MINUTE", 30) ?: 30
        melodyType = intent?.getIntExtra("MELODY", 0) ?: 0
        startForegroundNotif()
        startSensors()
        handler.post(checkLoop)
        return START_STICKY
    }

    private fun startForegroundNotif() {
        val channelId = "sleep_pro_channel"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(channelId, "Sleep Cycle Pro", NotificationManager.IMPORTANCE_LOW))
        val notif = Notification.Builder(this, channelId)
            .setContentTitle("Sleep Cycle Pro • Ночной мониторинг")
            .setContentText("Отслеживание фаз сна по звуку и движению")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .build()
        startForeground(1, notif)
    }

    private fun startSensors() {
        try {
            val tempFile = File(cacheDir, "temp_audio.3gp")
            recorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP)
                setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
                setOutputFile(tempFile.absolutePath)
                prepare(); start()
            }
        } catch (_: Exception) {}

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val v = event?.values ?: return
        val ax = v.getOrElse(0) { 0f }
        val ay = v.getOrElse(1) { 0f }
        val az = v.getOrElse(2) { 0f }
        val mag = sqrt(ax * ax + ay * ay + az * az)
        val delta = abs(mag - lastAccel)
        lastAccel = mag
        if (delta > 0.15f) motionEnergy += delta * 1500f
        if (alarmTriggered && delta > 7.5f) snoozeAlarm()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun snoozeAlarm() {
        alarmTriggered = false
        try { player?.stop(); player?.release(); player = null } catch (_: Exception) {}
        try { audioTrack?.stop(); audioTrack?.release(); audioTrack = null } catch (_: Exception) {}
        snoozeUntil = System.currentTimeMillis() + 5 * 60 * 1000L
        handler.postDelayed(checkLoop, 3000)
    }

    private val checkLoop = object : Runnable {
        override fun run() {
            if (alarmTriggered) return
            if (snoozeUntil > 0L) {
                if (System.currentTimeMillis() >= snoozeUntil) { snoozeUntil = 0L; triggerGentleAlarm() }
                else handler.postDelayed(this, 2000)
                return
            }

            val amp = try { recorder?.maxAmplitude ?: 0 } catch (_: Exception) { 0 }
            val combined = max(amp.toFloat(), motionEnergy)
            motionEnergy *= 0.3f

            val level = (combined / 4000f).coerceIn(0.14f, 0.95f)
            val phase = when {
                level > 0.65f -> "Пробуждение / Движение"
                level > 0.35f -> "Лёгкий сон (REM)"
                else -> "Глубокий сон"
            }

            sendBroadcast(Intent("SLEEP_UPDATE").setPackage(packageName).apply {
                putExtra("LEVEL", level); putExtra("PHASE", phase)
            })

            val now = Calendar.getInstance()
            val nowMins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
            var targetMins = targetHour * 60 + targetMinute
            if (targetMins < nowMins - 720) targetMins += 1440

            val diff = targetMins - nowMins
            if (diff <= 0 || (diff in 1..30 && combined > 2200f)) triggerGentleAlarm()
            else handler.postDelayed(this, 1200)
        }
    }

    private fun triggerGentleAlarm() {
        alarmTriggered = true
        try { recorder?.stop(); recorder?.release(); recorder = null } catch (_: Exception) {}

        if (melodyType == 2) {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            player = MediaPlayer.create(this, uri).apply { isLooping = true; setVolume(0.08f, 0.08f); start() }
            var vol = 0.08f
            val fade = object : Runnable {
                override fun run() {
                    if (vol < 1.0f && player?.isPlaying == true) {
                        vol += 0.04f; player?.setVolume(vol, vol); handler.postDelayed(this, 2000)
                    }
                }
            }
            handler.postDelayed(fade, 2000)
        } else {
            Thread { playSynthMelody(melodyType) }.start()
        }
    }

    private fun playSynthMelody(type: Int) {
        val sr = 22050
        val notes = if (type == 0) doubleArrayOf(261.63, 329.63, 392.00, 493.88, 523.25)
                    else doubleArrayOf(293.66, 369.99, 440.00, 554.37, 587.33)
        val buf = ShortArray(sr * 2)
        val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        audioTrack = AudioTrack(AudioManager.STREAM_ALARM, sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minBuf, buf.size * 2), AudioTrack.MODE_STREAM)
        audioTrack?.play()

        var step = 0
        var gain = 0.05
        while (alarmTriggered) {
            val freq = notes[step % notes.size]
            for (i in buf.indices) {
                val t = i.toDouble() / sr
                val env = exp(-2.2 * t)
                val wave = sin(2.0 * PI * freq * t) + 0.35 * sin(4.0 * PI * freq * t)
                buf[i] = (wave * env * gain * 28000).toInt().coerceIn(-32767, 32767).toShort()
            }
            audioTrack?.write(buf, 0, buf.size)
            step++
            if (gain < 0.95) gain += 0.04
        }
    }

    override fun onDestroy() {
        alarmTriggered = false
        handler.removeCallbacksAndMessages(null)
        try { recorder?.stop(); recorder?.release() } catch (_: Exception) {}
        try { player?.stop(); player?.release() } catch (_: Exception) {}
        try { audioTrack?.stop(); audioTrack?.release() } catch (_: Exception) {}
        sensorManager?.unregisterListener(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
