package io.github.njko.boardmeeting.son

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/** Échantillons joués par AudioTrack en mode statique : un lecteur par bruitage, relancé à chaque fois. */
private object HautParleurAndroid : HautParleur {
    private val pistes = mutableMapOf<String, AudioTrack>()

    override fun charger(nom: String, pcm: ShortArray, frequence: Int) {
        val piste = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(frequence)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        piste.write(pcm, 0, pcm.size)
        pistes.put(nom, piste)?.release()
    }

    override fun jouer(nom: String) {
        val piste = pistes[nom] ?: return
        if (piste.playState == AudioTrack.PLAYSTATE_PLAYING) piste.pause()
        piste.stop()
        piste.reloadStaticData()
        piste.play()
    }
}

actual fun hautParleur(): HautParleur? = HautParleurAndroid
