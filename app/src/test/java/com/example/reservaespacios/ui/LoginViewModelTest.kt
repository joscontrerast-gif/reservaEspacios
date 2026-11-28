package com.example.reservaespacios.ui

import com.example.reservaespacios.data.AuthResult
import com.example.reservaespacios.data.SessionStore
import com.example.reservaespacios.ui.auth.LoginEvent
import com.example.reservaespacios.ui.auth.LoginField
import com.example.reservaespacios.ui.auth.LoginViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LoginViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = StubAuthRepository()
    private val session = SessionStore()
    private val prefs = FakeUserPreferences(lastEmail = "previo@instituto.cl")
    private fun vm() = LoginViewModel(auth, session, prefs)

    @Test
    fun `precarga el ultimo correo usado`() {
        assertEquals("previo@instituto.cl", vm().uiState.value.email)
    }

    @Test
    fun `cambiar correo y clave actualiza el estado y valida`() {
        val vm = vm()
        vm.onEvent(LoginEvent.EmailChanged("malo"))
        vm.onEvent(LoginEvent.PasswordChanged(""))
        val s = vm.uiState.value
        assertEquals("malo", s.email)
        assertTrue(LoginField.EMAIL in s.errors)
        assertTrue(LoginField.PASSWORD in s.errors)
        assertFalse(s.isFormValid)
    }

    @Test
    fun `el error solo se muestra tras tocar el campo`() {
        val vm = vm()
        vm.onEvent(LoginEvent.PasswordChanged(""))
        assertNull(vm.uiState.value.errorOf(LoginField.PASSWORD))
        vm.onEvent(LoginEvent.FieldBlurred(LoginField.PASSWORD))
        assertNotNull(vm.uiState.value.errorOf(LoginField.PASSWORD))
    }

    @Test
    fun `alterna la visibilidad de la clave`() {
        val vm = vm()
        vm.onEvent(LoginEvent.TogglePasswordVisibility)
        assertTrue(vm.uiState.value.passwordVisible)
        vm.onEvent(LoginEvent.TogglePasswordVisibility)
        assertFalse(vm.uiState.value.passwordVisible)
    }

    @Test
    fun `enviar con formulario invalido no llama al repositorio`() {
        val vm = vm()
        vm.onEvent(LoginEvent.EmailChanged(""))
        vm.onEvent(LoginEvent.Submit)
        assertEquals(0, auth.loginCalls)
        assertEquals(LoginField.entries.toSet(), vm.uiState.value.touched)
    }

    @Test
    fun `login correcto abre sesion guarda el correo y limpia la clave`() {
        val vm = vm()
        vm.onEvent(LoginEvent.EmailChanged("ana@instituto.cl"))
        vm.onEvent(LoginEvent.PasswordChanged("Secreta123"))
        vm.onEvent(LoginEvent.Submit)

        assertEquals("ana@instituto.cl" to "Secreta123", auth.lastLogin)
        assertNotNull(session.currentUser.value)
        assertEquals("ana@instituto.cl", prefs.lastEmail)
        assertEquals("", vm.uiState.value.password)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun `login fallido muestra el mensaje y no abre sesion`() {
        auth.loginResult = AuthResult.Failure("Correo o contraseña incorrectos")
        val vm = vm()
        vm.onEvent(LoginEvent.EmailChanged("ana@instituto.cl"))
        vm.onEvent(LoginEvent.PasswordChanged("Secreta123"))
        vm.onEvent(LoginEvent.Submit)

        assertEquals("Correo o contraseña incorrectos", vm.uiState.value.submitError)
        assertFalse(vm.uiState.value.isLoading)
        assertNull(session.currentUser.value)
    }

    @Test
    fun `escribir despues de un error lo borra`() {
        auth.loginResult = AuthResult.Failure("x")
        val vm = vm()
        vm.onEvent(LoginEvent.EmailChanged("ana@instituto.cl"))
        vm.onEvent(LoginEvent.PasswordChanged("Secreta123"))
        vm.onEvent(LoginEvent.Submit)
        vm.onEvent(LoginEvent.PasswordChanged("Otra12345"))
        assertNull(vm.uiState.value.submitError)
    }
}
