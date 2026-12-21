package io.github.njko.boardmeeting.son

import io.github.njko.boardmeeting.partie.stockageLocal
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.random.Random

/*
 * Bruitages du touché-coulé, synthétisés en Kotlin pur (aucun fichier son) comme le site les synthétise
 * avec Web Audio (js/son.js) : cliquet des manivelles, « boum » du canon, plouf, impact, cloche « à vous ».
 * La plateforme ne fait que jouer les échantillons (AudioTrack sur Android, javax.sound sur ordinateur).
 */

/** Échantillons PCM 16 bits mono à [Synthese.FREQUENCE] Hz. */
object Synthese {
    const val FREQUENCE = 22050

    private fun echantillons(duree: Double) = DoubleArray((duree * FREQUENCE).toInt())

    /** Enveloppe exponentielle de [crete] vers 0,001 en [duree] secondes, à partir de [debut]. */
    private fun enveloppe(t: Double, debut: Double, crete: Double, duree: Double): Double {
        if (t < debut || t > debut + duree) return 0.0
        return crete * exp(ln(0.001 / crete) * (t - debut) / duree)
    }

    /** Fréquence qui glisse exponentiellement de [de] à [a] en [duree] secondes. */
    private fun glisse(t: Double, de: Double, a: Double, duree: Double) = if (t >= duree) a else de * exp(ln(a / de) * t / duree)

    /** Filtre biquad passe-bande (RBJ), appliqué sur place. */
    private fun passeBande(x: DoubleArray, frequence: Double, q: Double) {
        val w = 2 * PI * frequence / FREQUENCE
        val alpha = sin(w) / (2 * q)
        val cosw = kotlin.math.cos(w)
        val a0 = 1 + alpha
        val b0 = alpha / a0
        val b2 = -alpha / a0
        val a1 = -2 * cosw / a0
        val a2 = (1 - alpha) / a0
        var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0
        for (i in x.indices) {
            val y = b0 * x[i] + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x[i]; y2 = y1; y1 = y
            x[i] = y
        }
    }

    /** Passe-bas à un pôle dont la coupure suit [coupure] (en Hz) au fil du temps. */
    private fun passeBas(x: DoubleArray, coupure: (Double) -> Double) {
        var y = 0.0
        for (i in x.indices) {
            val a = 1 - exp(-2 * PI * coupure(i.toDouble() / FREQUENCE) / FREQUENCE)
            y += a * (x[i] - y)
            x[i] = y
        }
    }

    private fun bruit(n: Int, graine: Int) = Random(graine).let { r -> DoubleArray(n) { r.nextDouble() * 2 - 1 } }

    private fun pcm(x: DoubleArray, gain: Double = 1.0): ShortArray {
        val max = x.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-9)
        val g = gain * 0.9 / max
        return ShortArray(x.size) { (x[it] * g * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort() }
    }

    /** Cliquet : un claquement sec et métallique, à chaque cran. */
    fun cliquet(): ShortArray {
        val x = echantillons(0.045)
        val b = bruit(x.size, 7)
        passeBande(b, 3200.0, 3.0)
        for (i in x.indices) {
            val t = i.toDouble() / FREQUENCE
            val carre = if (sin(2 * PI * 1400 * t) >= 0) 1.0 else -1.0
            x[i] = b[i] * enveloppe(t, 0.0, 0.5, 0.035) * 4 + carre * enveloppe(t, 0.0, 0.06, 0.02)
        }
        return pcm(x, 0.55)
    }

    /** Boum : détonation (bruit filtré qui s'assourdit) et grondement grave qui descend. */
    fun boum(): ShortArray {
        val x = echantillons(1.3)
        val b = bruit(x.size, 11)
        passeBas(b) { t -> glisse(t, 1800.0, 90.0, 1.0) }
        var phase = 0.0
        for (i in x.indices) {
            val t = i.toDouble() / FREQUENCE
            phase += 2 * PI * glisse(t, 120.0, 35.0, 0.6) / FREQUENCE
            x[i] = b[i] * enveloppe(t, 0.0, 1.0, 1.2) * 3 + sin(phase) * enveloppe(t, 0.0, 0.9, 0.7)
        }
        return pcm(x)
    }

