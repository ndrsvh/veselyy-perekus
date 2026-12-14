package com.razdeli.domain.sync

import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Чистая Kotlin-реализация подписей BIP-340 Schnorr на кривой secp256k1.
 * Нужна для публикации зашифрованных событий синхронизации в открытые Nostr-релеи (NIP-01)
 * без тяжёлых нативных библиотек и сторонних зависимостей.
 */
object Bip340Schnorr {
    private val P = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFC2F", 16)
    private val N = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141", 16)
    private val GX = BigInteger("79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798", 16)
    private val GY = BigInteger("483ADA7726A3C4655DA4FBFC0E1108A8FD17B448A68554199C47D08FFB10D4B8", 16)
    private val TWO = BigInteger.valueOf(2)
    private val THREE = BigInteger.valueOf(3)
    private val SEVEN = BigInteger.valueOf(7)
    private val SQRT_EXP = P.add(BigInteger.ONE).shiftRight(2) // (p + 1) / 4

    private data class Point(val x: BigInteger, val y: BigInteger)

    private val G = Point(GX, GY)
    private val random = SecureRandom()

    fun generatePrivateKey(): ByteArray {
        while (true) {
            val bytes = ByteArray(32)
            random.nextBytes(bytes)
            val d = BigInteger(1, bytes)
            if (d >= BigInteger.ONE && d < N) return bytes
        }
    }

    /** Возвращает 32-байтный x-only публичный ключ (BIP-340) из 32-байтного приватного ключа. */
    fun publicKey(seckey32: ByteArray): ByteArray {
        require(seckey32.size == 32) { "Secret key must be 32 bytes" }
        val d = BigInteger(1, seckey32)
        require(d >= BigInteger.ONE && d < N) { "Secret key out of range" }
        val pub = pointMul(G, d) ?: error("Invalid secret key")
        return bigIntToBytes32(pub.x)
    }

    /**
     * Подписывает 32-байтный хеш сообщения по стандарту BIP-340.
     * Возвращает 64-байтную подпись Schnorr.
     */
    fun sign(
        msg32: ByteArray,
        seckey32: ByteArray,
        auxRand32: ByteArray = ByteArray(32).also(random::nextBytes),
    ): ByteArray {
        require(msg32.size == 32) { "Message must be 32 bytes" }
        require(seckey32.size == 32) { "Secret key must be 32 bytes" }
        require(auxRand32.size == 32) { "Aux randomness must be 32 bytes" }

        val dPrime = BigInteger(1, seckey32)
        require(dPrime >= BigInteger.ONE && dPrime < N) { "Secret key out of range" }

        val pPoint = pointMul(G, dPrime) ?: error("Point at infinity")
        val d = if (pPoint.y.testBit(0)) N.subtract(dPrime) else dPrime
        val pxBytes = bigIntToBytes32(pPoint.x)

        val auxHash = taggedHash("BIP0340/aux", auxRand32)
        val tBytes = xor32(bigIntToBytes32(d), auxHash)
        val nonceInput = ByteArray(96)
        System.arraycopy(tBytes, 0, nonceInput, 0, 32)
        System.arraycopy(pxBytes, 0, nonceInput, 32, 32)
        System.arraycopy(msg32, 0, nonceInput, 64, 32)

        val kPrime = BigInteger(1, taggedHash("BIP0340/nonce", nonceInput)).mod(N)
        require(kPrime != BigInteger.ZERO) { "Nonce k' is zero" }

        val rPoint = pointMul(G, kPrime) ?: error("R point at infinity")
        val k = if (rPoint.y.testBit(0)) N.subtract(kPrime) else kPrime
        val rxBytes = bigIntToBytes32(rPoint.x)

        val challengeInput = ByteArray(96)
        System.arraycopy(rxBytes, 0, challengeInput, 0, 32)
        System.arraycopy(pxBytes, 0, challengeInput, 32, 32)
        System.arraycopy(msg32, 0, challengeInput, 64, 32)
        val e = BigInteger(1, taggedHash("BIP0340/challenge", challengeInput)).mod(N)

        val s = k.add(e.multiply(d)).mod(N)
        val sBytes = bigIntToBytes32(s)

        val sig = ByteArray(64)
        System.arraycopy(rxBytes, 0, sig, 0, 32)
        System.arraycopy(sBytes, 0, sig, 32, 32)
        return sig
    }

