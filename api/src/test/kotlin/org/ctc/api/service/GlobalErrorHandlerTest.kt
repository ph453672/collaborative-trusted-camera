package org.ctc.api.service

import org.ctc.api.error.handler.GlobalErrorHandler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

class GlobalErrorHandlerTest {
    private val handler = GlobalErrorHandler()

    @Test
    fun `a chosen status is kept`() {
        val answer = handler.handleGenericException(ResponseStatusException(HttpStatus.BAD_REQUEST, "Proof too old"))
        assertEquals(HttpStatus.BAD_REQUEST, answer.statusCode)
        assertEquals("Proof too old", answer.body!!.message)
    }

    @Test
    fun `internal errors do not tell their details`() {
        val answer = handler.handleGenericException(IllegalStateException("password of the database"))
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, answer.statusCode)
        assertFalse(answer.body!!.message.contains("password"))
    }
}