    /** Plouf : le tir tombe à l'eau (gerbe de bruit doux et bulle qui remonte). */
    fun plouf(): ShortArray {
        val x = echantillons(0.7)
        val b = bruit(x.size, 13)
        passeBas(b) { t -> glisse(t, 2500.0, 300.0, 0.6) }
        var phase = 0.0
        for (i in x.indices) {
            val t = i.toDouble() / FREQUENCE
            phase += 2 * PI * glisse(t, 260.0, 720.0, 0.18) / FREQUENCE
            x[i] = b[i] * enveloppe(t, 0.0, 0.8, 0.6) * 2.5 + sin(phase) * enveloppe(t, 0.02, 0.35, 0.2)
        }
        return pcm(x, 0.7)
    }

    /** Impact : le tir touche un navire (craquement métallique et grondement). */
    fun impact(): ShortArray {
        val x = echantillons(0.9)
        val b = bruit(x.size, 17)
        val c = b.copyOf()
        passeBas(b) { t -> glisse(t, 3000.0, 120.0, 0.8) }
        passeBande(c, 1800.0, 6.0)
        var phase = 0.0
        for (i in x.indices) {
            val t = i.toDouble() / FREQUENCE
            phase += 2 * PI * glisse(t, 90.0, 40.0, 0.5) / FREQUENCE
            x[i] = b[i] * enveloppe(t, 0.0, 1.0, 0.8) * 3 + c[i] * enveloppe(t, 0.0, 1.0, 0.25) * 6 + sin(phase) * enveloppe(t, 0.0, 0.8, 0.6)
        }
        return pcm(x, 0.9)
    }

    /** À vous : deux notes de cloche de bord, quand le tour revient à ce joueur. */
    fun aVous(): ShortArray {
        val x = echantillons(0.85)
        for (i in x.indices) {
            val t = i.toDouble() / FREQUENCE
            x[i] = sin(2 * PI * 988 * t) * enveloppe(t, 0.0, 0.25, 0.6) + sin(2 * PI * 1319 * t) * enveloppe(t, 0.16, 0.25, 0.6)
        }
        return pcm(x, 0.5)
    }
}

/** Lecteur d'échantillons de la plateforme : [charger] une fois, puis [jouer] autant qu'on veut. */
interface HautParleur {
    fun charger(nom: String, pcm: ShortArray, frequence: Int)
    fun jouer(nom: String)
}

/** Haut-parleur de cet appareil, ou null s'il n'y en a pas (ou pas encore). */
expect fun hautParleur(): HautParleur?

enum class Bruitage(val synthese: () -> ShortArray) {
    CLIQUET(Synthese::cliquet),
    BOUM(Synthese::boum),
    PLOUF(Synthese::plouf),
    IMPACT(Synthese::impact),
    A_VOUS(Synthese::aVous),
}

/** Les bruitages du jeu ; le choix « son coupé » est gardé sur l'appareil, comme sur le site. */
object Son {
    private const val CLE = "son"
    private val charges = mutableSetOf<Bruitage>()

    var coupe: Boolean
        get() = stockageLocal()?.lire(CLE) == "coupe"
        set(valeur) {
            stockageLocal()?.ecrire(CLE, if (valeur) "coupe" else null)
        }

    fun jouer(b: Bruitage) {
        if (coupe) return
        val hp = hautParleur() ?: return
        try {
            if (charges.add(b)) hp.charger(b.name, b.synthese(), Synthese.FREQUENCE)
            hp.jouer(b.name)
        } catch (_: Exception) {
            // Pas de son sur cet appareil : le jeu continue en silence.
        }
    }
}
