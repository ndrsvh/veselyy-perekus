package com.razdeli.domain.sync

import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

interface EventSigner {
    fun sign(data: ByteArray, privateKeyDer: ByteArray): ByteArray
    fun verify(data: ByteArray, signature: ByteArray, publicKeyDer: ByteArray): Boolean
}

/**
 * Подпись событий на ECDSA P-256 (SHA256withECDSA).
 * Нативно поддерживается на JVM 17+ и Android API 26+ (включая аппаратный Keystore)
 * без сторонних нативных библиотек.
 */
object EcdsaP256Signer : EventSigner {
    private const val ALGORITHM = "SHA256withECDSA"

    fun generateKeyPair(): Pair<ByteArray, ByteArray> {
        val gen = KeyPairGenerator.getInstance("EC")
        gen.initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
        val pair: KeyPair = gen.generateKeyPair()
        return pair.private.encoded to pair.public.encoded
    }

    override fun sign(data: ByteArray, privateKeyDer: ByteArray): ByteArray {
        val key: PrivateKey = KeyFactory.getInstance("EC")
            .generatePrivate(PKCS8EncodedKeySpec(privateKeyDer))
        val sig = Signature.getInstance(ALGORITHM)
        sig.initSign(key)
        sig.update(data)
        return sig.sign()
    }

    override fun verify(data: ByteArray, signature: ByteArray, publicKeyDer: ByteArray): Boolean {
        if (signature.isEmpty() || publicKeyDer.isEmpty()) return false
        return try {
            val key: PublicKey = KeyFactory.getInstance("EC")
                .generatePublic(X509EncodedKeySpec(publicKeyDer))
            val sig = Signature.getInstance(ALGORITHM)
            sig.initVerify(key)
            sig.update(data)
            sig.verify(signature)
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * Симметричное шифрование пакетов SyncBundle ключом группы (AES-256-GCM).
 */
object AesGcmGroupCipher {
    const val KEY_BYTES = 32
    const val NONCE_BYTES = 12
    private const val TAG_BITS = 128

    private val random = SecureRandom()

    fun generateGroupKey(): ByteArray = ByteArray(KEY_BYTES).also(random::nextBytes)

    fun encrypt(plaintext: ByteArray, groupKey: ByteArray, aad: ByteArray): Pair<ByteArray, ByteArray> {
        require(groupKey.size == KEY_BYTES) { "Group key must be 32 bytes (AES-256)" }
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(groupKey, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(plaintext)
        return nonce to ciphertext
    }

    fun decrypt(ciphertext: ByteArray, nonce: ByteArray, groupKey: ByteArray, aad: ByteArray): ByteArray {
        require(groupKey.size == KEY_BYTES) { "Group key must be 32 bytes (AES-256)" }
        require(nonce.size == NONCE_BYTES) { "Nonce must be 12 bytes" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(groupKey, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(aad)
        return cipher.doFinal(ciphertext)
    }
}
