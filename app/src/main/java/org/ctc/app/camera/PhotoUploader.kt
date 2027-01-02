package org.ctc.app.camera

import org.ctc.app.api.AggregatorApi
import org.ctc.app.conf.problem
import kotlinx.coroutines.delay
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
import java.util.UUID

class PhotoUploader(
    private val api: AggregatorApi,
    private val retryMs: Long = 3_000
) {
    suspend fun upload(sceneId: UUID, signedFile: File): String? {
        val content = signedFile.asRequestBody("image/jpeg".toMediaTypeOrNull())
        val part = MultipartBody.Part.createFormData("file", signedFile.name, content)
        var problem = ""

        repeat(ATTEMPTS) { attempt ->
            if (attempt > 0) delay(retryMs)
            problem = try {
                val response = api.uploadImage(sceneId, part).execute()
                if (response.isSuccessful) return null
                if (response.code() < HTTP_INTERNAL_ERROR) return response.problem()
                response.problem()
            } catch (e: IOException) {
                "No connection: ${e.localizedMessage}"
            }
        }
        return problem
    }

    private companion object {
        const val ATTEMPTS = 4
    }
}
