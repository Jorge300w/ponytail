package com.swipeclean.util

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.view.HapticFeedbackConstants
import android.view.View

/** Clic corto + háptica al completar un deslizamiento. Sin archivos de audio. */
class Feedback(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)

    // Puede fallar si el sistema no tiene recursos de audio libres: entonces solo hay háptica.
    private val tones = runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 30) }.getOrNull()

    fun swiped(view: View, keep: Boolean, soundOn: Boolean) {
        view.performHapticFeedback(if (keep) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.REJECT)
        // Respeta el modo silencio y el de vibración del teléfono.
        if (soundOn && audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            tones?.startTone(if (keep) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_BEEP2, 60)
        }
    }

    fun release() = tones?.release()
}
