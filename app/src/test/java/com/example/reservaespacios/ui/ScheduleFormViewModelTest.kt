package com.example.reservaespacios.ui

import com.example.reservaespacios.data.NetworkException
import com.example.reservaespacios.data.ScheduleSaveResult
import com.example.reservaespacios.model.AcademicClass
import com.example.reservaespacios.model.Space
import com.example.reservaespacios.ui.schedule.ScheduleField
import com.example.reservaespacios.ui.schedule.ScheduleFormEvent
import com.example.reservaespacios.ui.schedule.ScheduleFormViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

class ScheduleFormViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val space = Space(1, "Sala 101", 30, "S101")
    private val spaces = StubSpaceRepository(listOf(space))
    private val schedule = StubScheduleRepository()
    private fun vm() = ScheduleFormViewModel(spaces, schedule)

    private fun ScheduleFormViewModel.fillValid(start: String = "08:00", end: String = "09:30") {
        onEvent(ScheduleFormEvent.SpaceSelected(space))
        onEvent(ScheduleFormEvent.DaySelected(DayOfWeek.MONDAY))
        onEvent(ScheduleFormEvent.SubjectChanged("Programación"))
        onEvent(ScheduleFormEvent.TeacherChanged("Carla Rojas"))
        onEvent(ScheduleFormEvent.StartTimeChanged(start))
        onEvent(ScheduleFormEvent.EndTimeChanged(end))
        onEvent(ScheduleFormEvent.StudentsChanged("20"))
    }

    @Test
    fun `formulario completo es valido`() {
        val vm = vm()
        vm.fillValid()
        vm.onEvent(ScheduleFormEvent.FieldBlurred(ScheduleField.SUBJECT))
        val s = vm.uiState.value
        assertTrue(s.isFormValid)
        assertTrue(s.isFieldValid(ScheduleField.SUBJECT))
        assertNull(s.errorOf(ScheduleField.SUBJECT))
    }

    @Test
    fun `mas alumnos que la capacidad es invalido`() {
        val vm = vm()
        vm.fillValid()
        vm.onEvent(ScheduleFormEvent.StudentsChanged("31"))
        assertNotNull(vm.uiState.value.errors[ScheduleField.STUDENTS])
    }

    @Test
    fun `enviar invalido no llama al repositorio`() {
        val vm = vm()
        vm.onEvent(ScheduleFormEvent.Submit)
        assertNull(schedule.lastDraft)
        assertEquals(ScheduleField.entries.toSet(), vm.uiState.value.touched)
    }

    @Test
    fun `registrar una clase limpia el formulario y avisa`() {
        val vm = vm()
        vm.fillValid()
        vm.onEvent(ScheduleFormEvent.Submit)

        val draft = schedule.lastDraft
        assertEquals("Programación", draft?.subject)
        assertEquals(LocalTime.of(8, 0), draft?.startTime)
        assertEquals(20, draft?.students)
        assertEquals("Clase registrada. El horario quedó bloqueado.", vm.uiState.value.feedback)
        assertEquals("", vm.uiState.value.subject)
        vm.onEvent(ScheduleFormEvent.FeedbackShown)
        assertNull(vm.uiState.value.feedback)
    }

    @Test
    fun `registro fallido muestra el error y se borra al cambiar la hora`() {
        schedule.addResult = ScheduleSaveResult.Failure("Se solapa en el servidor")
        val vm = vm()
        vm.fillValid()
        vm.onEvent(ScheduleFormEvent.Submit)
        assertEquals("Se solapa en el servidor", vm.uiState.value.submitError)
        assertFalse(vm.uiState.value.isSubmitting)
        vm.onEvent(ScheduleFormEvent.StartTimeChanged("08:30"))
        assertNull(vm.uiState.value.submitError)
    }

    @Test
    fun `detecta solapamiento con una clase existente`() {
        schedule.state.value = listOf(
            AcademicClass(7, "Bases de datos", "Pedro", 1, "Sala 101", DayOfWeek.MONDAY,
                LocalTime.of(9, 0), LocalTime.of(10, 30), 20)
        )
        val vm = vm()
        vm.fillValid("08:30", "09:30")
        assertNotNull(vm.uiState.value.errors[ScheduleField.END_TIME])
    }

    @Test
    fun `eliminar una clase avisa`() {
        val vm = vm()
        vm.onEvent(ScheduleFormEvent.RemoveClass(7))
        assertEquals(7, schedule.removedId)
        assertEquals("Clase eliminada. El horario volvió a estar disponible.", vm.uiState.value.feedback)
    }

    @Test
    fun `eliminar una clase sin conexion muestra el error`() {
        schedule.removeError = NetworkException()
        val vm = vm()
        vm.onEvent(ScheduleFormEvent.RemoveClass(7))
        assertEquals(NetworkException().userMessage, vm.uiState.value.feedback)
    }

    @Test
    fun `si cambia la lista de espacios se actualiza el seleccionado`() {
        val vm = vm()
        vm.onEvent(ScheduleFormEvent.SpaceSelected(space))
        spaces.state.value = listOf(space.copy(capacity = 50))
        assertEquals(50, vm.uiState.value.space?.capacity)
    }
}
