package com.example.reservaespacios.ui

import com.example.reservaespacios.data.ReservationActionResult
import com.example.reservaespacios.data.SessionStore
import com.example.reservaespacios.model.ReservationStatus
import com.example.reservaespacios.ui.myreservations.MyReservationsEvent
import com.example.reservaespacios.ui.myreservations.MyReservationsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class MyReservationsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val session = SessionStore().apply { signIn(testUser(1)) }
    private val repo = StubReservationRepository(
        listOf(reservation(1, 1), reservation(2, 1), reservation(3, 2))
    )
    private fun vm() = MyReservationsViewModel(repo, session)

    @Test
    fun `muestra solo mis reservas, las mas nuevas primero`() {
        assertEquals(listOf(2, 1), vm().uiState.value.reservations.map { it.id })
    }

    @Test
    fun `sin sesion la lista queda vacia y se actualiza al iniciar`() {
        session.signOut()
        val vm = vm()
        assertEquals(emptyList<Any>(), vm.uiState.value.reservations)
        session.signIn(testUser(2))
        assertEquals(listOf(3), vm.uiState.value.reservations.map { it.id })
    }

    @Test
    fun `la lista se actualiza cuando cambia el repositorio`() {
        val vm = vm()
        repo.state.value = repo.state.value + reservation(4, 1)
        assertEquals(4, vm.uiState.value.reservations.first().id)
    }

    @Test
    fun `pedir cancelar abre la confirmacion y descartar la cierra`() {
        val vm = vm()
        vm.onEvent(MyReservationsEvent.CancelClicked(reservation(1, 1)))
        assertNotNull(vm.uiState.value.cancelling)
        vm.onEvent(MyReservationsEvent.DismissCancel)
        assertNull(vm.uiState.value.cancelling)
    }

    @Test
    fun `una reserva que no se puede cancelar da aviso`() {
        val vm = vm()
        val past = reservation(1, 1, ReservationStatus.APPROVED, LocalDate.now().minusDays(2))
        vm.onEvent(MyReservationsEvent.CancelClicked(past))
        assertNull(vm.uiState.value.cancelling)
        assertEquals("Esta solicitud ya no se puede cancelar.", vm.uiState.value.feedback)
        vm.onEvent(MyReservationsEvent.FeedbackShown)
        assertNull(vm.uiState.value.feedback)
    }

    @Test
    fun `confirmar cancelacion llama al repositorio y avisa`() {
        val vm = vm()
        vm.onEvent(MyReservationsEvent.CancelClicked(reservation(1, 1)))
        vm.onEvent(MyReservationsEvent.ConfirmCancel)
        assertEquals(1, repo.cancelledId)
        assertEquals("Solicitud cancelada.", vm.uiState.value.feedback)
        assertNull(vm.uiState.value.cancelling)
        assertNull(vm.uiState.value.processingId)
    }

    @Test
    fun `cancelacion fallida muestra el mensaje del servidor`() {
        repo.cancelResult = ReservationActionResult.Failure("No se pudo cancelar")
        val vm = vm()
        vm.onEvent(MyReservationsEvent.CancelClicked(reservation(1, 1)))
        vm.onEvent(MyReservationsEvent.ConfirmCancel)
        assertEquals("No se pudo cancelar", vm.uiState.value.feedback)
    }

    @Test
    fun `confirmar sin seleccion no hace nada`() {
        val vm = vm()
        vm.onEvent(MyReservationsEvent.ConfirmCancel)
        assertNull(repo.cancelledId)
    }
}
