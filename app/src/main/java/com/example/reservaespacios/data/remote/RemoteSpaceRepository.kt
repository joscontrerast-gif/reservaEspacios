package com.example.reservaespacios.data.remote

import com.example.reservaespacios.data.AppException
import com.example.reservaespacios.data.LocalCache
import com.example.reservaespacios.data.NotFoundException
import com.example.reservaespacios.data.SpaceDeleteResult
import com.example.reservaespacios.data.SpaceRepository
import com.example.reservaespacios.data.SpaceSaveResult
import com.example.reservaespacios.model.Equipment
import com.example.reservaespacios.model.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Espacios en spaces-service (fuente de verdad) con una copia en SQLite.
 * Al abrirse muestra lo último guardado y enseguida lo actualiza desde el servidor.
 */
class RemoteSpaceRepository(
    private val api: SpacesApiService,
    private val cache: LocalCache<Space>,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : RemoteRepository(), SpaceRepository {

    private val _spaces = MutableStateFlow<List<Space>>(emptyList())
    override val spaces: StateFlow<List<Space>> = _spaces.asStateFlow()
    private val refreshLock = Mutex()

    init {
        scope.launch {
            _spaces.value = cache.loadCached()
            refresh()
        }
    }

    override suspend fun refresh() {
        refreshLock.withLock {
            try {
                val fresh = parse { call { api.getSpaces() }.map { it.toDomain() } }
                cache.saveCache(fresh)
                _spaces.value = fresh
            } catch (e: AppException) {
                // Sin conexión o servidor caído: se mantienen los últimos datos guardados.
            }
        }
    }

    override suspend fun addSpace(
        code: String,
        name: String,
        capacity: Int,
        location: String,
        equipment: List<Equipment>,
        photoPath: String?
    ): SpaceSaveResult =
        try {
            val created = parse {
                call { api.createSpace(spaceToDto(code, name, capacity, location, equipment, photoPath)) }.toDomain()
            }
            refresh()
            SpaceSaveResult.Success(_spaces.value.firstOrNull { it.id == created.id } ?: created)
        } catch (e: AppException) {
            SpaceSaveResult.Failure(e.userMessage)
        }

    override suspend fun updateSpace(
        id: Int,
        code: String,
        name: String,
        capacity: Int,
        location: String,
        equipment: List<Equipment>,
        photoPath: String?
    ): SpaceSaveResult =
        try {
            val updated = parse {
                call { api.updateSpace(id, spaceToDto(code, name, capacity, location, equipment, photoPath)) }.toDomain()
            }
            refresh()
            SpaceSaveResult.Success(_spaces.value.firstOrNull { it.id == updated.id } ?: updated)
        } catch (e: AppException) {
            SpaceSaveResult.Failure(e.userMessage)
        }

    override suspend fun deleteSpace(id: Int): SpaceDeleteResult =
        try {
            callNoBody { api.deleteSpace(id) }
            refresh()
            SpaceDeleteResult.Success
        } catch (e: NotFoundException) {
            refresh() // ya lo habían eliminado en otro dispositivo
            SpaceDeleteResult.Success
        } catch (e: AppException) {
            SpaceDeleteResult.Failure(e.userMessage)
        }
}
