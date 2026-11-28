package com.example.reservaespacios.ui

import com.example.reservaespacios.data.PasswordResetResult
import com.example.reservaespacios.data.ResetCodeResult
import com.example.reservaespacios.ui.auth.ForgotPasswordEvent
import com.example.reservaespacios.ui.auth.ForgotPasswordField
import com.example.reservaespacios.ui.auth.ForgotPasswordStep
import com.example.reservaespacios.ui.auth.ForgotPasswordViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ForgotPasswordViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = StubAuthRepository()
    private val prefs = FakeUserPreferences(lastEmail = "ana@instituto.cl")
    private fun vm() = ForgotPasswordViewModel(auth, prefs)

    private fun ForgotPasswordViewModel.toResetStep() {
        onEvent(ForgotPasswordEvent.RequestCode)
    }

    private fun ForgotPasswordViewModel.fillReset() {
        onEvent(ForgotPasswordEvent.CodeChanged("123456"))
        onEvent(ForgotPasswordEvent.PasswordChanged("Nueva12345"))
        onEvent(ForgotPasswordEvent.ConfirmPasswordChanged("Nueva12345"))
    }

    @Test
    fun `precarga el correo y empieza en el paso 1`() {
        val s = vm().uiState.value
        assertEquals("ana@instituto.cl", s.email)
        assertEquals(ForgotPasswordStep.REQUEST_CODE, s.step)
    }

    @Test
    fun `pedir codigo con correo invalido no llama al repositorio`() {
        val vm = vm()
        vm.onEvent(ForgotPasswordEvent.EmailChanged("malo"))
        vm.onEvent(ForgotPasswordEvent.RequestCode)
        assertNull(auth.lastResetEmail)
        assertNotNull(vm.uiState.value.errorOf(ForgotPasswordField.EMAIL))
    }

    @Test
    fun `pedir codigo avanza al paso 2 con el codigo demo`() {
        val vm = vm()
        vm.toResetStep()
        val s = vm.uiState.value
        assertEquals(ForgotPasswordStep.RESET, s.step)
        assertEquals("123456", s.demoCode)
        assertEquals("Código enviado", s.infoMessage)
    }

    @Test
    fun `pedir codigo fallido muestra el error y se queda en el paso 1`() {
        auth.resetCodeResult = ResetCodeResult.Failure("No existe una cuenta")
        val vm = vm()
        vm.toResetStep()
        assertEquals("No existe una cuenta", vm.uiState.value.submitError)
        assertEquals(ForgotPasswordStep.REQUEST_CODE, vm.uiState.value.step)
    }

    @Test
    fun `el codigo solo admite 6 digitos`() {
        val vm = vm()
        vm.onEvent(ForgotPasswordEvent.CodeChanged("12a34b56789"))
        assertEquals("123456", vm.uiState.value.code)
    }

    @Test
    fun `eventos de campos actualizan el estado`() {
        val vm = vm()
        vm.toResetStep()
        vm.onEvent(ForgotPasswordEvent.PasswordChanged("abc"))
        vm.onEvent(ForgotPasswordEvent.ConfirmPasswordChanged("xyz"))
        vm.onEvent(ForgotPasswordEvent.FieldBlurred(ForgotPasswordField.PASSWORD))
        vm.onEvent(ForgotPasswordEvent.TogglePasswordVisibility)
        val s = vm.uiState.value
        assertTrue(s.passwordVisible)
        assertNotNull(s.errorOf(ForgotPasswordField.PASSWORD))
        assertFalse(s.isFieldValid(ForgotPasswordField.PASSWORD))
    }

    @Test
    fun `cambiar la clave llega al paso final y guarda el correo`() {
        prefs.lastEmail = ""
        val vm = vm()
        vm.onEvent(ForgotPasswordEvent.EmailChanged("ana@instituto.cl"))
        vm.toResetStep()
        vm.fillReset()
        vm.onEvent(ForgotPasswordEvent.ResetPassword)

        assertEquals(Triple("ana@instituto.cl", "123456", "Nueva12345"), auth.lastResetArgs)
        assertEquals(ForgotPasswordStep.DONE, vm.uiState.value.step)
        assertEquals("", vm.uiState.value.password)
        assertEquals("ana@instituto.cl", prefs.lastEmail)
    }

    @Test
    fun `cambiar la clave con datos invalidos no llama al repositorio`() {
        val vm = vm()
        vm.toResetStep()
        vm.onEvent(ForgotPasswordEvent.ResetPassword)
        assertNull(auth.lastResetArgs)
    }

    @Test
    fun `cambiar la clave fallido muestra el error`() {
        auth.resetPasswordResult = PasswordResetResult.Failure("El código no es correcto")
        val vm = vm()
        vm.toResetStep()
        vm.fillReset()
        vm.onEvent(ForgotPasswordEvent.ResetPassword)
        assertEquals("El código no es correcto", vm.uiState.value.submitError)
        assertEquals(ForgotPasswordStep.RESET, vm.uiState.value.step)
    }

    @Test
    fun `cambiar correo vuelve al paso 1`() {
        val vm = vm()
        vm.toResetStep()
        vm.onEvent(ForgotPasswordEvent.ChangeEmail)
        assertEquals(ForgotPasswordStep.REQUEST_CODE, vm.uiState.value.step)
        assertNull(vm.uiState.value.demoCode)
    }

    @Test
    fun `clear restablece el estado inicial`() {
        val vm = vm()
        vm.toResetStep()
        vm.onEvent(ForgotPasswordEvent.Clear)
        assertEquals(ForgotPasswordStep.REQUEST_CODE, vm.uiState.value.step)
        assertEquals("", vm.uiState.value.code)
    }
}
