package com.example.reservaespacios.ui

import com.example.reservaespacios.data.HolidayResult
import com.example.reservaespacios.data.SessionStore
import com.example.reservaespacios.data.ConflictException
import com.example.reservaespacios.model.AcademicClass
import com.example.reservaespacios.model.Holiday
import com.example.reservaespacios.model.ReservationStatus
import com.example.reservaespacios.model.Space
import com.example.reservaespacios.model.UserProfile
import com.example.reservaespacios.ui.reservation.ReservationField
import com.example.reservaespacios.ui.reservation.ReservationFormEvent
import com.example.reservaespacios.ui.reservation.ReservationFormViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class ReservationFormViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val space = Space(1, "Sala 101", 30, "S101")
    private val spaces = StubSpaceRepository(listOf(space))
    private val schedule = StubScheduleRepository()
    private val reservations = StubReservationRepository()
    private val holidays = StubHolidayRepository()
    private val session = SessionStore().apply { signIn(testUser(1, profile = UserProfile.STUDENT)) }
    private val fmt = DateTimeFormatter.ofPattern("dd/MM/uuuu")
    private val inThreeDays = LocalDate.now().plusDays(3)

    private fun vm() = ReservationFormViewModel(spaces, schedule, reservations, session, holidays)

    private fun ReservationFormViewModel.fillValid(date: LocalDate = inThreeDays, end: String = "11:00") {
        onEvent(ReservationFormEvent.SpaceSelected(space))
        onEvent(ReservationFormEvent.ActivityChanged("Estudio grupal"))
        onEvent(ReservationFormEvent.AttendeesChanged("10"))
        onEvent(ReservationFormEvent.DateChanged(date.format(fmt)))
        onEvent(ReservationFormEvent.StartTimeChanged("10:00"))
        onEvent(ReservationFormEvent.EndTimeChanged(end))
    }

    @Test
    fun `carga espacios y el perfil del usuario`() {
        val s = vm().uiState.value
        assertEquals(listOf(space), s.spaces)
        assertNotNull(s.policy)
        assertFalse(s.isFormValid) // faltan campos
    }

    @Test
    fun `formulario completo es valido`() {
        val vm = vm()
        vm.fillValid()
        vm.onEvent(ReservationFormEvent.FieldBlurred(ReservationField.ACTIVITY))
        val s = vm.uiState.value
        assertTrue(s.errors.toString(), s.isFormValid)
        assertTrue(s.isFieldValid(ReservationField.ACTIVITY))
        assertNull(s.errorOf(ReservationField.ACTIVITY))
    }

    @Test
    fun `un estudiante no puede reservar mas de 2 horas`() {
        val vm = vm()
        vm.fillValid(end = "13:00")
        assertNotNull(vm.uiState.value.errors[ReservationField.END_TIME])
    }

    @Test
    fun `un estudiante no puede reservar con mas de 14 dias de anticipacion`() {
        val vm = vm()
        vm.fillValid(date = LocalDate.now().plusDays(30))
        assertNotNull(vm.uiState.value.errors[ReservationField.DATE])
    }

    @Test
    fun `mas asistentes que la capacidad es invalido`() {
        val vm = vm()
        vm.fillValid()
        vm.onEvent(ReservationFormEvent.AttendeesChanged("31"))
        assertNotNull(vm.uiState.value.errors[ReservationField.ATTENDEES])
    }

    @Test
    fun `una clase academica bloquea el horario`() {
        schedule.state.value = listOf(
            AcademicClass(5, "Matemática", "Luis", 1, "Sala 101", inThreeDays.dayOfWeek,
                LocalTime.of(10, 30), LocalTime.of(12, 0), 25)
        )
        val vm = vm()
        vm.fillValid()
        assertTrue(vm.uiState.value.errors[ReservationField.END_TIME]!!.contains("Choca con la clase"))
    }

    @Test
    fun `un feriado bloquea la fecha`() {
        holidays.result = HolidayResult.Success(listOf(Holiday(inThreeDays, "Feriado de prueba")))
        val vm = vm()
        vm.fillValid()
        assertTrue(vm.uiState.value.errors[ReservationField.DATE]!!.contains("feriado"))
    }

    @Test
    fun `si la API de feriados falla igual se puede reservar`() {
        holidays.result = HolidayResult.Error("Sin conexión")
        val vm = vm()
        vm.fillValid()
        assertTrue(vm.uiState.value.isFormValid)
    }

    @Test
    fun `alcanzar el maximo de solicitudes activas bloquea el formulario`() {
        reservations.state.value = listOf(reservation(1, 1), reservation(2, 1, ReservationStatus.APPROVED))
        val vm = vm()
        vm.fillValid()
        val s = vm.uiState.value
        assertEquals(2, s.activeRequests)
        assertNotNull(s.limitError)
        assertFalse(s.isFormValid)
    }

    @Test
    fun `el cupo se recalcula cuando cambian las reservas`() {
        val vm = vm()
        assertEquals(0, vm.uiState.value.activeRequests)
        reservations.state.value = listOf(reservation(1, 1))
        assertEquals(1, vm.uiState.value.activeRequests)
    }

    @Test
    fun `enviar invalido marca todos los campos y no envia`() {
        val vm = vm()
        vm.onEvent(ReservationFormEvent.Submit)
        assertEquals(ReservationField.entries.toSet(), vm.uiState.value.touched)
        assertNull(reservations.submitted)
    }

    @Test
    fun `enviar valido registra la solicitud`() {
        val vm = vm()
        vm.fillValid()
        vm.onEvent(ReservationFormEvent.Submit)

        val draft = reservations.submitted
        assertEquals(1, draft?.spaceId)
        assertEquals(1, draft?.requesterId)
        assertEquals("Estudio grupal", draft?.activity)
        assertEquals(10, draft?.attendees)
        assertEquals(inThreeDays, draft?.date)
        assertEquals(LocalTime.of(10, 0), draft?.startTime)
        assertTrue(vm.uiState.value.isSubmitted)
        assertFalse(vm.uiState.value.isSubmitting)
    }

    @Test
    fun `el servidor puede rechazar la solicitud`() {
        reservations.submitError = ConflictException("Ya hay una reserva en ese horario")
        val vm = vm()
        vm.fillValid()
        vm.onEvent(ReservationFormEvent.Submit)
        assertEquals("Ya hay una reserva en ese horario", vm.uiState.value.submitError)
        assertFalse(vm.uiState.value.isSubmitted)
    }

    @Test
    fun `sin sesion no se envia`() {
        session.signOut()
        val vm = vm()
        vm.fillValid()
        vm.onEvent(ReservationFormEvent.Submit)
        assertNull(reservations.submitted)
    }

    @Test
    fun `submission handled reinicia el formulario`() {
        val vm = vm()
        vm.fillValid()
        vm.onEvent(ReservationFormEvent.Submit)
        vm.onEvent(ReservationFormEvent.SubmissionHandled)
        assertFalse(vm.uiState.value.isSubmitted)
        assertEquals("", vm.uiState.value.activity)
    }

    @Test
    fun `si cambia la lista de espacios se actualiza el espacio elegido`() {
        val vm = vm()
        vm.onEvent(ReservationFormEvent.SpaceSelected(space))
        spaces.state.value = listOf(space.copy(capacity = 8))
        assertEquals(8, vm.uiState.value.space?.capacity)
    }
}
