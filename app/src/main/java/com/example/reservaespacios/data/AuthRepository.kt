package com.example.reservaespacios.data

import com.example.reservaespacios.model.User
import com.example.reservaespacios.model.UserProfile

sealed interface AuthResult {
    data class Success(val user: User) : AuthResult
    data class Failure(val message: String) : AuthResult
}

sealed interface ResetCodeResult {
    /** [demoCode] solo existe en modo demo (simula el correo con el código). */
    data class Sent(val message: String, val demoCode: String?) : ResetCodeResult
    data class Failure(val message: String) : ResetCodeResult
}

sealed interface PasswordResetResult {
    data object Success : PasswordResetResult
    data class Failure(val message: String) : PasswordResetResult
}

/**
 * Contrato que usan los ViewModels. Implementaciones: RemoteAuthRepository (app real, habla con
 * auth-service) y FakeAuthRepository (pruebas). Lo que una implementación no soporta responde "no disponible".
 */
interface AuthRepository {
    suspend fun login(email: String, password: String): AuthResult
    suspend fun register(name: String, email: String, password: String, profile: UserProfile): AuthResult

    /** Busca un usuario por id (para restaurar la sesión guardada). */
    suspend fun findById(id: Int): User? = null

    /** Paso 1 de la recuperación: pide un código de verificación para ese correo. */
    suspend fun requestPasswordReset(email: String): ResetCodeResult =
        ResetCodeResult.Failure("La recuperación de contraseña no está disponible")

    /** Paso 2: cambia la contraseña usando el código recibido. */
    suspend fun resetPassword(email: String, code: String, newPassword: String): PasswordResetResult =
        PasswordResetResult.Failure("La recuperación de contraseña no está disponible")

    /**
     * Modifica el perfil. Para cambiar la contraseña hay que enviar la actual ([currentPassword])
     * y la nueva ([newPassword]); si ambas son null solo se cambia el nombre.
     */
    suspend fun updateProfile(
        userId: Int,
        name: String,
        currentPassword: String?,
        newPassword: String?
    ): AuthResult = AuthResult.Failure("La edición de perfil no está disponible")
}