    /** Проверяет 64-байтную BIP-340 Schnorr подпись для 32-байтного сообщения и 32-байтного x-only ключа. */
    fun verify(msg32: ByteArray, pubkey32: ByteArray, sig64: ByteArray): Boolean {
        if (msg32.size != 32 || pubkey32.size != 32 || sig64.size != 64) return false
        val pPoint = liftX(pubkey32) ?: return false
        val r = BigInteger(1, sig64.copyOfRange(0, 32))
        val s = BigInteger(1, sig64.copyOfRange(32, 64))
        if (r >= P || s >= N) return false

        val challengeInput = ByteArray(96)
        System.arraycopy(sig64, 0, challengeInput, 0, 32)
        System.arraycopy(pubkey32, 0, challengeInput, 32, 32)
        System.arraycopy(msg32, 0, challengeInput, 64, 32)
        val e = BigInteger(1, taggedHash("BIP0340/challenge", challengeInput)).mod(N)

        val sG = pointMul(G, s)
        val negEP = pointMul(pPoint, N.subtract(e).mod(N))
        val rPoint = pointAdd(sG, negEP) ?: return false
        if (rPoint.y.testBit(0)) return false
        return rPoint.x == r
    }

    fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    fun taggedHash(tag: String, msg: ByteArray): ByteArray {
        val tagHash = sha256(tag.toByteArray(Charsets.UTF_8))
        val md = MessageDigest.getInstance("SHA-256")
        md.update(tagHash)
        md.update(tagHash)
        md.update(msg)
        return md.digest()
    }

    private fun liftX(xBytes: ByteArray): Point? {
        val x = BigInteger(1, xBytes)
        if (x >= P) return null
        val c = x.modPow(THREE, P).add(SEVEN).mod(P)
        val y = c.modPow(SQRT_EXP, P)
        if (y.modPow(TWO, P) != c) return null
        val evenY = if (y.testBit(0)) P.subtract(y) else y
        return Point(x, evenY)
    }

    private fun pointAdd(p1: Point?, p2: Point?): Point? {
        if (p1 == null) return p2
        if (p2 == null) return p1
        if (p1.x == p2.x && p1.y != p2.y) return null

        val lam = if (p1.x == p2.x) {
            // Point doubling: (3 * x^2) / (2 * y) mod P
            val num = THREE.multiply(p1.x).multiply(p1.x).mod(P)
            val den = TWO.multiply(p1.y).mod(P)
            num.multiply(den.modInverse(P)).mod(P)
        } else {
            val num = p2.y.subtract(p1.y).mod(P)
            val den = p2.x.subtract(p1.x).mod(P)
            num.multiply(den.modInverse(P)).mod(P)
        }
        val x3 = lam.multiply(lam).subtract(p1.x).subtract(p2.x).mod(P)
        val y3 = lam.multiply(p1.x.subtract(x3)).subtract(p1.y).mod(P)
        return Point(x3, y3)
    }

    private fun pointMul(p: Point, k: BigInteger): Point? {
        if (k.signum() == 0) return null
        var result: Point? = null
        var addend: Point? = p
        var scalar = k
        while (scalar.signum() > 0) {
            if (scalar.testBit(0)) {
                result = pointAdd(result, addend)
            }
            addend = pointAdd(addend, addend)
            scalar = scalar.shiftRight(1)
        }
        return result
    }

    private fun bigIntToBytes32(v: BigInteger): ByteArray {
        val raw = v.toByteArray()
        val out = ByteArray(32)
        if (raw.size >= 32) {
            System.arraycopy(raw, raw.size - 32, out, 0, 32)
        } else {
            System.arraycopy(raw, 0, out, 32 - raw.size, raw.size)
        }
        return out
    }

    private fun xor32(a: ByteArray, b: ByteArray): ByteArray {
        val out = ByteArray(32)
        for (i in 0 until 32) {
            out[i] = (a[i].toInt() xor b[i].toInt()).toByte()
        }
        return out
    }

    fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    fun String.hexToBytes(): ByteArray {
        require(length % 2 == 0) { "Hex string must have even length" }
        return ByteArray(length / 2) { i ->
            substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
