package io.github.njko.boardmeeting.liaison

import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Cryptographie de la liaison avec les API Java (Android et ordinateur). */
object CryptoJvm : CryptoTrystero {
    private val hasard = SecureRandom()

    override fun aleatoire(n: Int): ByteArray = ByteArray(n).also(hasard::nextBytes)

    override fun sha256(donnees: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(donnees)

    override fun hmacSha256(cle: ByteArray, donnees: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(cle, "HmacSHA256"))
            doFinal(donnees)
        }

    override fun pbkdf2Sha256(motDePasse: ByteArray, sel: ByteArray, iterations: Int, octets: Int): ByteArray {
        // PBEKeySpec prend des caractères : le code de partie est en ASCII, l'encodage UTF-8 est donc le même.
        val spec = PBEKeySpec(motDePasse.decodeToString().toCharArray(), sel, iterations, octets * 8)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    override fun aesGcmChiffrer(cle: ByteArray, iv: ByteArray, clair: ByteArray, aad: ByteArray): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(cle, "AES"), GCMParameterSpec(128, iv))
            updateAAD(aad)
            doFinal(clair)
        }

    override fun aesGcmDechiffrer(cle: ByteArray, iv: ByteArray, chiffre: ByteArray, aad: ByteArray): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(cle, "AES"), GCMParameterSpec(128, iv))
            updateAAD(aad)
            doFinal(chiffre)
        }

    private val parametresP256: ECParameterSpec by lazy {
        AlgorithmParameters.getInstance("EC").run {
            init(ECGenParameterSpec("secp256r1"))
            getParameterSpec(ECParameterSpec::class.java)
        }
    }
    private val ordreP256 = BigInteger(1, ORDRE_P256)

    override fun nouvelleCleP256(): CleP256 {
        val paire = KeyPairGenerator.getInstance("EC").run {
            initialize(ECGenParameterSpec("secp256r1"), hasard)
            generateKeyPair()
        }
        val pub = paire.public as ECPublicKey
        val priv = paire.private as ECPrivateKey
        return object : CleP256 {
            override val x = octets32(pub.w.affineX)
            override val y = octets32(pub.w.affineY)
            override fun signer(donnees: ByteArray): ByteArray {
                val der = Signature.getInstance("SHA256withECDSA").run {
                    initSign(priv)
                    update(donnees)
                    sign()
                }
                return p1363Bas(der)
            }
        }
    }

    override fun verifierP256(x: ByteArray, y: ByteArray, signature: ByteArray, donnees: ByteArray): Boolean = try {
        val cle = KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(BigInteger(1, x), BigInteger(1, y)), parametresP256))
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(cle)
            update(donnees)
            verify(der(signature))
        }
    } catch (_: Exception) {
        false
    }

    override fun nouvelleCleSchnorr(): CleSchnorr = Schnorr.nouvelleCle(aleatoire(32), ::aleatoire)

    /** DER → 64 octets r‖s, avec s ramené sous n/2 comme Trystero. */
    private fun p1363Bas(der: ByteArray): ByteArray {
        var i = 2
        if (der[1].toInt() and 0x80 != 0) i += der[1].toInt() and 0x7f
        check(der[i] == 0x02.toByte())
        val lr = der[i + 1].toInt()
        val r = BigInteger(1, der.copyOfRange(i + 2, i + 2 + lr))
        i += 2 + lr
        check(der[i] == 0x02.toByte())
        val ls = der[i + 1].toInt()
        var s = BigInteger(1, der.copyOfRange(i + 2, i + 2 + ls))
        if (s > ordreP256.shiftRight(1)) s = ordreP256 - s
        return octets32(r) + octets32(s)
    }

    private fun der(p1363: ByteArray): ByteArray {
        fun entier(b: ByteArray): ByteArray {
            val v = BigInteger(1, b).toByteArray()
            return byteArrayOf(0x02, v.size.toByte()) + v
        }
        val corps = entier(p1363.copyOfRange(0, 32)) + entier(p1363.copyOfRange(32, 64))
        return byteArrayOf(0x30, corps.size.toByte()) + corps
    }

    internal fun octets32(v: BigInteger): ByteArray {
        val b = v.toByteArray()
        return when {
            b.size == 32 -> b
            b.size > 32 -> b.copyOfRange(b.size - 32, b.size)
            else -> ByteArray(32 - b.size) + b
        }
    }
}

