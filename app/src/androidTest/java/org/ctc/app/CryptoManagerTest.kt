package org.ctc.app

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.ctc.app.api.CAApi
import org.ctc.app.crypto.CryptoManager
import org.ctc.app.crypto.DeviceNotTrustedException
import org.ctc.app.dto.PublicKeyChallengeDTO
import org.ctc.app.dto.PublicKeyChallengeResponseDTO
import org.ctc.app.dto.X509CertificateDTO
import org.ctc.shared.utils.CryptoUtils
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Timeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.lang.reflect.Proxy
import java.security.Signature
import java.security.cert.CertificateFactory
import java.time.OffsetDateTime
import java.util.Base64
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class CryptoManagerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefs = context.getSharedPreferences("crypto_test", Context.MODE_PRIVATE)
    private val user = UUID.randomUUID()
    private val authority = CryptoUtils.generateRootCA()
    private var status = 200

    private val manager = CryptoManager(context, prefs, server())

    @After
    fun cleanUp() = manager.deleteKeyPair()

    private fun server() = Proxy.newProxyInstance(CAApi::class.java.classLoader, arrayOf(CAApi::class.java)) { _, method, arguments ->
        when {
            method.name.startsWith("requestPublicKeyChallenge") -> Answer(
                Response.success(PublicKeyChallengeDTO(UUID.randomUUID(), Base64.getEncoder().encodeToString(ByteArray(32)), OffsetDateTime.now()))
            )
            method.name.startsWith("submitPublicKeyChallenge") -> Answer(submit(arguments[0] as PublicKeyChallengeResponseDTO))
            else -> throw UnsupportedOperationException(method.name)
        }
    } as CAApi

    private fun submit(request: PublicKeyChallengeResponseDTO): Response<X509CertificateDTO> {
        if (status != 200) return Response.error(status, """{"message":"Bootloader is unlocked"}""".toResponseBody())
        val attested = Base64.getDecoder().decode(request.certificateChain.first()).inputStream()
        val key = CertificateFactory.getInstance("X.509").generateCertificate(attested).publicKey
        val certificate = CryptoUtils.generateUserCertificate("$user", authority.second, authority.first, key)
        return Response.success(X509CertificateDTO(CryptoUtils.convertCertificateToPem(certificate)))
    }

    private class Answer<T>(private val response: Response<T>) : Call<T> {
        override fun execute() = response
        override fun enqueue(callback: Callback<T>) = callback.onResponse(this, response)
        override fun clone() = this
        override fun isExecuted() = false
        override fun cancel() = Unit
        override fun isCanceled() = false
        override fun request(): Request = Request.Builder().url("https://localhost/").build()
        override fun timeout(): Timeout = Timeout.NONE
    }

    private fun register() = runBlocking { manager.ensureKeyRegistered() }

    private fun registeredKey() =
        CertificateFactory.getInstance("X.509").generateCertificate(manager.certificatePem!!.byteInputStream()).publicKey

    @Test
    fun signsWithTheRegisteredKey() {
        assertFalse(manager.isKeyRegistered())
        register()
        assertTrue(manager.isKeyRegistered())
        val data = "photo".toByteArray()
        val signature = manager.sign(data)
        assertTrue(Signature.getInstance("SHA256withECDSA").run { initVerify(registeredKey()); update(data); verify(signature) })
    }

    @Test
    fun registersOnlyOnce() {
        register()
        val certificate = manager.certificatePem
        register()
        assertEquals(certificate, manager.certificatePem)
    }

    @Test
    fun anOldCertificateDoesNotCountForANewKey() {
        register()
        java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(CryptoManager.KEY_ALIAS)
        assertFalse(manager.isKeyRegistered())
        status = 500
        assertTrue(runCatching { register() }.isFailure)
        assertFalse("New key with the old certificate", manager.isKeyRegistered())
        assertNull(manager.certificatePem)

        status = 200
        register()
        assertTrue(manager.isKeyRegistered())
    }

    @Test
    fun namesTheReasonIfThePhoneIsNotTrusted() {
        status = 403
        try {
            register()
            fail("Registered")
        } catch (e: DeviceNotTrustedException) {
            assertEquals("Bootloader is unlocked", e.message)
        }
        assertFalse(manager.isKeyRegistered())
    }

    @Test
    fun aKeyBelongsToOneUser() {
        manager.deleteKeyOfOtherUser(user)
        register()
        manager.deleteKeyOfOtherUser(user)
        assertTrue(manager.isKeyRegistered())
        manager.deleteKeyOfOtherUser(UUID.randomUUID())
        assertFalse(manager.isKeyRegistered())
    }
}
