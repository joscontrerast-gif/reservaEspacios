package com.example.reservaespacios.data.remote

import com.example.reservaespacios.data.AppException
import com.example.reservaespacios.data.ReservationActionResult
import com.example.reservaespacios.data.ReservationDraft
import com.example.reservaespacios.data.ReservationLocalStore
import com.example.reservaespacios.data.ReservationRepository
import com.example.reservaespacios.model.Reservation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Response

/**
 * Reservas en reservations-service (fuente de verdad) con una copia en SQLite ([local]).
 *
 * Las reglas (prioridad académica, choques al aprobar, límites por perfil) las decide el servidor y
 * la app muestra su mensaje. Lo único que se guarda solo en el teléfono es si el solicitante ya fue
 * notificado del cambio de estado, por eso esas consultas se delegan a [local].
 */
class RemoteReservationRepository(
    private val api: ReservationsApiService,
    private val local: ReservationLocalStore,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : RemoteRepository(), ReservationRepository {

    private val _reservations = MutableStateFlow<List<Reservation>>(emptyList())
    override val reservations: StateFlow<List<Reservation>> = _reservations.asStateFlow()
    private val refreshLock = Mutex()

    init {
        scope.launch {
            _reservations.value = local.loadCached()
            refresh()
        }
    }

    override suspend fun refresh() {
        refreshLock.withLock {
            try {
                val fresh = parse { call { api.getReservations() }.map { it.toDomain() } }
                local.saveCache(fresh)
                _reservations.value = fresh
            } catch (e: AppException) {
                // Sin conexión o servidor caído: se mantienen los últimos datos guardados.
            }
        }
    }

    /** Lanza [AppException] (con el mensaje del servidor) si no se pudo registrar. */
    override suspend fun submit(draft: ReservationDraft): Reservation {
        val created = parse { call { api.createReservation(draft.toDto()) }.toDomain() }
        refresh()
        return created
    }

    override suspend fun approve(id: Int): ReservationActionResult = action { api.approveReservation(id) }

    override suspend fun reject(id: Int, reason: String): ReservationActionResult =
        action { api.rejectReservation(id, RejectRequest(reason.trim())) }

    override suspend fun cancel(id: Int): ReservationActionResult = action { api.cancelReservation(id) }

    override suspend fun unnotifiedFor(userId: Int): List<Reservation> = local.unnotifiedFor(userId)

    override suspend fun markNotified(ids: List<Int>) = local.markNotified(ids)

    override suspend fun pendingCount(): Int = local.pendingCount()

    private suspend fun action(request: suspend () -> Response<MessageResponse>): ReservationActionResult =
        try {
            call(request)
            refresh()
            ReservationActionResult.Success
        } catch (e: AppException) {
            refresh() // por si el estado cambió desde otro dispositivo
            ReservationActionResult.Failure(e.userMessage)
        }
}
