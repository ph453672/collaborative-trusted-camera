package org.ctc.c2pa

import org.ctc.shared.c2pa.C2paManifest
import org.ctc.shared.c2pa.C2paReport
import com.sun.jna.Pointer

class C2paException(message: String) : RuntimeException(message)

class C2pa(rootCertificatePem: String) {
    enum class Intent(internal val id: Int, internal val sourceType: Int) {
        CREATE(0, 2),

        UPDATE(2, 0)
    }

    private val library = C2paLibrary.INSTANCE
    private val context: Pointer = createContext(C2paManifest.settings(rootCertificatePem))

    fun read(image: ByteArray): C2paReport = MemoryStream(image).use { stream ->
        val empty = library.c2pa_reader_from_context(context).orThrow()
        val reader = library.c2pa_reader_with_stream(empty, JPEG, stream.pointer).orThrow()
        try {
            val json = library.c2pa_reader_json(reader).orThrow()
            try {
                C2paReport(json.getString(0, "UTF-8"))
            } finally {
                library.c2pa_free(json)
            }
        } finally {
            library.c2pa_free(reader)
        }
    }

    fun sign(image: ByteArray, manifest: String, intent: Intent, certificatePem: String, keyPem: String): ByteArray {
        val signer = library.c2pa_signer_from_info(C2paLibrary.SignerInfo().apply {
            alg = "es256"
            signCert = certificatePem
            privateKey = keyPem
        }).orThrow()
        try {
            val empty = library.c2pa_builder_from_context(context).orThrow()
            val builder = library.c2pa_builder_with_definition(empty, manifest).orThrow()
            try {
                check(library.c2pa_builder_set_intent(builder, intent.id, intent.sourceType).toLong())
                MemoryStream(image).use { source ->
                    MemoryStream().use { destination ->
                        check(
                            library.c2pa_builder_sign(builder, JPEG, source.pointer, destination.pointer, signer, null)
                        )
                        return destination.toByteArray()
                    }
                }
            } finally {
                library.c2pa_free(builder)
            }
        } finally {
            library.c2pa_free(signer)
        }
    }

    private fun createContext(settingsJson: String): Pointer {
        val settings = library.c2pa_settings_new().orThrow()
        try {
            check(library.c2pa_settings_update_from_string(settings, settingsJson, "json").toLong())
            val builder = library.c2pa_context_builder_new().orThrow()
            check(library.c2pa_context_builder_set_settings(builder, settings).toLong())
            return library.c2pa_context_builder_build(builder).orThrow()
        } finally {
            library.c2pa_free(settings)
        }
    }

    private fun check(result: Long) {
        if (result < 0) throw C2paException(lastError())
    }

    private fun Pointer?.orThrow(): Pointer = this ?: throw C2paException(lastError())

    private fun lastError(): String {
        val error = library.c2pa_error() ?: return "Unknown C2PA error"
        return error.getString(0, "UTF-8").also { library.c2pa_free(error) }
    }

    private companion object {
        const val JPEG = "image/jpeg"
    }
}
