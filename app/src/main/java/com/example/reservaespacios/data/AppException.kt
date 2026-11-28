package com.example.reservaespacios.data

/**
 * Raíz de los errores que pueden ocurrir al hablar con los microservicios.
 *
 * Jerarquía de herencia: cada tipo de fallo es una subclase con su propio mensaje. Los
 * repositorios atrapan [AppException] y la interfaz muestra [userMessage] sin necesitar
 * saber qué falló exactamente (polimorfismo).
 *
 *   AppException
 *   ├── NetworkException          sin conexión / servidor caído
 *   └── ApiException(code)        el servidor respondió con un error HTTP
 *       ├── BadRequestException   400
 *       ├── UnauthorizedException 401
 *       ├── ForbiddenException    403
 *       ├── NotFoundException     404
 *       ├── ConflictException     409
 *       └── ServerException       5xx
 */
sealed class AppException(val userMessage: String, cause: Throwable? = null) :
    Exception(userMessage, cause)

/** No se pudo llegar al servidor (sin internet, servidor apagado o tiempo agotado). */
class NetworkException(cause: Throwable? = null) :
    AppException("No hay conexión con el servidor. Revisa tu red e inténtalo de nuevo.", cause)

/** El servidor respondió, pero con un código de error HTTP. */
open class ApiException(val code: Int, userMessage: String, cause: Throwable? = null) :
    AppException(userMessage, cause)

class BadRequestException(userMessage: String) : ApiException(400, userMessage)
class UnauthorizedException(userMessage: String) : ApiException(401, userMessage)
class ForbiddenException(userMessage: String) : ApiException(403, userMessage)
class NotFoundException(userMessage: String) : ApiException(404, userMessage)
class ConflictException(userMessage: String) : ApiException(409, userMessage)
class ServerException(code: Int) :
    ApiException(code, "El servidor tuvo un problema ($code). Inténtalo más tarde.")
