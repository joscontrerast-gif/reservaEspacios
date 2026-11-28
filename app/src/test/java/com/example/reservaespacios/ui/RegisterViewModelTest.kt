package com.example.reservaespacios.ui

import com.example.reservaespacios.data.AuthResult
import com.example.reservaespacios.data.SessionStore
import com.example.reservaespacios.model.UserProfile
import com.example.reservaespacios.ui.auth.RegisterEvent
import com.example.reservaespacios.ui.auth.RegisterField
import com.example.reservaespacios.ui.auth.RegisterViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RegisterViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = StubAuthRepository()
    private val session = SessionStore()
    private fun vm() = RegisterViewModel(auth, session)

    private fun RegisterViewModel.fillValid() {
        onEvent(RegisterEvent.NameChanged("Ana Pérez"))
        onEvent(RegisterEvent.EmailChanged("ana@instituto.cl"))
        onEvent(RegisterEvent.PasswordChanged("Secreta123"))
        onEvent(RegisterEvent.ConfirmPasswordChanged("Secreta123"))
        onEvent(RegisterEvent.ProfileSelected(UserProfile.TEACHER))
    }

    @Test
    fun `estado inicial es invalido`() {
        assertFalse(vm().uiState.value.isFormValid)
    }

    @Test
    fun `confirmar clave distinta genera error`() {
        val vm = vm()
        vm.onEvent(RegisterEvent.PasswordChanged("Secreta123"))
        vm.onEvent(RegisterEvent.ConfirmPasswordChanged("Distinta123"))
        assertTrue(RegisterField.CONFIRM_PASSWORD in vm.uiState.value.errors)
    }

    @Test
    fun `elegir perfil lo marca como tocado`() {
        val vm = vm()
        vm.onEvent(RegisterEvent.ProfileSelected(UserProfile.STAFF))
        assertEquals(UserProfile.STAFF, vm.uiState.value.profile)
        assertTrue(RegisterField.PROFILE in vm.uiState.value.touched)
    }

    @Test
    fun `blur y visibilidad actualizan el estado`() {
        val vm = vm()
        vm.onEvent(RegisterEvent.FieldBlurred(RegisterField.NAME))
        assertNotNull(vm.uiState.value.errorOf(RegisterField.NAME))
        vm.onEvent(RegisterEvent.TogglePasswordVisibility)
        assertTrue(vm.uiState.value.passwordVisible)
    }

    @Test
    fun `enviar invalido marca todos los campos y no llama al repositorio`() {
        val vm = vm()
        vm.onEvent(RegisterEvent.Submit)
        assertEquals(RegisterField.entries.toSet(), vm.uiState.value.touched)
        assertNull(auth.lastRegisteredProfile)
    }

    @Test
    fun `registro correcto inicia sesion automaticamente`() {
        val vm = vm()
        vm.fillValid()
        vm.onEvent(RegisterEvent.Submit)
        assertEquals(UserProfile.TEACHER, auth.lastRegisteredProfile)
        assertNotNull(session.currentUser.value)
        assertEquals("", vm.uiState.value.name)
    }

    @Test
    fun `registro fallido muestra el error`() {
        auth.registerResult = AuthResult.Failure("Este correo ya está registrado")
        val vm = vm()
        vm.fillValid()
        vm.onEvent(RegisterEvent.Submit)
        assertEquals("Este correo ya está registrado", vm.uiState.value.submitError)
        assertFalse(vm.uiState.value.isLoading)
        assertNull(session.currentUser.value)
        vm.onEvent(RegisterEvent.EmailChanged("otro@instituto.cl"))
        assertNull(vm.uiState.value.submitError)
    }
}
