package io.github.njko.boardmeeting.partie

import java.io.File

/** Une clé = un fichier texte dans [dossier] ; écriture atomique (fichier temporaire puis renommage). */
class StockageFichiers(private val dossier: File) : Stockage {
    private fun fichier(cle: String) = File(dossier, cle.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".json")

    override fun lire(cle: String): String? = try {
        fichier(cle).takeIf { it.isFile }?.readText()
    } catch (_: Exception) {
        null
    }

    override fun ecrire(cle: String, valeur: String?) {
        try {
            val f = fichier(cle)
            if (valeur == null) {
                f.delete()
                return
            }
            dossier.mkdirs()
            val provisoire = File(dossier, f.name + ".tmp")
            provisoire.writeText(valeur)
            if (!provisoire.renameTo(f)) {
                f.delete()
                provisoire.renameTo(f)
            }
        } catch (_: Exception) {
            // Stockage indisponible : la partie continue, elle ne pourra simplement pas être reprise.
        }
    }
}
