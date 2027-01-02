package org.ctc.app.conf

import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
class ServerProblemTest {
    private fun problem(body: String) = Response.error<Unit>(409, body.toResponseBody()).problem()

    @Test
    fun `prefers the words of the server`() = assertEquals("Group not found", problem("""{"code":104,"message":"Group not found"}"""))

    @Test
    fun `falls back to the status`() {
        for (body in listOf("", "<html>502</html>", "{}", """{"message":" "}""", "[]")) assertEquals("Server response: 409", problem(body))
    }
}
