package org.ctc.app.crypto

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import androidx.core.content.edit
import org.ctc.app.api.CAApi
import org.ctc.app.conf.CryptoConfig.SERVER_PUBLIC_KEY_BASE64
import org.ctc.app.conf.problem
import org.ctc.app.dto.PublicKeyChallengeResponseDTO
import org.ctc.shared.packets.EncryptedPayload
import org.ctc.shared.utils.CryptoUtils.encryptGCM
import org.ctc.shared.utils.CryptoUtils.getPublicKeyFromBase64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import retrofit2.await
import java.io.File
import java.security.GeneralSecurityException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.ProviderException
import java.security.PublicKey
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.UUID

class DeviceNotTrustedException(message: String) : Exception(message)

class CryptoManager(
    private val context: Context,
    private val prefs: SharedPreferences,
    private val api: CAApi
) {
    private val serverPublicKey: PublicKey by lazy { getPublicKeyFromBase64(SERVER_PUBLIC_KEY_BASE64) }
    private val registration = Mutex()
    private val certificateFile get() = File(context.filesDir, "attested.cert")

    val certificatePem: String?
        get() = certificateFile.takeIf { isKeyRegistered() }?.readText()

    suspend fun ensureKeyRegistered() = withContext(Dispatchers.IO) {
        registration.withLock {
            if (!isKeyRegistered()) register()
        }
    }

    fun deleteKeyPair() {
        forgetRegistration()
        keyStore().deleteEntry(KEY_ALIAS)
    }

    fun deleteKeyOfOtherUser(userId: UUID?) {
        val pem = certificatePem ?: return
        val subject = runCatching {
            val certificate = CertificateFactory.getInstance("X.509").generateCertificate(pem.byteInputStream())
            (certificate as X509Certificate).subjectX500Principal.name
        }.getOrNull()
        if (subject?.split(',')?.any { it.trim() == "CN=$userId" } != true) deleteKeyPair()
    }

    private fun forgetRegistration() {
        prefs.edit { remove(REGISTERED_PREF) }
        certificateFile.delete()
    }

    fun sign(data: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run {
        initSign(keyStore().getKey(KEY_ALIAS, null) as PrivateKey)
        update(data)
        sign()
    }

    fun encryptForServer(payload: ByteArray): EncryptedPayload = encryptGCM(serverPublicKey, payload)

    fun isKeyRegistered(): Boolean = try {
        prefs.getBoolean(REGISTERED_PREF, false) && certificateFile.exists() && keyStore().containsAlias(KEY_ALIAS)
    } catch (e: GeneralSecurityException) {
        Log.w(TAG, "Key store not available", e)
        false
    }

    private suspend fun register() {
        deleteExportableKey()
        // Otherwise the old certificate would count for the new key if the server does not answer in between.
        forgetRegistration()
        val challenge = api.requestPublicKeyChallenge().await()
        val nonce = Base64.getDecoder().decode(challenge.nonce)
        generateKey(nonce)

        val encoder = Base64.getEncoder()
        val response = try {
            api.submitPublicKeyChallenge(
                PublicKeyChallengeResponseDTO(
                    challengeId = challenge.challengeId,
                    signatureBase64 = encoder.encodeToString(sign(nonce)),
                    certificateChain = keyStore().getCertificateChain(KEY_ALIAS).map { encoder.encodeToString(it.encoded) }
                )
            ).await()
        } catch (e: HttpException) {
            if (e.code() != 403) throw e
            throw DeviceNotTrustedException(e.response()?.problem() ?: "unknown reason")
        }

        certificateFile.writeText(response.certificatePem)
        prefs.edit { putBoolean(REGISTERED_PREF, true) }
    }

    private fun generateKey(challenge: ByteArray) {
        try {
            generateKey(challenge, strongBox = true)
        } catch (e: ProviderException) {
            Log.i(TAG, "No key in the StrongBox: ${e.message}")
            try {
                generateKey(challenge, strongBox = false)
            } catch (e: ProviderException) {
                Log.w(TAG, "Key attestation failed, key without attestation: ${e.message}")
                generateKey(null, strongBox = false)
            }
        }
    }

    private fun generateKey(challenge: ByteArray?, strongBox: Boolean) {
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEY_STORE).run {
            initialize(
                KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .apply { if (challenge != null) setAttestationChallenge(challenge) }
                    .setIsStrongBoxBacked(strongBox)
                    .build()
            )
            generateKeyPair()
        }
    }

    private fun deleteExportableKey() {
        listOf("cr.cert", "cr.key", "crp.cert").forEach { File(context.filesDir, it).delete() }
        prefs.edit { listOf("user_public_key", "user_private_key", "key_registered").forEach(::remove) }
        keyStore().deleteEntry("cc")
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(KEY_STORE).apply { load(null) }

    companion object {
        const val KEY_ALIAS = "ctc"
        private const val TAG = "CryptoManager"
        private const val KEY_STORE = "AndroidKeyStore"
        private const val REGISTERED_PREF = "attested_key_registered"
    }
}
