package com.example.reservaespacios.data.remote

import com.example.reservaespacios.data.AppException
import com.example.reservaespacios.data.ClassDraft
import com.example.reservaespacios.data.LocalCache
import com.example.reservaespacios.data.NotFoundException
import com.example.reservaespacios.data.ScheduleRepository
import com.example.reservaespacios.data.ScheduleSaveResult
import com.example.reservaespacios.model.AcademicClass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Planificación académica en spaces-service (fuente de verdad) con una copia en SQLite. */
class RemoteScheduleRepository(
    private val api: SpacesApiService,
    private val cache: LocalCache<AcademicClass>,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : RemoteRepository(), ScheduleRepository {

    private val _classes = MutableStateFlow<List<AcademicClass>>(emptyList())
    override val classes: StateFlow<List<AcademicClass>> = _classes.asStateFlow()
    private val refreshLock = Mutex()

    init {
        scope.launch {
            _classes.value = cache.loadCached()
            refresh()
        }
    }

    override suspend fun refresh() {
        refreshLock.withLock {
            try {
                val fresh = parse { call { api.getSchedules() }.map { it.toDomain() } }
                cache.saveCache(fresh)
                _classes.value = fresh
            } catch (e: AppException) {
                // Sin conexión o servidor caído: se mantienen los últimos datos guardados.
            }
        }
    }

    /** El servidor valida el solapamiento y responde 409 con el mensaje que se muestra al administrador. */
    override suspend fun addClass(draft: ClassDraft): ScheduleSaveResult =
        try {
            val created = parse { call { api.createSchedule(draft.toDto()) }.toDomain() }
            refresh()
            ScheduleSaveResult.Success(created)
        } catch (e: AppException) {
            ScheduleSaveResult.Failure(e.userMessage)
        }

    override suspend fun removeClass(id: Int) {
        try {
            callNoBody { api.deleteSchedule(id) }
        } catch (e: NotFoundException) {
            // ya no existía: basta con actualizar la lista
        }
        refresh()
    }
}
