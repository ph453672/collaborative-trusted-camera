package org.ctc.app.conf

import org.json.JSONObject
import retrofit2.Response

fun Response<*>.problem(): String =
    runCatching { JSONObject(errorBody()!!.string()).getString("message") }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: "Server response: ${code()}"
