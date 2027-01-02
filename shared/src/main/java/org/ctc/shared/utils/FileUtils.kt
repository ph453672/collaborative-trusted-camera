package org.ctc.shared.utils

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import org.ctc.shared.constants.SystemConstants.BASE_URL
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

object FileUtils {
    private val IPFS_API_URL = System.getenv("IPFS_API_URL") ?: "http://localhost:5001"
    private val client = OkHttpClient()

    fun uploadFile(fileBytes: ByteArray, fileName: String): String {
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                fileName,
                fileBytes.toRequestBody(
                    "application/octet-stream".toMediaTypeOrNull(),
                    0,
                    fileBytes.size
                )
            )
            .build()

        val request = Request.Builder()
            .url("$IPFS_API_URL/api/v0/add?pin=true&cid-version=0")
            .post(requestBody)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Unexpected code: ${response.code} - ${response.body?.string()}")
            }

            val body = response.body?.string() ?: throw IOException("Empty response")
            val json: Map<String, Any> = jacksonObjectMapper().readValue(body)
            return json["Hash"] as? String ?: throw IOException("Hash missing in response: $body")
        }
    }

    fun uploadJson(jsonString: String, fileName: String = "scene.json"): String {
        return uploadFile(jsonString.toByteArray(Charsets.UTF_8), fileName)
    }

    fun downloadFile(ipfsHash: String): ByteArray {
        val url = "$BASE_URL/ipfs/$ipfsHash"
        val request = Request.Builder().url(url).get().build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Failed to download file: ${response.code}")
            }

            return response.body?.bytes() ?: throw IOException("Empty body")
        }
    }
}