package com.example.reservaespacios.ui

import com.example.reservaespacios.data.AuthRepository
import com.example.reservaespacios.data.AuthResult
import com.example.reservaespacios.data.PasswordResetResult
import com.example.reservaespacios.data.ResetCodeResult
import com.example.reservaespacios.data.local.UserPreferences
import com.example.reservaespacios.model.User
import com.example.reservaespacios.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * Los ViewModels lanzan corrutinas en viewModelScope (Dispatchers.Main), que no existe en una prueba
 * JVM. Esta regla lo reemplaza por un dispatcher inmediato: cada launch se ejecuta al instante.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(UnconfinedTestDispatcher())
    override fun finished(description: Description) = Dispatchers.resetMain()
}

/** Preferencias en memoria (la real necesita Context de Android). */
class FakeUserPreferences(
    override var sessionUserId: Int? = null,
    override var lastEmail: String = ""
) : UserPreferences

fun testUser(
    id: Int = 1,
    name: String = "Ana Pérez",
    profile: UserProfile = UserProfile.STUDENT
) = User(id, name, "ana@instituto.cl", "", profile)

/** AuthRepository controlable: cada prueba fija la respuesta que quiere y revisa los argumentos recibidos. */
class StubAuthRepository : AuthRepository {
    var loginResult: AuthResult = AuthResult.Success(testUser())
    var registerResult: AuthResult = AuthResult.Success(testUser())
    var findByIdResult: User? = null
    var resetCodeResult: ResetCodeResult = ResetCodeResult.Sent("Código enviado", "123456")
    var resetPasswordResult: PasswordResetResult = PasswordResetResult.Success
    var updateProfileResult: AuthResult = AuthResult.Success(testUser())

    var lastLogin: Pair<String, String>? = null
    var lastRegisteredProfile: UserProfile? = null
    var lastResetEmail: String? = null
    var lastResetArgs: Triple<String, String, String>? = null
    var lastUpdate: List<Any?>? = null
    var loginCalls = 0

    override suspend fun login(email: String, password: String): AuthResult {
        loginCalls++
        lastLogin = email to password
        return loginResult
    }

    override suspend fun register(name: String, email: String, password: String, profile: UserProfile): AuthResult {
        lastRegisteredProfile = profile
        return registerResult
    }

    override suspend fun findById(id: Int): User? = findByIdResult

    override suspend fun requestPasswordReset(email: String): ResetCodeResult {
        lastResetEmail = email
        return resetCodeResult
    }

    override suspend fun resetPassword(email: String, code: String, newPassword: String): PasswordResetResult {
        lastResetArgs = Triple(email, code, newPassword)
        return resetPasswordResult
    }

    override suspend fun updateProfile(
        userId: Int,
        name: String,
        currentPassword: String?,
        newPassword: String?
    ): AuthResult {
        lastUpdate = listOf(userId, name, currentPassword, newPassword)
        return updateProfileResult
    }
}
