package com.gabrielneto.cadence

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

/** O som e a vibração ao marcar. Os dois podem ser desligados nos Ajustes. */
object Retorno {
    internal var sons: SoundPool? = null
    private var parte = 0
    private var completo = 0

    fun iniciar(contexto: Context) {
        if (sons != null) return
        // Som de interface: obedece ao modo silencioso do celular e não para a música.
        val uso = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        sons = SoundPool.Builder().setMaxStreams(3).setAudioAttributes(uso).build().also {
            parte = it.load(contexto, R.raw.marcar_parte, 1)
            completo = it.load(contexto, R.raw.marcar_completo, 1)
        }
    }

    fun marcou(vista: View, fechou: Boolean) {
        if (Ajustes.vibracao) vista.performHapticFeedback(
            if (!fechou) HapticFeedbackConstants.CLOCK_TICK
            else if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY,
        )
        if (Ajustes.som) sons?.play(if (fechou) completo else parte, .6f, .6f, 1, 0, 1f)
    }
}
