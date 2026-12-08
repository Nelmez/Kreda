package app.kreda.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.util.Calendar
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.security.auth.x500.X500Principal

private const val ANDROID_KEYSTORE = "AndroidKeyStore"

private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

/**
 * The device's RSA-2048 signing key. Android Keystore creates the self-signed X.509 certificate
 * that is registered with the school system; the private key never leaves secure hardware.
 */
object DeviceKey {
    private const val ALIAS = "kreda_device_key"

    fun exists(): Boolean = keyStore().containsAlias(ALIAS)

    fun create() {
        val start = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.time
        val end = Calendar.getInstance().apply { add(Calendar.YEAR, 20) }.time
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
            .setKeySize(2048)
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
            .setCertificateSubject(X500Principal("CN=APP_CERTIFICATE CA Certificate"))
            .setCertificateSerialNumber(BigInteger.valueOf(System.currentTimeMillis()))
            .setCertificateNotBefore(start)
            .setCertificateNotAfter(end)
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, ANDROID_KEYSTORE).apply {
            initialize(spec)
            generateKeyPair()
        }
    }

    /** The public key as X.509 SubjectPublicKeyInfo DER. */
    private fun publicKeyDer(): ByteArray =
        keyStore().getCertificate(ALIAS)?.publicKey?.encoded ?: error("Brak klucza urządzenia")

    /** What register/jwt sends as "Certificate" with CertificateType "RSA_PEM": the PEM body without headers. */
    fun publicKeyBase64(): String = b64(publicKeyDer())

    /** "CertificateThumbprint" and the signature keyId: MD5 of the public key PEM. */
    fun fingerprint(): String = KeyFormat.fingerprint(publicKeyDer())

    fun sign(data: ByteArray): String {
        val key = keyStore().getKey(ALIAS, null) as PrivateKey
        return b64(Signature.getInstance("SHA256withRSA").run { initSign(key); update(data); sign() })
    }

    fun delete() {
        runCatching { keyStore().deleteEntry(ALIAS) }
    }
}

/** Key encodings used by the eduVULCAN mobile API; pure functions so they can be tested on the JVM. */
object KeyFormat {
    /** PEM exactly as OpenSSL and Python's cryptography write it: 64-column lines, trailing newline. */
    fun publicKeyPem(spkiDer: ByteArray): String {
        val body = java.util.Base64.getEncoder().encodeToString(spkiDer).chunked(64).joinToString("\n")
        return "-----BEGIN PUBLIC KEY-----\n$body\n-----END PUBLIC KEY-----\n"
    }

    fun fingerprint(spkiDer: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(publicKeyPem(spkiDer).toByteArray(Charsets.US_ASCII))
            .joinToString("") { "%02x".format(it) }
}

/** AES-GCM box backed by Android Keystore, for the saved session and the offline cache. */
object SecureBox {
    private const val ALIAS = "kreda_storage_key"

    private fun key(): SecretKey {
        val ks = keyStore()
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            generateKey()
        }
    }

    fun encrypt(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val iv = c.iv
        return byteArrayOf(iv.size.toByte()) + iv + c.doFinal(plain)
    }

    fun decrypt(blob: ByteArray): ByteArray {
        val ivLen = blob[0].toInt()
        val iv = blob.copyOfRange(1, 1 + ivLen)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return c.doFinal(blob, 1 + ivLen, blob.size - 1 - ivLen)
    }

    fun encryptString(s: String): String = b64(encrypt(s.toByteArray()))
    fun decryptString(s: String): String = String(decrypt(Base64.decode(s, Base64.NO_WRAP)))

    fun delete() {
        runCatching { keyStore().deleteEntry(ALIAS) }
    }
}