/** Signatures Schnorr BIP-340 sur secp256k1 (événements Nostr), en BigInteger. */
object Schnorr {
    private val P = BigInteger("fffffffffffffffffffffffffffffffffffffffffffffffffffffffefffffc2f", 16)
    private val N = BigInteger("fffffffffffffffffffffffffffffffebaaedce6af48a03bbfd25e8cd0364141", 16)
    private val G = BigInteger("79be667ef9dcbbac55a06295ce870b07029bfcdb2dce28d959f2815b16f81798", 16) to
        BigInteger("483ada7726a3c4655da4fbfc0e1108a8fd17b448a68554199c47d08ffb10d4b8", 16)

    private fun ajouter(a: Pair<BigInteger, BigInteger>?, b: Pair<BigInteger, BigInteger>?): Pair<BigInteger, BigInteger>? {
        if (a == null) return b
        if (b == null) return a
        if (a.first == b.first && a.second != b.second) return null
        val lambda = if (a == b) {
            BigInteger.valueOf(3) * a.first * a.first * (BigInteger.TWO * a.second).modInverse(P)
        } else {
            (b.second - a.second) * (b.first - a.first).modInverse(P)
        }.mod(P)
        val x = (lambda * lambda - a.first - b.first).mod(P)
        return x to (lambda * (a.first - x) - a.second).mod(P)
    }

    private fun multiplier(k: BigInteger, point: Pair<BigInteger, BigInteger>): Pair<BigInteger, BigInteger>? {
        var r: Pair<BigInteger, BigInteger>? = null
        var q: Pair<BigInteger, BigInteger>? = point
        for (i in 0 until k.bitLength()) {
            if (k.testBit(i)) r = ajouter(r, q)
            q = ajouter(q, q)
        }
        return r
    }

    private fun hacheEtiquete(etiquette: String, vararg parties: ByteArray): ByteArray {
        val h = CryptoJvm.sha256(etiquette.encodeToByteArray())
        return CryptoJvm.sha256(parties.fold(h + h) { acc, p -> acc + p })
    }

    private fun b(v: BigInteger) = CryptoJvm.octets32(v)

    fun clePublique(secret: ByteArray): ByteArray = b(multiplier(BigInteger(1, secret), G)!!.first)

    /** Signature BIP-340 de [message] avec la clé [secret] et l'aléa auxiliaire [aux]. */
    fun signer(secret: ByteArray, message: ByteArray, aux: ByteArray): ByteArray {
        val d0 = BigInteger(1, secret)
        require(d0.signum() > 0 && d0 < N)
        val pt = multiplier(d0, G)!!
        val d = if (pt.second.testBit(0)) N - d0 else d0
        val t = b(d).zip(hacheEtiquete("BIP0340/aux", aux).toList()) { x, y -> (x.toInt() xor y.toInt()).toByte() }.toByteArray()
        val k0 = BigInteger(1, hacheEtiquete("BIP0340/nonce", t, b(pt.first), message)).mod(N)
        require(k0.signum() != 0)
        val r = multiplier(k0, G)!!
        val k = if (r.second.testBit(0)) N - k0 else k0
        val e = BigInteger(1, hacheEtiquete("BIP0340/challenge", b(r.first), b(pt.first), message)).mod(N)
        return b(r.first) + b((k + e * d).mod(N))
    }

    /** Vérification BIP-340 (pour les tests). */
    fun verifier(publique: ByteArray, message: ByteArray, sig: ByteArray): Boolean {
        val x = BigInteger(1, publique)
        if (x >= P) return false
        val ySq = (x.modPow(BigInteger.valueOf(3), P) + BigInteger.valueOf(7)).mod(P)
        var y = ySq.modPow((P + BigInteger.ONE).shiftRight(2), P)
        if (y.modPow(BigInteger.TWO, P) != ySq) return false
        if (y.testBit(0)) y = P - y
        val r = BigInteger(1, sig.copyOfRange(0, 32))
        val s = BigInteger(1, sig.copyOfRange(32, 64))
        if (r >= P || s >= N) return false
        val e = BigInteger(1, hacheEtiquete("BIP0340/challenge", sig.copyOfRange(0, 32), publique, message)).mod(N)
        val rr = ajouter(multiplier(s, G), multiplier(N - e, x to y)) ?: return false
        return !rr.second.testBit(0) && rr.first == r
    }

    fun nouvelleCle(secret: ByteArray, aleatoire: (Int) -> ByteArray): CleSchnorr {
        val d = BigInteger(1, secret).mod(N - BigInteger.ONE) + BigInteger.ONE
        val sk = b(d)
        val pub = clePublique(sk)
        return object : CleSchnorr {
            override val publique = pub
            override fun signer(message32: ByteArray) = signer(sk, message32, aleatoire(32))
        }
    }
}
