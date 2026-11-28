package com.example.reservaespacios.data.remote

import com.example.reservaespacios.data.AuthResult
import com.example.reservaespacios.data.NetworkException
import com.example.reservaespacios.data.PasswordResetResult
import com.example.reservaespacios.data.ResetCodeResult
import com.example.reservaespacios.model.User
import com.example.reservaespacios.model.UserProfile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class RemoteAuthRepositoryTest {

    private class FakeAuthApi : AuthApiService {
        var offline = false
        var loginResponse: Response<UserDto>? = null
        var userResponse: Response<UserDto>? = null
        var resetResponse: Response<MessageResponse>? = null
        var profileResponse: Response<UserDto>? = null
        var lastProfileRequest: UpdateProfileRequest? = null

        private fun checkOnline() {
            if (offline) throw IOException("sin red")
        }

        override suspend fun login(request: LoginRequest): Response<UserDto> {
            checkOnline()
            return loginResponse ?: Response.success(UserDto(2, "Docente", request.email, "", "TEACHER"))
        }

        override suspend fun register(request: RegisterRequest): Response<UserDto> {
            checkOnline()
            return Response.success(201, UserDto(9, request.name, request.email, "", request.profile))
        }

        override suspend fun forgotPassword(request: ForgotPasswordRequest): Response<ForgotPasswordResponse> {
            checkOnline()
            return Response.success(ForgotPasswordResponse("Te enviamos un código", "123456"))
        }

        override suspend fun resetPassword(request: ResetPasswordRequest): Response<MessageResponse> {
            checkOnline()
            return resetResponse ?: Response.success(MessageResponse("Contraseña actualizada correctamente"))
        }

        override suspend fun updateProfile(id: Int, request: UpdateProfileRequest): Response<UserDto> {
            checkOnline()
            lastProfileRequest = request
            return profileResponse ?: Response.success(UserDto(id, request.name, "docente@instituto.cl", "", "TEACHER"))
        }

        override suspend fun getUserById(id: Int): Response<UserDto> {
            checkOnline()
            return userResponse ?: Response.success(UserDto(id, "Docente", "docente@instituto.cl", "", "TEACHER"))
        }
    }

    private val docente = User(2, "Docente", "docente@instituto.cl", "", UserProfile.TEACHER)

    @Test fun successful_login_returns_the_user_and_caches_it_without_password() = runBlocking {
        val cache = MemoryUserCache()
        val repo = RemoteAuthRepository(FakeAuthApi(), cache)

        val result = repo.login(" docente@instituto.cl ", "Docente123")

        assertTrue(result is AuthResult.Success)
        assertEquals(UserProfile.TEACHER, (result as AuthResult.Success).user.profile)
        assertEquals("", cache.user?.password)
    }

    @Test fun wrong_credentials_show_the_server_message() = runBlocking {
        val api = FakeAuthApi().apply { loginResponse = httpError(401, "Correo o contraseña incorrectos") }
        val repo = RemoteAuthRepository(api, MemoryUserCache())

        assertEquals(AuthResult.Failure("Correo o contraseña incorrectos"), repo.login("a@b.cl", "mala"))
    }

    @Test fun login_without_connection_explains_it() = runBlocking {
        val api = FakeAuthApi().apply { offline = true }
        val repo = RemoteAuthRepository(api, MemoryUserCache())

        assertEquals(AuthResult.Failure(NetworkException().userMessage), repo.login("a@b.cl", "Clave1234"))
    }

    @Test fun an_unknown_profile_from_the_server_does_not_crash_the_app() = runBlocking {
        val api = FakeAuthApi().apply { loginResponse = Response.success(UserDto(1, "X", "x@y.cl", "", "SUPERUSER")) }
        val repo = RemoteAuthRepository(api, MemoryUserCache())

        val result = repo.login("x@y.cl", "Clave1234")

        assertTrue(result is AuthResult.Failure)
    }

    @Test fun register_sends_the_chosen_profile() = runBlocking {
        val repo = RemoteAuthRepository(FakeAuthApi(), MemoryUserCache())

        val result = repo.register(" Pedro Soto ", "pedro@x.cl", "Clave1234", UserProfile.STUDENT)

        assertEquals(UserProfile.STUDENT, (result as AuthResult.Success).user.profile)
        assertEquals("Pedro Soto", result.user.name)
    }

    @Test fun restoring_the_session_offline_uses_the_local_copy() = runBlocking {
        val api = FakeAuthApi().apply { offline = true }
        val repo = RemoteAuthRepository(api, MemoryUserCache(docente))

        assertEquals(docente, repo.findById(2))
    }

    @Test fun restoring_a_session_of_a_deleted_account_returns_null() = runBlocking {
        val api = FakeAuthApi().apply { userResponse = httpError(404, "Usuario no encontrado") }
        val repo = RemoteAuthRepository(api, MemoryUserCache(docente))

        assertNull(repo.findById(2))
    }

    @Test fun password_recovery_step_one_returns_the_demo_code() = runBlocking {
        val repo = RemoteAuthRepository(FakeAuthApi(), MemoryUserCache())

        val result = repo.requestPasswordReset(" docente@instituto.cl ")

        assertEquals(ResetCodeResult.Sent("Te enviamos un código", "123456"), result)
    }

    @Test fun password_recovery_step_two_succeeds_with_the_right_code() = runBlocking {
        val repo = RemoteAuthRepository(FakeAuthApi(), MemoryUserCache())

        assertEquals(PasswordResetResult.Success, repo.resetPassword("docente@instituto.cl", "123456", "Nueva12345"))
    }

    @Test fun a_wrong_recovery_code_shows_the_server_message() = runBlocking {
        val api = FakeAuthApi().apply { resetResponse = httpError(400, "El código no es correcto") }
        val repo = RemoteAuthRepository(api, MemoryUserCache())

        assertEquals(
            PasswordResetResult.Failure("El código no es correcto"),
            repo.resetPassword("docente@instituto.cl", "000000", "Nueva12345")
        )
    }

    @Test fun editing_only_the_name_sends_no_passwords() = runBlocking {
        val api = FakeAuthApi()
        val cache = MemoryUserCache(docente)
        val repo = RemoteAuthRepository(api, cache)

        val result = repo.updateProfile(2, " Docente Nuevo ", null, null)

        assertEquals("Docente Nuevo", (result as AuthResult.Success).user.name)
        assertNull(api.lastProfileRequest?.currentPassword)
        assertNull(api.lastProfileRequest?.newPassword)
        assertEquals("Docente Nuevo", cache.user?.name) // la copia local también se actualiza
    }

    @Test fun changing_the_password_sends_both_the_current_and_the_new_one() = runBlocking {
        val api = FakeAuthApi()
        val repo = RemoteAuthRepository(api, MemoryUserCache())

        repo.updateProfile(2, "Docente", "Docente123", "Nueva12345")

        assertEquals("Docente123", api.lastProfileRequest?.currentPassword)
        assertEquals("Nueva12345", api.lastProfileRequest?.newPassword)
    }

    @Test fun a_wrong_current_password_is_reported() = runBlocking {
        val api = FakeAuthApi().apply { profileResponse = httpError(401, "La contraseña actual es incorrecta") }
        val repo = RemoteAuthRepository(api, MemoryUserCache())

        val result = repo.updateProfile(2, "Docente", "incorrecta1", "Nueva12345")

        assertEquals(AuthResult.Failure("La contraseña actual es incorrecta"), result)
        assertNotNull(api.lastProfileRequest)
    }
}
