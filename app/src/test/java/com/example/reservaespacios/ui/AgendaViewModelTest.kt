package com.example.reservaespacios.ui

import com.example.reservaespacios.model.ReservationStatus
import com.example.reservaespacios.ui.agenda.AgendaViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class AgendaViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    @Test
    fun `solo muestra aprobadas futuras ordenadas`() {
        val today = LocalDate.now()
        val repo = StubReservationRepository(
            listOf(
                reservation(1, status = ReservationStatus.APPROVED, date = today.plusDays(5)),
                reservation(2, status = ReservationStatus.APPROVED, date = today.plusDays(2)),
                reservation(3, status = ReservationStatus.PENDING, date = today.plusDays(1)),
                reservation(4, status = ReservationStatus.APPROVED, date = today.minusDays(1))
            )
        )
        val vm = AgendaViewModel(repo)
        assertEquals(listOf(2, 1), vm.uiState.value.reservations.map { it.id })
    }

    @Test
    fun `se actualiza cuando cambian las reservas`() {
        val repo = StubReservationRepository()
        val vm = AgendaViewModel(repo)
        assertEquals(0, vm.uiState.value.reservations.size)
        repo.state.value = listOf(reservation(1, status = ReservationStatus.APPROVED))
        assertEquals(1, vm.uiState.value.reservations.size)
    }
}
