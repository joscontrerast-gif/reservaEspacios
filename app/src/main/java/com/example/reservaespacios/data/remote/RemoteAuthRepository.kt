package com.example.reservaespacios.data.remote

import com.example.reservaespacios.data.AppException
import com.example.reservaespacios.data.AuthRepository
import com.example.reservaespacios.data.AuthResult
import com.example.reservaespacios.data.NotFoundException
import com.example.reservaespacios.data.PasswordResetResult
import com.example.reservaespacios.data.ResetCodeResult
import com.example.reservaespacios.data.UserCache
import com.example.reservaespacios.model.User
import com.example.reservaespacios.model.UserProfile
import retrofit2.Response

/**
 * Autenticación contra auth-service. Las contraseñas viajan al servidor, que las guarda con hash
 * y sal; en el teléfono solo queda una copia del usuario (sin contraseña) para restaurar la sesión
 * cuando no hay conexión.
 */
class RemoteAuthRepository(
    private val api: AuthApiService,
    private val cache: UserCache
) : RemoteRepository(), AuthRepository {

    override suspend fun login(email: String, password: String): AuthResult =
        toAuthResult { api.login(LoginRequest(email.trim(), password)) }

    override suspend fun register(
        name: String,
        email: String,
        password: String,
        profile: UserProfile
    ): AuthResult =
        toAuthResult { api.register(RegisterRequest(name.trim(), email.trim(), password, profile.name)) }

    override suspend fun findById(id: Int): User? =
        try {
            val user = parse { call { api.getUserById(id) }.toDomain() }
            cache.saveUser(user)
            user
        } catch (e: NotFoundException) {
            null // la cuenta ya no existe: se descarta la sesión guardada
        } catch (e: AppException) {
            cache.findUser(id) // sin conexión u otro fallo: se usa la copia local
        }

    override suspend fun requestPasswordReset(email: String): ResetCodeResult =
        try {
            val response = call { api.forgotPassword(ForgotPasswordRequest(email.trim())) }
            ResetCodeResult.Sent(response.message, response.devCode)
        } catch (e: AppException) {
            ResetCodeResult.Failure(e.userMessage)
        }

    override suspend fun resetPassword(email: String, code: String, newPassword: String): PasswordResetResult =
        try {
            call { api.resetPassword(ResetPasswordRequest(email.trim(), code.trim(), newPassword)) }
            PasswordResetResult.Success
        } catch (e: AppException) {
            PasswordResetResult.Failure(e.userMessage)
        }

    override suspend fun updateProfile(
        userId: Int,
        name: String,
        currentPassword: String?,
        newPassword: String?
    ): AuthResult =
        toAuthResult { api.updateProfile(userId, UpdateProfileRequest(name.trim(), currentPassword, newPassword)) }

    /** Ejecuta la llamada, guarda la copia local del usuario y convierte cualquier fallo en un mensaje. */
    private suspend fun toAuthResult(request: suspend () -> Response<UserDto>): AuthResult =
        try {
            val user = parse { call(request).toDomain() }
            cache.saveUser(user)
            AuthResult.Success(user)
        } catch (e: AppException) {
            AuthResult.Failure(e.userMessage)
        }
}
