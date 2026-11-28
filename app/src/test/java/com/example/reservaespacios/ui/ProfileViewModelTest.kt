package com.example.reservaespacios.ui

import com.example.reservaespacios.data.AuthResult
import com.example.reservaespacios.data.SessionStore
import com.example.reservaespacios.ui.profile.ProfileEvent
import com.example.reservaespacios.ui.profile.ProfileField
import com.example.reservaespacios.ui.profile.ProfileViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProfileViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = StubAuthRepository()
    private val session = SessionStore().apply { signIn(testUser(5, "Ana Pérez")) }
    private fun vm() = ProfileViewModel(auth, session)

    @Test
    fun `carga el nombre del usuario con sesion`() {
        assertEquals("Ana Pérez", vm().uiState.value.name)
    }

    @Test
    fun `nombre invalido bloquea el envio`() {
        val vm = vm()
        vm.onEvent(ProfileEvent.NameChanged("A"))
        vm.onEvent(ProfileEvent.Submit)
        assertNull(auth.lastUpdate)
        assertNotNull(vm.uiState.value.errorOf(ProfileField.NAME))
    }

    @Test
    fun `solo cambiar el nombre no envia contrasenas`() {
        auth.updateProfileResult = AuthResult.Success(testUser(5, "Ana Nueva"))
        val vm = vm()
        vm.onEvent(ProfileEvent.NameChanged("Ana Nueva"))
        vm.onEvent(ProfileEvent.Submit)

        assertEquals(listOf<Any?>(5, "Ana Nueva", null, null), auth.lastUpdate)
        assertEquals("Ana Nueva", session.currentUser.value?.name)
        assertEquals("Perfil actualizado correctamente", vm.uiState.value.savedMessage)
    }

    @Test
    fun `cambiar la contrasena envia la actual y la nueva`() {
        val vm = vm()
        vm.onEvent(ProfileEvent.CurrentPasswordChanged("Actual1234"))
        vm.onEvent(ProfileEvent.NewPasswordChanged("Nueva12345"))
        vm.onEvent(ProfileEvent.ConfirmPasswordChanged("Nueva12345"))
        vm.onEvent(ProfileEvent.Submit)
        assertEquals(listOf<Any?>(5, "Ana Pérez", "Actual1234", "Nueva12345"), auth.lastUpdate)
    }

    @Test
    fun `contrasena nueva igual a la actual es error`() {
        val vm = vm()
        vm.onEvent(ProfileEvent.CurrentPasswordChanged("Actual1234"))
        vm.onEvent(ProfileEvent.NewPasswordChanged("Actual1234"))
        vm.onEvent(ProfileEvent.ConfirmPasswordChanged("Actual1234"))
        vm.onEvent(ProfileEvent.Submit)
        assertNull(auth.lastUpdate)
        assertTrue(ProfileField.NEW_PASSWORD in vm.uiState.value.errors)
    }

    @Test
    fun `error del servidor se muestra y se borra al escribir`() {
        auth.updateProfileResult = AuthResult.Failure("La contraseña actual es incorrecta")
        val vm = vm()
        vm.onEvent(ProfileEvent.Submit)
        assertEquals("La contraseña actual es incorrecta", vm.uiState.value.submitError)
        assertFalse(vm.uiState.value.isLoading)
        vm.onEvent(ProfileEvent.CurrentPasswordChanged("x"))
        assertNull(vm.uiState.value.submitError)
    }

    @Test
    fun `blur visibilidad y mensaje mostrado`() {
        val vm = vm()
        vm.onEvent(ProfileEvent.FieldBlurred(ProfileField.NAME))
        assertTrue(ProfileField.NAME in vm.uiState.value.touched)
        vm.onEvent(ProfileEvent.TogglePasswordVisibility)
        assertTrue(vm.uiState.value.passwordVisible)
        vm.onEvent(ProfileEvent.Submit)
        vm.onEvent(ProfileEvent.MessageShown)
        assertNull(vm.uiState.value.savedMessage)
    }

    @Test
    fun `sin sesion no envia nada`() {
        session.signOut()
        val vm = vm()
        vm.onEvent(ProfileEvent.NameChanged("Ana Pérez"))
        vm.onEvent(ProfileEvent.Submit)
        assertNull(auth.lastUpdate)
    }
}
