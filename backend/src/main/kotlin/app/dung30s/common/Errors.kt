package app.dung30s.common

import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

/** A failure the user can act on; the message is shown in the app as is (Vietnamese). */
open class ApiException(val status: HttpStatus, override val message: String, val code: String = "error") : RuntimeException(message)

class QuotaExceeded(message: String) : ApiException(HttpStatus.TOO_MANY_REQUESTS, message, "quota")

class NotFound(message: String = "Không tìm thấy") : ApiException(HttpStatus.NOT_FOUND, message, "not_found")

class BadInput(message: String) : ApiException(HttpStatus.BAD_REQUEST, message, "bad_input")

data class ErrorBody(val code: String, val message: String)

@RestControllerAdvice
class ErrorHandler {
  @ExceptionHandler(ApiException::class)
  fun api(e: ApiException): ResponseEntity<ErrorBody> = ResponseEntity.status(e.status).body(ErrorBody(e.code, e.message))

  @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException::class)
  fun unreadable(e: Exception): ResponseEntity<ErrorBody> = ResponseEntity.badRequest().body(ErrorBody("bad_input", "Dữ liệu gửi lên không đọc được"))

  @ExceptionHandler(MethodArgumentNotValidException::class)
  fun invalid(e: MethodArgumentNotValidException): ResponseEntity<ErrorBody> =
    ResponseEntity.badRequest().body(ErrorBody("bad_input", e.bindingResult.fieldErrors.firstOrNull()?.defaultMessage ?: "Dữ liệu không hợp lệ"))
}
