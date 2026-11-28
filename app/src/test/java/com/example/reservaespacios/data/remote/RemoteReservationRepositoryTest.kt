package com.example.reservaespacios.data.remote

import com.example.reservaespacios.data.ForbiddenException
import com.example.reservaespacios.data.NetworkException
import com.example.reservaespacios.data.ReservationActionResult
import com.example.reservaespacios.data.ReservationDraft
import com.example.reservaespacios.model.Reservation
import com.example.reservaespacios.model.ReservationStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import retrofit2.Response
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime

class RemoteReservationRepositoryTest {

    private class FakeReservationsApi : ReservationsApiService {
        val server = mutableListOf<ReservationDto>()
        var offline = false
        var createError: Response<ReservationDto>? = null
        var approveError: Response<MessageResponse>? = null
        var lastRejectReason: String? = null

        private fun checkOnline() {
            if (offline) throw IOException("sin red")
        }

        private fun setStatus(id: Int, status: String, reason: String? = null) {
            val index = server.indexOfFirst { it.id == id }
            if (index >= 0) server[index] = server[index].copy(status = status, rejectionReason = reason)
        }

        override suspend fun getReservations(): Response<List<ReservationDto>> {
            checkOnline()
            return Response.success(server.toList())
        }

        override suspend fun createReservation(reservation: ReservationDto): Response<ReservationDto> {
            checkOnline()
            createError?.let { return it }
            val saved = reservation.copy(id = 10 + server.size)
            server += saved
            return Response.success(201, saved)
        }

        override suspend fun approveReservation(id: Int): Response<MessageResponse> {
            checkOnline()
            approveError?.let { return it }
            setStatus(id, "APPROVED")
            return Response.success(MessageResponse("Reserva aprobada"))
        }

        override suspend fun rejectReservation(id: Int, request: RejectRequest): Response<MessageResponse> {
            checkOnline()
            lastRejectReason = request.reason
            setStatus(id, "REJECTED", request.reason)
            return Response.success(MessageResponse("Reserva rechazada"))
        }

        override suspend fun cancelReservation(id: Int): Response<MessageResponse> {
            checkOnline()
            setStatus(id, "CANCELLED")
            return Response.success(MessageResponse("Reserva cancelada"))
        }

        override suspend fun getReservation(id: Int): Response<ReservationDto> = throw NotImplementedError()
        override suspend fun updateReservation(id: Int, reservation: ReservationDto): Response<ReservationDto> = throw NotImplementedError()
        override suspend fun deleteReservation(id: Int): Response<Unit> = throw NotImplementedError()
    }

    private fun dto(id: Int, status: String = "PENDING") = ReservationDto(
        id = id, spaceId = 1, spaceName = "Teatro", requesterId = 2, requesterName = "Docente",
        activity = "Ensayo de obra", attendees = 30, date = "2026-12-01",
        startTime = "10:00", endTime = "12:00", status = status
    )

    private val draft = ReservationDraft(
        spaceId = 1, spaceName = "Teatro", requesterId = 3, requesterName = "Estudiante",
        activity = "Estudio grupal", attendees = 5, date = LocalDate.of(2026, 12, 2),
        startTime = LocalTime.of(9, 0), endTime = LocalTime.of(10, 0)
    )

    @Test fun loads_reservations_from_the_server_and_caches_them() {
        val api = FakeReservationsApi().apply { server += dto(1) }
        val store = MemoryReservationStore()
        val repo = RemoteReservationRepository(api, store, immediateScope())

        assertEquals(ReservationStatus.PENDING, repo.reservations.value.single().status)
        assertEquals(1, store.items.size)
    }

    @Test fun without_connection_it_shows_the_cached_reservations() {
        val cached = Reservation(
            1, 1, "Teatro", 2, "Docente", "Ensayo", 30,
            LocalDate.of(2026, 12, 1), LocalTime.of(10, 0), LocalTime.of(12, 0)
        )
        val api = FakeReservationsApi().apply { offline = true }
        val repo = RemoteReservationRepository(api, MemoryReservationStore(items = listOf(cached)), immediateScope())

        assertEquals(listOf(cached), repo.reservations.value)
    }

