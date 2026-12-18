package com.hayeon.wakemission.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/**
 * USAGE_ALARM 스트림으로 알람음을 무한 반복하고 진동을 함께 낸다.
 * 무음·진동 모드에서도 들리도록 알람 전용 음량을 90% 로 유지한다.
 */
class AlarmAudio(private val context: Context) {

    private var player: MediaPlayer? = null
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var running = false
    private val handler = Handler(Looper.getMainLooper())

    private val audioManager: AudioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val volumeGuard = object : Runnable {
        override fun run() {
            if (!running) return
            enforceVolume()
            handler.postDelayed(this, 2000)
        }
    }

    fun start() {
        if (running) return
        running = true
        enforceVolume()
        startSound()
        startVibration()
        handler.postDelayed(volumeGuard, 2000)
    }

    private fun enforceVolume() {
        try {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val target = (max * 0.9f).toInt().coerceAtLeast(1)
            if (audioManager.getStreamVolume(AudioManager.STREAM_ALARM) < target) {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "volume enforce failed: ${e.message}")
        }
    }

    private fun startSound() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context, uri)
                isLooping = true
                setVolume(1f, 1f)
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.w(TAG, "MediaPlayer failed, falling back to Ringtone: ${e.message}")
            try {
                ringtone = RingtoneManager.getRingtone(context, uri)?.apply {
                    audioAttributes = attrsFallback()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
                    play()
                }
            } catch (e2: Exception) {
                Log.e(TAG, "ringtone fallback failed", e2)
            }
        }
    }

    private fun attrsFallback(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun startVibration() {
        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 800, 500, 800, 700)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "vibration failed: ${e.message}")
        }
    }

    /** 말하기·듣기 미션에서 소리를 잠깐 줄일 때(ducking). */
    fun duck() {
        try {
            player?.setVolume(DUCK_LEVEL, DUCK_LEVEL)
        } catch (_: Exception) {
        }
        try {
            ringtone?.volume = DUCK_LEVEL
        } catch (_: Exception) {
        }
    }

    fun unduck() {
        try {
            // 음성 인식이 오디오 초점을 가져가며 멈춰 버린 경우도 있어 재생 상태를 확인한다.
            val p = player
            if (running && p != null) {
                if (!p.isPlaying) p.start()
                p.setVolume(1f, 1f)
            }
        } catch (_: Exception) {
        }
        try {
            ringtone?.volume = 1f
        } catch (_: Exception) {
        }
    }

    fun stop() {
        running = false
        handler.removeCallbacks(volumeGuard)
        try {
            player?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "player stop: ${e.message}")
        }
        player = null
        try {
            ringtone?.stop()
        } catch (_: Exception) {
        }
        ringtone = null
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null
    }

    companion object {
        private const val TAG = "AlarmAudio"
        private const val DUCK_LEVEL = 0.12f
    }
}
