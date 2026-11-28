package com.example.reservaespacios.ui

import com.example.reservaespacios.data.SessionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class SessionViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    @Test
    fun `restaura la sesion guardada al iniciar`() {
        val prefs = FakeUserPreferences(sessionUserId = 1)
        val auth = StubAuthRepository().apply { findByIdResult = testUser(1) }
        val vm = SessionViewModel(SessionStore(prefs), auth)

        assertEquals(1, vm.currentUser.value?.id)
        assertFalse(vm.restoring.value)
    }

    @Test
    fun `sin sesion guardada no hay usuario`() {
        val vm = SessionViewModel(SessionStore(FakeUserPreferences()), StubAuthRepository())
        assertNull(vm.currentUser.value)
        assertFalse(vm.restoring.value)
    }

    @Test
    fun `si el usuario guardado ya no existe se descarta la sesion`() {
        val prefs = FakeUserPreferences(sessionUserId = 9)
        val vm = SessionViewModel(SessionStore(prefs), StubAuthRepository())
        assertNull(vm.currentUser.value)
        assertNull(prefs.sessionUserId)
    }

    @Test
    fun `signOut cierra la sesion y borra la preferencia`() {
        val prefs = FakeUserPreferences(sessionUserId = 1)
        val auth = StubAuthRepository().apply { findByIdResult = testUser(1) }
        val vm = SessionViewModel(SessionStore(prefs), auth)

        vm.signOut()

        assertNull(vm.currentUser.value)
        assertNull(prefs.sessionUserId)
    }
}