    @Test fun submit_sends_the_request_and_returns_the_created_reservation() = runBlocking {
        val api = FakeReservationsApi()
        val repo = RemoteReservationRepository(api, MemoryReservationStore(), immediateScope())

        val created = repo.submit(draft)

        assertEquals("Estudio grupal", created.activity)
        assertEquals("2026-12-02", api.server.single().date)
        assertEquals(1, repo.reservations.value.size) // la lista se actualizó
    }

    @Test fun submit_throws_the_server_rule_when_the_profile_limit_is_exceeded() = runBlocking {
        val api = FakeReservationsApi().apply {
            createError = httpError(403, "Ya tienes 2 solicitudes activas (máximo para Estudiante: 2)")
        }
        val repo = RemoteReservationRepository(api, MemoryReservationStore(), immediateScope())

        val error = try {
            repo.submit(draft)
            null
        } catch (e: ForbiddenException) {
            e
        }

        assertNotNull(error)
        assertEquals("Ya tienes 2 solicitudes activas (máximo para Estudiante: 2)", error!!.userMessage)
    }

    @Test fun submit_throws_NetworkException_without_connection() = runBlocking {
        val api = FakeReservationsApi().apply { offline = true }
        val repo = RemoteReservationRepository(api, MemoryReservationStore(), immediateScope())

        val error = try {
            repo.submit(draft)
            null
        } catch (e: NetworkException) {
            e
        }

        assertNotNull(error)
    }

    @Test fun approving_updates_the_status_in_the_list() = runBlocking {
        val api = FakeReservationsApi().apply { server += dto(1) }
        val repo = RemoteReservationRepository(api, MemoryReservationStore(), immediateScope())

        assertEquals(ReservationActionResult.Success, repo.approve(1))
        assertEquals(ReservationStatus.APPROVED, repo.reservations.value.single().status)
    }

    @Test fun approving_with_a_clash_returns_the_server_message() = runBlocking {
        val api = FakeReservationsApi().apply {
            server += dto(1)
            approveError = httpError(409, "No se puede aprobar: choca con la clase Diseño Gráfico I")
        }
        val repo = RemoteReservationRepository(api, MemoryReservationStore(), immediateScope())

        val result = repo.approve(1)

        assertEquals(ReservationActionResult.Failure("No se puede aprobar: choca con la clase Diseño Gráfico I"), result)
        assertEquals(ReservationStatus.PENDING, repo.reservations.value.single().status)
    }

    @Test fun rejecting_sends_the_trimmed_reason() = runBlocking {
        val api = FakeReservationsApi().apply { server += dto(1) }
        val repo = RemoteReservationRepository(api, MemoryReservationStore(), immediateScope())

        repo.reject(1, "  No hay personal disponible  ")

        assertEquals("No hay personal disponible", api.lastRejectReason)
        assertEquals("No hay personal disponible", repo.reservations.value.single().rejectionReason)
    }

    @Test fun cancelling_without_connection_fails_with_a_message() = runBlocking {
        val api = FakeReservationsApi().apply { server += dto(1) }
        val repo = RemoteReservationRepository(api, MemoryReservationStore(), immediateScope())
        api.offline = true

        val result = repo.cancel(1)

        assertEquals(ReservationActionResult.Failure(NetworkException().userMessage), result)
    }

    @Test fun notification_state_lives_only_in_the_local_store() = runBlocking {
        val approved = Reservation(
            5, 1, "Teatro", 2, "Docente", "Ensayo", 30,
            LocalDate.of(2026, 12, 1), LocalTime.of(10, 0), LocalTime.of(12, 0), ReservationStatus.APPROVED
        )
        val store = MemoryReservationStore(pending = 3, unnotified = listOf(approved))
        val repo = RemoteReservationRepository(FakeReservationsApi(), store, immediateScope())

        assertEquals(3, repo.pendingCount())
        assertEquals(listOf(approved), repo.unnotifiedFor(2))
        repo.markNotified(listOf(5))
        assertEquals(listOf(5), store.markedNotified)
    }
}
