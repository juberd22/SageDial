package com.sagedial.app.util

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.SoundEffectConstants
import android.view.View

class KeypadFeedbackHelper(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private var toneGenerator: ToneGenerator? = try {
        // Gentle, subtle volume (26 out of 100) on system stream
        ToneGenerator(AudioManager.STREAM_SYSTEM, 26)
    } catch (_: Exception) {
        null
    }

    fun playKeyTap(view: View?, digit: String, hapticsEnabled: Boolean, soundEnabled: Boolean) {
        if (hapticsEnabled) triggerCrispHaptic(strong = false)
        if (soundEnabled) playDigitTone(view, digit)
    }

    fun playSoftTap(view: View?, hapticsEnabled: Boolean, soundEnabled: Boolean) {
        if (hapticsEnabled) triggerCrispHaptic(strong = false)
        if (soundEnabled && isRingerNormal()) {
            view?.playSoundEffect(SoundEffectConstants.CLICK)
        }
    }

    fun playStrongTap(view: View?, hapticsEnabled: Boolean, soundEnabled: Boolean) {
        if (hapticsEnabled) triggerCrispHaptic(strong = true)
        if (soundEnabled && isRingerNormal()) {
            view?.playSoundEffect(SoundEffectConstants.CLICK)
        }
    }

    private fun triggerCrispHaptic(strong: Boolean) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val effectId = if (strong) {
                    VibrationEffect.EFFECT_HEAVY_CLICK
                } else {
                    VibrationEffect.EFFECT_CLICK
                }
                vib.vibrate(VibrationEffect.createPredefined(effectId))
            } else {
                val durationMs = if (strong) 28L else 18L
                val amplitude = if (strong) 180 else 110
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            }
        } catch (_: Exception) {
            // Ignore devices without vibrator permissions/hardware
        }
    }

    private fun isRingerNormal(): Boolean {
        val mode = audioManager?.ringerMode ?: return false
        return mode == AudioManager.RINGER_MODE_NORMAL
    }

    private fun playDigitTone(view: View?, digit: String) {
        if (!isRingerNormal()) return
        val tone = when (digit) {
            "0" -> ToneGenerator.TONE_DTMF_0
            "1" -> ToneGenerator.TONE_DTMF_1
            "2" -> ToneGenerator.TONE_DTMF_2
            "3" -> ToneGenerator.TONE_DTMF_3
            "4" -> ToneGenerator.TONE_DTMF_4
            "5" -> ToneGenerator.TONE_DTMF_5
            "6" -> ToneGenerator.TONE_DTMF_6
            "7" -> ToneGenerator.TONE_DTMF_7
            "8" -> ToneGenerator.TONE_DTMF_8
            "9" -> ToneGenerator.TONE_DTMF_9
            "*" -> ToneGenerator.TONE_DTMF_S
            "#" -> ToneGenerator.TONE_DTMF_P
            else -> null
        }

        if (tone != null && toneGenerator != null) {
            try {
                toneGenerator?.startTone(tone, 55)
            } catch (_: Exception) {
                view?.playSoundEffect(SoundEffectConstants.CLICK)
            }
        } else {
            view?.playSoundEffect(SoundEffectConstants.CLICK)
        }
    }

    fun release() {
        try {
            toneGenerator?.release()
        } catch (_: Exception) {
            // Ignore
        }
        toneGenerator = null
    }
}
