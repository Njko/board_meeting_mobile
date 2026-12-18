package io.github.njko.boardmeeting.partie

import kotlin.math.abs

/*
 * Générateur de QR code en Kotlin pur, pour le lien d'invitation (le site utilise vendor/qrcode.min.js).
 * Mode octets, correction d'erreur M comme le site, versions 1 à 10 (jusqu'à 213 octets : bien plus
 * qu'un lien de partie). D'après la norme ISO/IEC 18004 et l'implémentation de référence de Nayuki.
 */

/** Matrice carrée de modules ; true = module sombre. Sans la marge blanche (4 modules à ajouter autour). */
class MatriceQr(val taille: Int, private val modules: BooleanArray) {
    operator fun get(x: Int, y: Int) = modules[y * taille + x]
}

object Qr {
    // Par version (indice 1 à 10), niveau M : octets de correction par bloc, nombre de blocs, total d'octets.
    private val EC_PAR_BLOC = intArrayOf(0, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26)
    private val BLOCS = intArrayOf(0, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5)
    private val TOTAL = intArrayOf(0, 26, 44, 70, 100, 134, 172, 196, 242, 292, 346)
    private val ALIGNEMENTS = arrayOf(
        intArrayOf(), intArrayOf(), intArrayOf(6, 18), intArrayOf(6, 22), intArrayOf(6, 26), intArrayOf(6, 30),
        intArrayOf(6, 34), intArrayOf(6, 22, 38), intArrayOf(6, 24, 42), intArrayOf(6, 26, 46), intArrayOf(6, 28, 50),
    )
    const val VERSION_MAX = 10

    private fun octetsDeDonnees(v: Int) = TOTAL[v] - EC_PAR_BLOC[v] * BLOCS[v]

    /** Le QR code du texte (UTF-8), ou null s'il est trop long. [masque] force un masque (essais). */
    fun encoder(texte: String, masque: Int? = null): MatriceQr? {
        val donnees = texte.encodeToByteArray()
        val version = (1..VERSION_MAX).firstOrNull { v -> 4 + (if (v < 10) 8 else 16) + 8 * donnees.size <= octetsDeDonnees(v) * 8 }
            ?: return null
        return Construction(version, codewords(version, donnees)).dessiner(masque)
    }

    /** Bits de données (mode octets), bourrage, blocs Reed-Solomon entrelacés. */
    private fun codewords(v: Int, donnees: ByteArray): IntArray {
        val capacite = octetsDeDonnees(v) * 8
        val bits = ArrayList<Boolean>(capacite)
        fun ajouter(valeur: Int, n: Int) { for (i in n - 1 downTo 0) bits.add((valeur ushr i) and 1 == 1) }
        ajouter(0b0100, 4)
        ajouter(donnees.size, if (v < 10) 8 else 16)
        for (o in donnees) ajouter(o.toInt() and 0xff, 8)
        ajouter(0, minOf(4, capacite - bits.size))
        ajouter(0, (8 - bits.size % 8) % 8)
        var bourrage = 0xEC
        while (bits.size < capacite) { ajouter(bourrage, 8); bourrage = bourrage xor 0xEC xor 0x11 }
        val octets = IntArray(bits.size / 8) { i -> (0 until 8).fold(0) { acc, j -> (acc shl 1) or (if (bits[i * 8 + j]) 1 else 0) } }

        val nbBlocs = BLOCS[v]
        val ec = EC_PAR_BLOC[v]
        val courts = nbBlocs - TOTAL[v] % nbBlocs
        val longueurCourte = TOTAL[v] / nbBlocs - ec
        val diviseur = diviseurRs(ec)
        val blocs = ArrayList<IntArray>()
        val corrections = ArrayList<IntArray>()
        var k = 0
        for (b in 0 until nbBlocs) {
            val n = longueurCourte + if (b < courts) 0 else 1
            val bloc = octets.copyOfRange(k, k + n)
            k += n
            blocs.add(bloc)
            corrections.add(resteRs(bloc, diviseur))
        }
        val sortie = ArrayList<Int>(TOTAL[v])
        for (i in 0..longueurCourte) for (bloc in blocs) if (i < bloc.size) sortie.add(bloc[i])
        for (i in 0 until ec) for (c in corrections) sortie.add(c[i])
        return sortie.toIntArray()
    }

