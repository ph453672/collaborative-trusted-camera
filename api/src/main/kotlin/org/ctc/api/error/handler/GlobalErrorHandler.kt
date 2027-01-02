package org.ctc.api.error.handler

import org.ctc.api.error.exceptions.CaptureAlreadyRunningException
import org.ctc.api.error.exceptions.ChallengeExpiredException
import org.ctc.api.error.exceptions.ChallengeNotFoundException
import org.ctc.api.error.exceptions.DeviceNotTrustedException
import org.ctc.api.error.exceptions.GroupDescriptionEmptyException
import org.ctc.api.error.exceptions.GroupException
import org.ctc.api.error.exceptions.GroupLocationEmptyException
import org.ctc.api.error.exceptions.GroupNameEmptyException
import org.ctc.api.error.exceptions.GroupNameTooLongException
import org.ctc.api.error.exceptions.GroupNotFoundException
import org.ctc.api.error.exceptions.ImageException
import org.ctc.api.error.exceptions.NoFileUploadedException
import org.ctc.api.error.exceptions.NotInSceneException
import org.ctc.api.error.exceptions.PhotoAlreadyUploadedException
import org.ctc.api.error.exceptions.SceneNotFoundException
import org.ctc.api.error.exceptions.UploadWindowClosedException
import org.ctc.api.error.exceptions.InvalidPublicKeyException
import org.ctc.api.error.exceptions.NoGroupAssignedException
import org.ctc.api.error.exceptions.NoSynchronizedPhoneException
import org.ctc.api.error.exceptions.NotAuthenticatedException
import org.ctc.api.error.exceptions.NotAuthorizedException
import org.ctc.api.error.exceptions.PublicKeyException
import org.ctc.api.error.exceptions.PublicKeyNotFoundException
import org.ctc.api.error.exceptions.SignatureInvalidException
import org.apache.tomcat.util.http.fileupload.FileUploadException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.annotation.ControllerAdvice
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.ErrorResponse as SpringErrorResponse

@ControllerAdvice(annotations = [RestController::class])
class GlobalErrorHandler {
    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(NotAuthenticatedException::class)
    fun handleNotAuthenticated(ex: NotAuthenticatedException): ResponseEntity<ErrorResponse> =
        ResponseEntity
            .status(HttpStatus.UNAUTHORIZED)
            .body(ErrorResponse(code = ex.code, message = ex.message))

    @ExceptionHandler(NotAuthorizedException::class)
    fun handleNotAuthorized(ex: NotAuthorizedException): ResponseEntity<ErrorResponse> =
        ResponseEntity
            .status(HttpStatus.FORBIDDEN)
            .body(ErrorResponse(code = ex.code, message = ex.message))

    @ExceptionHandler(GroupException::class)
    fun handleGroupExceptions(ex: GroupException): ResponseEntity<ErrorResponse> {
        val status = when (ex) {
            is GroupNameEmptyException        -> HttpStatus.BAD_REQUEST
            is GroupNameTooLongException      -> HttpStatus.BAD_REQUEST
            is GroupDescriptionEmptyException -> HttpStatus.BAD_REQUEST
            is GroupLocationEmptyException    -> HttpStatus.BAD_REQUEST
            is GroupNotFoundException         -> HttpStatus.NOT_FOUND
            is NoGroupAssignedException       -> HttpStatus.CONFLICT
            is CaptureAlreadyRunningException -> HttpStatus.CONFLICT
            is NoSynchronizedPhoneException   -> HttpStatus.SERVICE_UNAVAILABLE
            else                              -> HttpStatus.INTERNAL_SERVER_ERROR
        }
        return ResponseEntity
            .status(status)
            .body(ErrorResponse(code = ex.code, message = ex.message))
    }

    @ExceptionHandler(PublicKeyException::class)
    fun handlePublicKeyExceptions(ex: PublicKeyException): ResponseEntity<ErrorResponse> {
        val status = when (ex) {
            is InvalidPublicKeyException     -> HttpStatus.BAD_REQUEST
            is ChallengeNotFoundException    -> HttpStatus.NOT_FOUND
            is ChallengeExpiredException     -> HttpStatus.GONE
            is SignatureInvalidException     -> HttpStatus.BAD_REQUEST
            is DeviceNotTrustedException     -> HttpStatus.FORBIDDEN
            is PublicKeyNotFoundException    -> HttpStatus.NOT_FOUND
            else                             -> HttpStatus.INTERNAL_SERVER_ERROR
        }
        return ResponseEntity
            .status(status)
            .body(ErrorResponse(code = ex.code, message = ex.message))
    }

    @ExceptionHandler(ImageException::class)
    fun handleImageExceptions(ex: ImageException): ResponseEntity<ErrorResponse> {
        val status = when (ex) {
            is NoFileUploadedException       -> HttpStatus.BAD_REQUEST
            is SceneNotFoundException        -> HttpStatus.NOT_FOUND
            is UploadWindowClosedException   -> HttpStatus.GONE
            is NotInSceneException           -> HttpStatus.FORBIDDEN
            is PhotoAlreadyUploadedException -> HttpStatus.CONFLICT
            else                             -> HttpStatus.UNPROCESSABLE_ENTITY
        }
        return ResponseEntity
            .status(status)
            .body(ErrorResponse(code = ex.code, message = ex.message))
    }

    @ExceptionHandler(FileUploadException::class)
    fun handleUploadException(ex: FileUploadException): ResponseEntity<ErrorResponse> =
        ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(ErrorResponse(code = 2001, message = ex.message ?: "File upload failed"))

    @ExceptionHandler(HttpMessageNotReadableException::class, MethodArgumentTypeMismatchException::class)
    fun handleInvalidRequest(ex: Exception): ResponseEntity<ErrorResponse> =
        ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(ErrorResponse(code = 9998, message = "Invalid request"))

    @ExceptionHandler(Exception::class)
    fun handleGenericException(ex: Exception): ResponseEntity<ErrorResponse> {
        if (ex is SpringErrorResponse && !ex.statusCode.is5xxServerError) {
            return ResponseEntity
                .status(ex.statusCode)
                .body(ErrorResponse(code = 9998, message = ex.body.detail ?: "Invalid request"))
        }
        log.error("Request failed", ex)
        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(ErrorResponse(code = 9999, message = "Internal error of the server"))
    }
}
