package io.github.njko.boardmeeting.liaison

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/*
 * Petits outils partagés par la liaison : JSON écrit exactement comme `JSON.stringify` (les empreintes,
 * identifiants d'événements Nostr et sujets sont des hachages de ce texte), base64url, base62, hexadécimal.
 */

/** Texte JSON identique à `JSON.stringify` du navigateur pour des chaînes, entiers, booléens, tableaux, objets. */
fun jsonJs(e: JsonElement): String = StringBuilder().also { ecrire(e, it) }.toString()

/** Raccourci : tableau JSON de chaînes, nombres ou éléments, écrit comme `JSON.stringify([...])`. */
fun jsonJs(vararg elements: Any?): String = jsonJs(JsonArray(elements.map { versJson(it) }))

fun versJson(x: Any?): JsonElement = when (x) {
    null -> JsonNull
    is JsonElement -> x
    is String -> JsonPrimitive(x)
    is Number -> JsonPrimitive(x)
    is Boolean -> JsonPrimitive(x)
    is List<*> -> JsonArray(x.map { versJson(it) })
    is Map<*, *> -> JsonObject(x.entries.associate { (k, v) -> k.toString() to versJson(v) })
    else -> error("type non pris en charge : $x")
}

private fun ecrire(e: JsonElement, sb: StringBuilder) {
    when (e) {
        is JsonNull -> sb.append("null")
        is JsonPrimitive -> when {
            e.isString -> chaine(e.content, sb)
            e.content == "true" || e.content == "false" -> sb.append(e.content)
            else -> sb.append(nombreJs(e.content))
        }
        is JsonArray -> {
            sb.append('[')
            e.forEachIndexed { i, x ->
                if (i > 0) sb.append(',')
                ecrire(x, sb)
            }
            sb.append(']')
        }
        is JsonObject -> {
            sb.append('{')
            var premier = true
            for ((k, v) in e) {
                if (!premier) sb.append(',')
                premier = false
                chaine(k, sb)
                sb.append(':')
                ecrire(v, sb)
            }
            sb.append('}')
        }
    }
}

/** Écrit un nombre comme Number.prototype.toString de JavaScript (-0 → 0, 1e21 → 1e+21, NaN → null). */
internal fun nombreJs(texte: String): String {
    if (texte.all { it.isDigit() || it == '-' } && texte.trimStart('-').length in 1..15) {
        return texte.toLong().toString()
    }
    val d = texte.toDoubleOrNull() ?: return texte
    if (d.isNaN() || d.isInfinite()) return "null"
    if (d == 0.0) return "0"
    // Chiffres significatifs les plus courts (toString de Kotlin) puis exposant décimal n : |d| = 0,chiffres × 10^n.
    val brut = kotlin.math.abs(d).toString().uppercase()
    val (mantisse, exp) = if ('E' in brut) brut.substringBefore('E') to brut.substringAfter('E').toInt() else brut to 0
    val entiere = mantisse.substringBefore('.')
    val decimale = mantisse.substringAfter('.', "")
    var chiffres = (entiere + decimale).trimStart('0')
    val zerosEnTete = (entiere + decimale).length - chiffres.length
    chiffres = chiffres.trimEnd('0')
    val k = chiffres.length
    val n = entiere.length - zerosEnTete + exp
    val signe = if (d < 0) "-" else ""
    val corps = when {
        n in k..21 -> chiffres + "0".repeat(n - k)
        n in 1..21 -> chiffres.substring(0, n) + "." + chiffres.substring(n)
        n in -5..0 -> "0." + "0".repeat(-n) + chiffres
        else -> {
            val e = n - 1
            val tete = if (k == 1) chiffres else chiffres[0] + "." + chiffres.substring(1)
            tete + "e" + (if (e >= 0) "+" else "-") + kotlin.math.abs(e)
        }
    }
    return signe + corps
}

private fun chaine(s: String, sb: StringBuilder) {
    sb.append('"')
    var i = 0
    while (i < s.length) {
        val c = s[i]
        when {
            c == '"' -> sb.append("\\\"")
            c == '\\' -> sb.append("\\\\")
            c == '\b' -> sb.append("\\b")
            c == '\u000C' -> sb.append("\\f")
            c == '\n' -> sb.append("\\n")
            c == '\r' -> sb.append("\\r")
            c == '\t' -> sb.append("\\t")
            c < ' ' -> sb.append("\\u").append(c.code.toString(16).padStart(4, '0'))
            c.isHighSurrogate() && i + 1 < s.length && s[i + 1].isLowSurrogate() -> {
                sb.append(c).append(s[i + 1])
                i++
            }
            c.isSurrogate() -> sb.append("\\u").append(c.code.toString(16).padStart(4, '0'))
            else -> sb.append(c)
        }
        i++
    }
    sb.append('"')
}

internal val jsonLecteur = Json { isLenient = false }

/** JSON reçu, ou null s'il n'est pas lisible. */
fun lireJson(texte: String): JsonElement? = try {
    jsonLecteur.parseToJsonElement(texte)
} catch (_: Exception) {
    null
}

@OptIn(ExperimentalEncodingApi::class)
private val base64Url = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

@OptIn(ExperimentalEncodingApi::class)
fun versBase64Url(octets: ByteArray): String = base64Url.encode(octets).trimEnd('=')

/** Base64url sans remplissage, canonique (comme Trystero) ; null si invalide. */
@OptIn(ExperimentalEncodingApi::class)
fun depuisBase64Url(texte: String): ByteArray? {
    if (texte.isEmpty() || !texte.all { it.isLetterOrDigit() && it.code < 128 || it == '-' || it == '_' }) return null
    val octets = try {
        base64Url.decode(texte)
    } catch (_: Exception) {
        return null
    }
    return octets.takeIf { versBase64Url(it) == texte }
}

fun ByteArray.hexa(): String = joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

fun depuisHexa(texte: String): ByteArray = ByteArray(texte.length / 2) { texte.substring(2 * it, 2 * it + 2).toInt(16).toByte() }

const val ALPHABET_BASE62 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"

/** Les [longueur] derniers chiffres en base 62 du grand entier (gros-boutiste) [octets], comme Trystero. */
fun base62(octets: ByteArray, longueur: Int): String {
    val nombre = octets.map { it.toInt() and 0xff }.toIntArray()
    val chiffres = CharArray(longueur)
    for (i in longueur - 1 downTo 0) {
        var reste = 0
        for (j in nombre.indices) {
            val v = reste * 256 + nombre[j]
            nombre[j] = v / 62
            reste = v % 62
        }
        chiffres[i] = ALPHABET_BASE62[reste]
    }
    return chiffres.concatToString()
}

/** Identifiant aléatoire en base 62 (genId de Trystero). */
fun nouvelIdentifiant(longueur: Int, aleatoire: (Int) -> ByteArray): String {
    val sb = StringBuilder()
    while (sb.length < longueur) {
        for (o in aleatoire(longueur + 8)) {
            val b = o.toInt() and 0xff
            if (b < 248 && sb.length < longueur) sb.append(ALPHABET_BASE62[b % 62])
        }
    }
    return sb.toString()
}
