package io.github.njko.boardmeeting.son

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip

/** Échantillons joués par javax.sound : un clip par bruitage, rembobiné à chaque fois. */
private object HautParleurBureau : HautParleur {
    private val clips = mutableMapOf<String, Clip>()

    override fun charger(nom: String, pcm: ShortArray, frequence: Int) {
        val octets = ByteArray(pcm.size * 2)
        pcm.forEachIndexed { i, s ->
            octets[2 * i] = (s.toInt() and 0xFF).toByte()
            octets[2 * i + 1] = (s.toInt() shr 8).toByte()
        }
        val clip = AudioSystem.getClip()
        clip.open(AudioFormat(frequence.toFloat(), 16, 1, true, false), octets, 0, octets.size)
        clips.put(nom, clip)?.close()
    }

    override fun jouer(nom: String) {
        val clip = clips[nom] ?: return
        clip.stop()
        clip.framePosition = 0
        clip.start()
    }
}

actual fun hautParleur(): HautParleur? = HautParleurBureau
