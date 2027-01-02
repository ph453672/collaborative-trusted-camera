package org.ctc.api

import org.ctc.api.service.crash.CrashReportService
import io.swagger.v3.oas.annotations.Hidden
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController

@Hidden
@RestController
class CrashReportController(
    private val crashReports: CrashReportService,
    private val authentication: UserAuthenticationService
) {
    @PostMapping("/crash-reports", consumes = ["text/plain"])
    fun upload(request: HttpServletRequest): ResponseEntity<Void> {
        val saved = crashReports.save(authentication.getUserId(), request.inputStream)
        return ResponseEntity.status(if (saved) HttpStatus.NO_CONTENT else HttpStatus.PAYLOAD_TOO_LARGE).build()
    }
}
