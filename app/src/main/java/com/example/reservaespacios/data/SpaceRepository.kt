package com.example.reservaespacios.data

import com.example.reservaespacios.model.Equipment
import com.example.reservaespacios.model.Space
import kotlinx.coroutines.flow.StateFlow

sealed interface SpaceSaveResult {
    data class Success(val space: Space) : SpaceSaveResult
    data class Failure(val message: String) : SpaceSaveResult
}

sealed interface SpaceDeleteResult {
    data object Success : SpaceDeleteResult
    data class Failure(val message: String) : SpaceDeleteResult
}

/** Contrato para los espacios. Implementaciones: RemoteSpaceRepository (app real) y FakeSpaceRepository (pruebas). */
interface SpaceRepository {
    /** Lista observable: cualquier pantalla que la lea se actualiza sola cuando cambia. */
    val spaces: StateFlow<List<Space>>

    /** Vuelve a pedir los datos al servidor. Las implementaciones locales no necesitan hacer nada. */
    suspend fun refresh() {}

    suspend fun addSpace(
        code: String,
        name: String,
        capacity: Int,
        location: String,
        equipment: List<Equipment>,
        photoPath: String? = null
    ): SpaceSaveResult

    suspend fun updateSpace(
        id: Int,
        code: String,
        name: String,
        capacity: Int,
        location: String,
        equipment: List<Equipment>,
        photoPath: String? = null
    ): SpaceSaveResult = SpaceSaveResult.Failure("Editar espacios no está disponible")

    suspend fun deleteSpace(id: Int): SpaceDeleteResult =
        SpaceDeleteResult.Failure("Eliminar espacios no está disponible")
}