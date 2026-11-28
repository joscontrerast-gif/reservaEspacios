package com.example.reservaespacios.ui

import com.example.reservaespacios.data.ReservationActionResult
import com.example.reservaespacios.model.ReservationStatus
import com.example.reservaespacios.ui.review.ReviewEvent
import com.example.reservaespacios.ui.review.ReviewViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReviewViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val repo = StubReservationRepository(
        listOf(reservation(1), reservation(2, status = ReservationStatus.APPROVED))
    )
    private fun vm() = ReviewViewModel(repo)

    @Test
    fun `separa pendientes y resueltas`() {
        val s = vm().uiState.value
        assertEquals(listOf(1), s.pending.map { it.id })
        assertEquals(listOf(2), s.resolved.map { it.id })
    }

    @Test
    fun `aprobar muestra confirmacion`() {
        val vm = vm()
        vm.onEvent(ReviewEvent.ApproveClicked(1))
        assertEquals(1, repo.approvedId)
        assertEquals("Solicitud aprobada correctamente", vm.uiState.value.feedback)
        assertNull(vm.uiState.value.processingId)
        vm.onEvent(ReviewEvent.FeedbackShown)
        assertNull(vm.uiState.value.feedback)
    }

    @Test
    fun `aprobar con conflicto muestra el motivo`() {
        repo.approveResult = ReservationActionResult.Failure("Choca con otra reserva")
        val vm = vm()
        vm.onEvent(ReviewEvent.ApproveClicked(1))
        assertEquals("Choca con otra reserva", vm.uiState.value.feedback)
    }

    @Test
    fun `abrir rechazo exige un motivo`() {
        val vm = vm()
        vm.onEvent(ReviewEvent.OpenReject(reservation(1)))
        val s = vm.uiState.value
        assertNotNull(s.rejectingReservation)
        assertNotNull(s.rejectReasonError)
        assertNull(s.visibleReasonError) // aun no se toca el campo
        vm.onEvent(ReviewEvent.ReasonBlurred)
        assertNotNull(vm.uiState.value.visibleReasonError)
    }

    @Test
    fun `confirmar con motivo invalido no rechaza`() {
        val vm = vm()
        vm.onEvent(ReviewEvent.OpenReject(reservation(1)))
        vm.onEvent(ReviewEvent.ReasonChanged("corto"))
        vm.onEvent(ReviewEvent.ConfirmReject)
        assertNull(repo.lastRejectReason)
        assertTrue(vm.uiState.value.rejectReasonTouched)
    }

    @Test
    fun `confirmar sin abrir el dialogo no hace nada`() {
        val vm = vm()
        vm.onEvent(ReviewEvent.ConfirmReject)
        assertNull(repo.lastRejectReason)
    }

    @Test
    fun `rechazar con motivo valido cierra el dialogo`() {
        val vm = vm()
        vm.onEvent(ReviewEvent.OpenReject(reservation(1)))
        vm.onEvent(ReviewEvent.ReasonChanged("El espacio estará en mantenimiento"))
        vm.onEvent(ReviewEvent.ConfirmReject)
        assertEquals("El espacio estará en mantenimiento", repo.lastRejectReason)
        assertNull(vm.uiState.value.rejectingReservation)
        assertEquals("Solicitud rechazada", vm.uiState.value.feedback)
    }

    @Test
    fun `rechazo fallido deja el dialogo abierto con el mensaje`() {
        repo.rejectResult = ReservationActionResult.Failure("Sin conexión")
        val vm = vm()
        vm.onEvent(ReviewEvent.OpenReject(reservation(1)))
        vm.onEvent(ReviewEvent.ReasonChanged("El espacio estará en mantenimiento"))
        vm.onEvent(ReviewEvent.ConfirmReject)
        assertEquals("Sin conexión", vm.uiState.value.feedback)
        assertNotNull(vm.uiState.value.rejectingReservation)
    }

    @Test
    fun `descartar el rechazo limpia el formulario`() {
        val vm = vm()
        vm.onEvent(ReviewEvent.OpenReject(reservation(1)))
        vm.onEvent(ReviewEvent.ReasonChanged("algo"))
        vm.onEvent(ReviewEvent.DismissReject)
        assertNull(vm.uiState.value.rejectingReservation)
        assertEquals("", vm.uiState.value.rejectReason)
    }
}
