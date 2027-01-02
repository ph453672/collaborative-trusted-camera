package org.ctc.c2pa

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.Structure.FieldOrder

@Suppress("FunctionName")
internal interface C2paLibrary : Library {
    fun interface Transfer : Callback {
        fun invoke(context: Pointer?, data: Pointer, length: Long): Long
    }

    fun interface Seek : Callback {
        fun invoke(context: Pointer?, offset: Long, mode: Int): Long
    }

    fun interface Flush : Callback {
        fun invoke(context: Pointer?): Long
    }

    @FieldOrder("alg", "signCert", "privateKey", "taUrl")
    class SignerInfo : Structure() {
        @JvmField var alg: String? = null
        @JvmField var signCert: String? = null
        @JvmField var privateKey: String? = null
        @JvmField var taUrl: String? = null
    }

    fun c2pa_error(): Pointer?
    fun c2pa_free(pointer: Pointer): Int

    fun c2pa_create_stream(context: Pointer?, read: Transfer, seek: Seek, write: Transfer, flush: Flush): Pointer?
    fun c2pa_release_stream(stream: Pointer)

    fun c2pa_settings_new(): Pointer?
    fun c2pa_settings_update_from_string(settings: Pointer, value: String, format: String): Int
    fun c2pa_context_builder_new(): Pointer?
    fun c2pa_context_builder_set_settings(builder: Pointer, settings: Pointer): Int
    fun c2pa_context_builder_build(builder: Pointer): Pointer?

    fun c2pa_reader_from_context(context: Pointer): Pointer?
    fun c2pa_reader_with_stream(reader: Pointer, format: String, stream: Pointer): Pointer?
    fun c2pa_reader_json(reader: Pointer): Pointer?

    fun c2pa_builder_from_context(context: Pointer): Pointer?
    fun c2pa_builder_with_definition(builder: Pointer, json: String): Pointer?
    fun c2pa_builder_set_intent(builder: Pointer, intent: Int, sourceType: Int): Int
    fun c2pa_signer_from_info(info: SignerInfo): Pointer?
    fun c2pa_builder_sign(
        builder: Pointer, format: String, source: Pointer, destination: Pointer, signer: Pointer, manifest: Pointer?
    ): Long

    companion object {
        val INSTANCE: C2paLibrary by lazy {
            Native.load("c2pa_c", C2paLibrary::class.java, mapOf(Library.OPTION_STRING_ENCODING to "UTF-8"))
        }
    }
}
