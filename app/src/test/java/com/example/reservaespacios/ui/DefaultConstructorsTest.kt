package com.example.reservaespacios.ui

import com.example.reservaespacios.AppContainer
import com.example.reservaespacios.data.SessionStore
import com.example.reservaespacios.ui.agenda.AgendaViewModel
import com.example.reservaespacios.ui.auth.RegisterViewModel
import com.example.reservaespacios.ui.holidays.HolidaysViewModel
import com.example.reservaespacios.ui.myreservations.MyReservationsViewModel
import com.example.reservaespacios.ui.profile.ProfileViewModel
import com.example.reservaespacios.ui.review.ReviewViewModel
import com.example.reservaespacios.ui.schedule.ScheduleFormViewModel
import com.example.reservaespacios.ui.spaces.SpaceFormViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Las pantallas crean los ViewModels sin argumentos (viewModel()), y esos argumentos por defecto salen de
 * [AppContainer]. Aquí se le inyectan repositorios de prueba para ejercitar ese camino, igual que en la app real.
 */
class DefaultConstructorsTest {
    @get:Rule val main = MainDispatcherRule()

    private val session = SessionStore().apply { signIn(testUser(1)) }
    private val reservations = StubReservationRepository(listOf(reservation(1, 1)))

    private fun inject(field: String, value: Any) {
        AppContainer::class.java.getDeclaredField(field).apply { isAccessible = true }.set(null, value)
    }

    /** Igual que viewModel() de Compose: crea el ViewModel por reflexión, con su constructor sin argumentos. */
    private inline fun <reified T : Any> create(): T = T::class.java.getDeclaredConstructor().newInstance()

    @Before
    fun setUp() {
        inject("authRepository", StubAuthRepository())
        inject("sessionStore", session)
        inject("spaceRepository", StubSpaceRepository())
        inject("scheduleRepository", StubScheduleRepository())
        inject("reservationRepository", reservations)
    }

    @Test
    fun `SessionViewModel con dependencias por defecto`() {
        assertEquals(1, create<SessionViewModel>().currentUser.value?.id)
    }

    @Test
    fun `AgendaViewModel y ReviewViewModel con dependencias por defecto`() {
        assertNotNull(create<AgendaViewModel>().uiState.value)
        assertEquals(1, create<ReviewViewModel>().uiState.value.reservations.size)
    }

    @Test
    fun `MyReservationsViewModel con dependencias por defecto`() {
        assertEquals(1, create<MyReservationsViewModel>().uiState.value.reservations.size)
    }

    @Test
    fun `ProfileViewModel y RegisterViewModel con dependencias por defecto`() {
        assertEquals("Ana Pérez", create<ProfileViewModel>().uiState.value.name)
        assertNotNull(create<RegisterViewModel>().uiState.value)
    }

    @Test
    fun `SpaceForm y ScheduleForm con dependencias por defecto`() {
        assertNotNull(create<SpaceFormViewModel>().uiState.value)
        assertNotNull(create<ScheduleFormViewModel>().uiState.value)
    }

    @Test
    fun `HolidaysViewModel con dependencias por defecto no se cae sin red`() {
        // Usa la API real de feriados: con o sin internet debe terminar con un estado válido.
        assertNotNull(create<HolidaysViewModel>().uiState.value)
    }
}
