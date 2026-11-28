package com.example.reservaespacios.ui

import com.example.reservaespacios.data.SpaceDeleteResult
import com.example.reservaespacios.data.SpaceSaveResult
import com.example.reservaespacios.model.Equipment
import com.example.reservaespacios.model.EquipmentStatus
import com.example.reservaespacios.model.Space
import com.example.reservaespacios.ui.spaces.SpaceField
import com.example.reservaespacios.ui.spaces.SpaceFormEvent
import com.example.reservaespacios.ui.spaces.SpaceFormViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SpaceFormViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val existing = Space(1, "Sala 101", 30, "S101", "Piso 1", listOf(Equipment("Proyector", EquipmentStatus.AVAILABLE)), null)
    private val repo = StubSpaceRepository(listOf(existing))
    private fun vm() = SpaceFormViewModel(repo)

    private fun SpaceFormViewModel.fillValid(code: String = "LAB-2") {
        onEvent(SpaceFormEvent.CodeChanged(code))
        onEvent(SpaceFormEvent.NameChanged("Laboratorio 2"))
        onEvent(SpaceFormEvent.CapacityChanged("25"))
        onEvent(SpaceFormEvent.LocationChanged("Piso 2"))
    }

    @Test
    fun `lista los espacios registrados`() {
        assertEquals(listOf(existing), vm().uiState.value.registeredSpaces)
    }

    @Test
    fun `codigo duplicado es invalido`() {
        val vm = vm()
        vm.onEvent(SpaceFormEvent.CodeChanged("s101"))
        assertNotNull(vm.uiState.value.errors[SpaceField.CODE])
    }

    @Test
    fun `eventos de campos y blur`() {
        val vm = vm()
        vm.fillValid()
        vm.onEvent(SpaceFormEvent.FieldBlurred(SpaceField.NAME))
        val s = vm.uiState.value
        assertTrue(s.isFormValid)
        assertTrue(s.isFieldValid(SpaceField.NAME))
        assertNull(s.errorOf(SpaceField.NAME))
    }

    @Test
    fun `agregar y quitar equipamiento`() {
        val vm = vm()
        vm.onEvent(SpaceFormEvent.EquipmentNameChanged("Pizarra"))
        vm.onEvent(SpaceFormEvent.EquipmentStatusSelected(EquipmentStatus.MAINTENANCE))
        vm.onEvent(SpaceFormEvent.AddEquipment)
        assertEquals(listOf(Equipment("Pizarra", EquipmentStatus.MAINTENANCE)), vm.uiState.value.equipment)
        assertEquals("", vm.uiState.value.equipmentName)

        vm.onEvent(SpaceFormEvent.RemoveEquipment(0))
        assertTrue(vm.uiState.value.equipment.isEmpty())
    }

    @Test
    fun `equipamiento invalido o repetido muestra error`() {
        val vm = vm()
        vm.onEvent(SpaceFormEvent.AddEquipment)
        assertNotNull(vm.uiState.value.equipmentError)
        vm.onEvent(SpaceFormEvent.EquipmentNameChanged("Pizarra"))
        assertNull(vm.uiState.value.equipmentError)
        vm.onEvent(SpaceFormEvent.AddEquipment)
        vm.onEvent(SpaceFormEvent.EquipmentNameChanged("pizarra"))
        vm.onEvent(SpaceFormEvent.AddEquipment)
        assertNotNull(vm.uiState.value.equipmentError)
        assertEquals(1, vm.uiState.value.equipment.size)
    }

    @Test
    fun `foto tomada reemplazada y quitada`() {
        val vm = vm()
        vm.onEvent(SpaceFormEvent.PhotoTaken("/tmp/inexistente-1.jpg"))
        assertEquals("/tmp/inexistente-1.jpg", vm.uiState.value.photoPath)
        vm.onEvent(SpaceFormEvent.PhotoTaken("/tmp/inexistente-2.jpg"))
        assertEquals("/tmp/inexistente-2.jpg", vm.uiState.value.photoPath)
        vm.onEvent(SpaceFormEvent.PhotoRemoved)
        assertNull(vm.uiState.value.photoPath)
    }

    @Test
    fun `enviar invalido no llama al repositorio`() {
        val vm = vm()
        vm.onEvent(SpaceFormEvent.Submit)
        assertNull(repo.added)
        assertEquals(SpaceField.entries.toSet(), vm.uiState.value.touched)
    }

    @Test
    fun `registrar un espacio nuevo`() {
        val vm = vm()
        vm.fillValid()
        vm.onEvent(SpaceFormEvent.Submit)

        assertEquals(listOf<Any?>("LAB-2", "Laboratorio 2", 25, "Piso 2", emptyList<Equipment>(), null), repo.added)
        val s = vm.uiState.value
        assertTrue(s.isSubmitted)
        assertEquals("Espacio registrado correctamente.", s.submittedMessage)
        assertEquals("", s.name)
        vm.onEvent(SpaceFormEvent.SubmissionHandled)
        assertFalse(vm.uiState.value.isSubmitted)
    }

    @Test
    fun `registro fallido muestra el error y se limpia al editar el codigo`() {
        repo.saveResult = SpaceSaveResult.Failure("Código repetido en el servidor")
        val vm = vm()
        vm.fillValid()
        vm.onEvent(SpaceFormEvent.Submit)
        assertEquals("Código repetido en el servidor", vm.uiState.value.submitError)
        assertFalse(vm.uiState.value.isSubmitting)
        vm.onEvent(SpaceFormEvent.CodeChanged("LAB-3"))
        assertNull(vm.uiState.value.submitError)
    }

    @Test
    fun `editar un espacio carga sus datos y guarda con updateSpace`() {
        val vm = vm()
        vm.onEvent(SpaceFormEvent.EditSpace(existing))
        assertEquals(1, vm.uiState.value.editingId)
        assertEquals("30", vm.uiState.value.capacity)
        assertTrue(vm.uiState.value.isFormValid) // su propio código no cuenta como duplicado

        vm.onEvent(SpaceFormEvent.NameChanged("Sala 101 renovada"))
        vm.onEvent(SpaceFormEvent.Submit)

        assertEquals(1, repo.updated?.get(0))
        assertEquals("Sala 101 renovada", repo.updated?.get(2))
        assertEquals("Espacio actualizado correctamente.", vm.uiState.value.submittedMessage)
        assertNull(vm.uiState.value.editingId)
    }

    @Test
    fun `editar con otra foto descarta la anterior`() {
        val withPhoto = existing.copy(photoPath = "/tmp/inexistente-viejo.jpg")
        val vm = vm()
        vm.onEvent(SpaceFormEvent.EditSpace(withPhoto))
        vm.onEvent(SpaceFormEvent.PhotoTaken("/tmp/inexistente-nuevo.jpg"))
        vm.onEvent(SpaceFormEvent.Submit)
        assertEquals("/tmp/inexistente-nuevo.jpg", repo.updated?.get(6))
        assertTrue(vm.uiState.value.isSubmitted)
    }

    @Test
    fun `cancelar la edicion vuelve al formulario vacio`() {
        val vm = vm()
        vm.onEvent(SpaceFormEvent.EditSpace(existing))
        vm.onEvent(SpaceFormEvent.CancelEdit)
        assertNull(vm.uiState.value.editingId)
        assertEquals("", vm.uiState.value.name)
    }

    @Test
    fun `eliminar un espacio pide confirmacion y luego lo elimina`() {
        val vm = vm()
        vm.onEvent(SpaceFormEvent.AskDelete(existing))
        assertEquals(existing, vm.uiState.value.deleting)
        vm.onEvent(SpaceFormEvent.ConfirmDelete)
        assertEquals(1, repo.deletedId)
        assertEquals("Espacio eliminado.", vm.uiState.value.feedback)
        assertNull(vm.uiState.value.deleting)
        vm.onEvent(SpaceFormEvent.FeedbackShown)
        assertNull(vm.uiState.value.feedback)
    }

    @Test
    fun `eliminar el espacio que se edita limpia el formulario`() {
        val vm = vm()
        vm.onEvent(SpaceFormEvent.EditSpace(existing))
        vm.onEvent(SpaceFormEvent.AskDelete(existing))
        vm.onEvent(SpaceFormEvent.ConfirmDelete)
        assertNull(vm.uiState.value.editingId)
    }

    @Test
    fun `eliminacion fallida muestra el motivo`() {
        repo.deleteResult = SpaceDeleteResult.Failure("Tiene reservas vigentes")
        val vm = vm()
        vm.onEvent(SpaceFormEvent.AskDelete(existing))
        vm.onEvent(SpaceFormEvent.ConfirmDelete)
        assertEquals("Tiene reservas vigentes", vm.uiState.value.feedback)
    }

    @Test
    fun `descartar la eliminacion y confirmar sin seleccion`() {
        val vm = vm()
        vm.onEvent(SpaceFormEvent.ConfirmDelete)
        assertNull(repo.deletedId)
        vm.onEvent(SpaceFormEvent.AskDelete(existing))
        vm.onEvent(SpaceFormEvent.DismissDelete)
        assertNull(vm.uiState.value.deleting)
    }
}