    private fun multiplier(x: Int, y: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor (((y ushr i) and 1) * x)
        }
        return z
    }

    private fun diviseurRs(degre: Int): IntArray {
        val r = IntArray(degre)
        r[degre - 1] = 1
        var racine = 1
        repeat(degre) {
            for (j in 0 until degre) {
                r[j] = multiplier(r[j], racine)
                if (j + 1 < degre) r[j] = r[j] xor r[j + 1]
            }
            racine = multiplier(racine, 0x02)
        }
        return r
    }

    private fun resteRs(donnees: IntArray, diviseur: IntArray): IntArray {
        val r = IntArray(diviseur.size)
        for (o in donnees) {
            val facteur = o xor r[0]
            for (i in 0 until r.size - 1) r[i] = r[i + 1]
            r[r.size - 1] = 0
            for (i in r.indices) r[i] = r[i] xor multiplier(diviseur[i], facteur)
        }
        return r
    }

    private class Construction(val version: Int, val donnees: IntArray) {
        val taille = version * 4 + 17
        val modules = BooleanArray(taille * taille)
        val fonction = BooleanArray(taille * taille)

        fun fixer(x: Int, y: Int, sombre: Boolean) {
            modules[y * taille + x] = sombre
            fonction[y * taille + x] = true
        }

        fun dessiner(forcer: Int?): MatriceQr {
            motifs()
            placerDonnees()
            val masque = forcer ?: (0..7).minBy { m ->
                appliquerMasque(m)
                formats(m)
                penalite().also { appliquerMasque(m) }
            }
            appliquerMasque(masque)
            formats(masque)
            return MatriceQr(taille, modules)
        }

        private fun motifs() {
            for (i in 0 until taille) {
                fixer(6, i, i % 2 == 0)
                fixer(i, 6, i % 2 == 0)
            }
            for ((cx, cy) in listOf(3 to 3, taille - 4 to 3, 3 to taille - 4)) {
                for (dy in -4..4) for (dx in -4..4) {
                    val d = maxOf(abs(dx), abs(dy))
                    val x = cx + dx
                    val y = cy + dy
                    if (x in 0 until taille && y in 0 until taille) fixer(x, y, d != 2 && d != 4)
                }
            }
            val pos = ALIGNEMENTS[version]
            val dernier = pos.size - 1
            for (i in pos.indices) for (j in pos.indices) {
                if ((i == 0 && j == 0) || (i == 0 && j == dernier) || (i == dernier && j == 0)) continue
                for (dy in -2..2) for (dx in -2..2) fixer(pos[i] + dx, pos[j] + dy, maxOf(abs(dx), abs(dy)) != 1)
            }
            formats(0)
            if (version >= 7) {
                var reste = version
                repeat(12) { reste = (reste shl 1) xor ((reste ushr 11) * 0x1F25) }
                val bits = (version shl 12) or reste
                for (i in 0 until 18) {
                    val bit = (bits ushr i) and 1 == 1
                    val a = taille - 11 + i % 3
                    val b = i / 3
                    fixer(a, b, bit)
                    fixer(b, a, bit)
                }
            }
        }

        /** Informations de format : niveau M (bits 00) et masque, code BCH. */
        fun formats(masque: Int) {
            val d = masque // niveau M = 00
            var reste = d
            repeat(10) { reste = (reste shl 1) xor ((reste ushr 9) * 0x537) }
            val bits = ((d shl 10) or reste) xor 0x5412
            fun bit(i: Int) = (bits ushr i) and 1 == 1
            for (i in 0..5) fixer(8, i, bit(i))
            fixer(8, 7, bit(6))
            fixer(8, 8, bit(7))
            fixer(7, 8, bit(8))
            for (i in 9 until 15) fixer(14 - i, 8, bit(i))
            for (i in 0 until 8) fixer(taille - 1 - i, 8, bit(i))
            for (i in 8 until 15) fixer(8, taille - 15 + i, bit(i))
            fixer(8, taille - 8, true)
        }

        private fun placerDonnees() {
            var i = 0
            var droite = taille - 1
            while (droite >= 1) {
                if (droite == 6) droite = 5
                for (vert in 0 until taille) for (j in 0..1) {
                    val x = droite - j
                    val montant = ((droite + 1) and 2) == 0
                    val y = if (montant) taille - 1 - vert else vert
                    if (!fonction[y * taille + x] && i < donnees.size * 8) {
                        modules[y * taille + x] = (donnees[i ushr 3] ushr (7 - (i and 7))) and 1 == 1
                        i++
                    }
                }
                droite -= 2
            }
        }

        fun appliquerMasque(m: Int) {
            for (y in 0 until taille) for (x in 0 until taille) {
                val inverser = when (m) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> x * y % 2 + x * y % 3 == 0
                    6 -> (x * y % 2 + x * y % 3) % 2 == 0
                    else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                }
                val k = y * taille + x
                if (inverser && !fonction[k]) modules[k] = !modules[k]
            }
        }

        /** Pénalité de la norme (séries, carrés 2×2, motifs de repère, équilibre sombre/clair). */
        fun penalite(): Int {
            fun m(x: Int, y: Int) = modules[y * taille + x]
            var total = 0
            val motif = booleanArrayOf(true, false, true, true, true, false, true)
            for (sens in 0..1) {
                for (a in 0 until taille) {
                    fun lire(b: Int) = if (sens == 0) m(b, a) else m(a, b)
                    var serie = 1
                    for (b in 1 until taille) {
                        if (lire(b) == lire(b - 1)) {
                            serie++
                        } else {
                            if (serie >= 5) total += 3 + serie - 5
                            serie = 1
                        }
                    }
                    if (serie >= 5) total += 3 + serie - 5
                    for (b in 0..taille - 7) {
                        if ((0 until 7).all { lire(b + it) == motif[it] }) {
                            val avant = (b - 4 until b).all { it < 0 || !lire(it) }
                            val apres = (b + 7 until b + 11).all { it >= taille || !lire(it) }
                            if (avant || apres) total += 40
                        }
                    }
                }
            }
            for (y in 0 until taille - 1) for (x in 0 until taille - 1) {
                val c = m(x, y)
                if (c == m(x + 1, y) && c == m(x, y + 1) && c == m(x + 1, y + 1)) total += 3
            }
            val sombres = modules.count { it }
            val n = taille * taille
            total += ((abs(sombres * 20 - n * 10) + n - 1) / n - 1) * 10
            return total
        }
    }
}
