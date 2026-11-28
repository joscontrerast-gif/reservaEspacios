package com.example.reservaespacios.data.remote

import com.example.reservaespacios.data.ApiException
import com.example.reservaespacios.data.NetworkException
import com.google.gson.JsonParseException
import retrofit2.Response
import java.io.IOException
import java.time.DateTimeException

/**
 * Base de todos los repositorios remotos (herencia): concentra en un solo lugar cómo se
 * ejecuta una llamada Retrofit y cómo se traducen sus fallos a [com.example.reservaespacios.data.AppException].
 * Así cada repositorio hijo solo se ocupa de su propia lógica.
 */
abstract class RemoteRepository {

    /** Ejecuta la llamada y devuelve el cuerpo. Lanza una excepción de la jerarquía de [ApiException]/[NetworkException]. */
    protected suspend fun <T> call(request: suspend () -> Response<T>): T {
        val response = try {
            request()
        } catch (e: IOException) {
            throw NetworkException(e)
        } catch (e: JsonParseException) {
            throw ApiException(502, "El servidor respondió con datos que la app no entiende", e)
        }
        checkSuccess(response)
        return response.body()
            ?: throw ApiException(response.code(), "El servidor devolvió una respuesta vacía")
    }

    /** Para llamadas sin cuerpo de respuesta (por ejemplo un DELETE que responde 204). */
    protected suspend fun callNoBody(request: suspend () -> Response<*>) {
        val response = try {
            request()
        } catch (e: IOException) {
            throw NetworkException(e)
        }
        checkSuccess(response)
    }

    private fun checkSuccess(response: Response<*>) {
        if (!response.isSuccessful) {
            throw ApiErrors.fromResponse(response.code(), response.errorBody()?.string())
        }
    }

    /** Convierte DTO → modelo. Si el servidor mandó un valor desconocido (perfil, estado, fecha), falla de forma controlada. */
    protected inline fun <R> parse(block: () -> R): R =
        try {
            block()
        } catch (e: IllegalArgumentException) {
            throw ApiException(502, "El servidor envió un dato que la app no reconoce", e)
        } catch (e: DateTimeException) {
            throw ApiException(502, "El servidor envió una fecha u hora inválida", e)
        }
}
