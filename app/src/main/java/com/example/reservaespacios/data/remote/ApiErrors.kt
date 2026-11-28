package com.example.reservaespacios.data.remote

import com.example.reservaespacios.data.ApiException
import com.example.reservaespacios.data.BadRequestException
import com.example.reservaespacios.data.ConflictException
import com.example.reservaespacios.data.ForbiddenException
import com.example.reservaespacios.data.NotFoundException
import com.example.reservaespacios.data.ServerException
import com.example.reservaespacios.data.UnauthorizedException
import com.google.gson.Gson
import com.google.gson.JsonParseException

/** Convierte una respuesta HTTP de error en la excepción que corresponde. Función pura: se prueba sin red. */
object ApiErrors {

    private data class ErrorBody(val message: String?)

    private val gson = Gson()

    /** Los microservicios responden los errores como {"message": "..."}. */
    fun messageFrom(body: String?): String? =
        try {
            gson.fromJson(body, ErrorBody::class.java)?.message?.takeIf { it.isNotBlank() }
        } catch (e: JsonParseException) {
            null // el cuerpo no era JSON (por ejemplo, una página HTML de un proxy)
        }

    fun fromResponse(code: Int, body: String?): ApiException {
        val message = messageFrom(body)
        return when (code) {
            400 -> BadRequestException(message ?: "Los datos enviados no son válidos")
            401 -> UnauthorizedException(message ?: "Credenciales incorrectas")
            403 -> ForbiddenException(message ?: "No tienes permiso para hacer esto")
            404 -> NotFoundException(message ?: "No se encontró lo que buscabas")
            409 -> ConflictException(message ?: "La operación choca con datos existentes")
            in 500..599 -> ServerException(code)
            else -> ApiException(code, message ?: "Ocurrió un error inesperado ($code)")
        }
    }
}
