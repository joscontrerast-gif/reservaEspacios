package com.example.reservaespacios.ui

import com.example.reservaespacios.data.HolidayResult
import com.example.reservaespacios.model.Holiday
import com.example.reservaespacios.ui.holidays.HolidaysEvent
import com.example.reservaespacios.ui.holidays.HolidaysViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class HolidaysViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val h1 = Holiday(LocalDate.of(2030, 1, 1), "Año Nuevo")
    private val h2 = Holiday(LocalDate.of(2030, 5, 1), "Día del Trabajo")

    @Test
    fun `carga los feriados al iniciar`() {
        val repo = StubHolidayRepository(HolidayResult.Success(listOf(h1, h2)))
        val s = HolidaysViewModel(repo).uiState.value
        assertEquals(h1, s.nextHoliday)
        assertEquals(listOf(h2), s.otherHolidays)
        assertFalse(s.isLoading)
        assertNull(s.error)
    }

    @Test
    fun `un error de la API se muestra`() {
        val repo = StubHolidayRepository(HolidayResult.Error("Sin conexión"))
        val s = HolidaysViewModel(repo).uiState.value
        assertEquals("Sin conexión", s.error)
        assertFalse(s.isLoading)
    }

    @Test
    fun `reintentar vuelve a consultar y limpia el error`() {
        val repo = StubHolidayRepository(HolidayResult.Error("Sin conexión"))
        val vm = HolidaysViewModel(repo)
        repo.result = HolidayResult.Success(listOf(h1))
        vm.onEvent(HolidaysEvent.Retry)
        assertEquals(2, repo.calls)
        assertNull(vm.uiState.value.error)
        assertEquals(listOf(h1), vm.uiState.value.holidays)
    }
}
