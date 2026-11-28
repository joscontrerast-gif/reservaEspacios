package com.example.reservaespacios.data

import com.example.reservaespacios.data.remote.ApiErrors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class AppExceptionTest {

    @Test fun each_http_code_maps_to_its_own_subclass() {
        assertTrue(ApiErrors.fromResponse(400, null) is BadRequestException)
        assertTrue(ApiErrors.fromResponse(401, null) is UnauthorizedException)
        assertTrue(ApiErrors.fromResponse(403, null) is ForbiddenException)
        assertTrue(ApiErrors.fromResponse(404, null) is NotFoundException)
        assertTrue(ApiErrors.fromResponse(409, null) is ConflictException)
        assertTrue(ApiErrors.fromResponse(503, null) is ServerException)
    }

    @Test fun unknown_code_is_a_generic_api_exception() {
        val error = ApiErrors.fromResponse(418, null)
        assertEquals(418, error.code)
        assertEquals(ApiException::class, error::class)
    }

    @Test fun every_subclass_is_an_AppException_and_keeps_its_code() {
        val errors: List<AppException> = listOf(400, 401, 403, 404, 409, 500).map { ApiErrors.fromResponse(it, null) }
        assertEquals(listOf(400, 401, 403, 404, 409, 500), errors.map { (it as ApiException).code })
    }

    @Test fun server_message_is_shown_to_the_user() {
        val error = ApiErrors.fromResponse(409, """{"message":"El Teatro ya está reservado"}""")
        assertEquals("El Teatro ya está reservado", error.userMessage)
    }

    @Test fun missing_or_blank_message_uses_a_default_text() {
        assertEquals("No se encontró lo que buscabas", ApiErrors.fromResponse(404, "{}").userMessage)
        assertEquals("No se encontró lo que buscabas", ApiErrors.fromResponse(404, """{"message":"  "}""").userMessage)
        assertEquals("No se encontró lo que buscabas", ApiErrors.fromResponse(404, null).userMessage)
    }

    @Test fun body_that_is_not_json_does_not_crash() {
        assertNull(ApiErrors.messageFrom("<html><body>502 Bad Gateway</body></html>"))
        assertEquals("Los datos enviados no son válidos", ApiErrors.fromResponse(400, "<html>").userMessage)
    }

    @Test fun network_exception_has_a_friendly_message_and_keeps_the_cause() {
        val cause = IOException("timeout")
        val error = NetworkException(cause)
        assertTrue(error.userMessage.contains("conexión"))
        assertEquals(cause, error.cause)
    }

    @Test fun holiday_error_shares_the_same_hierarchy() {
        val error: AppException = HolidayHttpException(503)
        assertTrue(error is ApiException)
        assertEquals(503, (error as ApiException).code)
        assertNotNull(error.userMessage)
    }

    @Test fun catching_the_root_type_handles_any_failure() {
        val failures: List<() -> Unit> = listOf(
            { throw NetworkException() },
            { throw ConflictException("choca") },
            { throw ServerException(500) }
        )
        val messages = failures.map { fail ->
            try {
                fail()
                ""
            } catch (e: AppException) {
                e.userMessage
            }
        }
        assertTrue(messages.all { it.isNotBlank() })
    }
}
