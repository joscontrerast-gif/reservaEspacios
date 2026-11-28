package com.example.reservaespacios.data.remote

import com.example.reservaespacios.data.SpaceDeleteResult
import com.example.reservaespacios.data.SpaceSaveResult
import com.example.reservaespacios.data.NetworkException
import com.example.reservaespacios.model.Equipment
import com.example.reservaespacios.model.EquipmentStatus
import com.example.reservaespacios.model.Space
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class RemoteSpaceRepositoryTest {

    /** Servidor falso: una lista en memoria con el comportamiento básico del spaces-service. */
    private class FakeSpacesApi : SpacesApiService {
        val server = mutableListOf<SpaceDto>()
        var offline = false
        var createError: Response<SpaceDto>? = null
        var deleteResponse: Response<Unit>? = null

        private fun checkOnline() {
            if (offline) throw IOException("sin red")
        }

        override suspend fun getSpaces(): Response<List<SpaceDto>> {
            checkOnline()
            return Response.success(server.toList())
        }

        override suspend fun createSpace(space: SpaceDto): Response<SpaceDto> {
            checkOnline()
            createError?.let { return it }
            val saved = space.copy(id = 7)
            server += saved
            return Response.success(201, saved)
        }

        override suspend fun updateSpace(id: Int, space: SpaceDto): Response<SpaceDto> {
            checkOnline()
            val saved = space.copy(id = id)
            val index = server.indexOfFirst { it.id == id }
            if (index >= 0) server[index] = saved
            return Response.success(saved)
        }

        override suspend fun deleteSpace(id: Int): Response<Unit> {
            checkOnline()
            deleteResponse?.let { return it }
            server.removeAll { it.id == id }
            return Response.success(204, Unit)
        }

        override suspend fun getSpace(id: Int): Response<SpaceDto> = throw NotImplementedError()
        override suspend fun getSchedules(): Response<List<AcademicClassDto>> = throw NotImplementedError()
        override suspend fun createSchedule(schedule: AcademicClassDto): Response<AcademicClassDto> = throw NotImplementedError()
        override suspend fun updateSchedule(id: Int, schedule: AcademicClassDto): Response<AcademicClassDto> = throw NotImplementedError()
        override suspend fun deleteSchedule(id: Int): Response<Unit> = throw NotImplementedError()
    }

    private val teatro = SpaceDto(id = 1, code = "TEA-01", name = "Teatro", capacity = 120)
    private val equipment = listOf(Equipment("Proyector", EquipmentStatus.AVAILABLE))

    @Test fun starts_with_the_server_data_and_saves_it_in_the_cache() {
        val api = FakeSpacesApi().apply { server += teatro }
        val cache = MemoryCache<Space>()
        val repo = RemoteSpaceRepository(api, cache, immediateScope())

        assertEquals(listOf("Teatro"), repo.spaces.value.map { it.name })
        assertEquals(listOf("Teatro"), cache.items.map { it.name })
    }

    @Test fun without_connection_it_keeps_showing_the_cached_data() {
        val api = FakeSpacesApi().apply { offline = true }
        val cache = MemoryCache(listOf(Space(1, "Teatro", 120, "TEA-01")))
        val repo = RemoteSpaceRepository(api, cache, immediateScope())

        assertEquals(listOf("Teatro"), repo.spaces.value.map { it.name })
    }

    @Test fun a_failed_refresh_does_not_wipe_the_cache() = runBlocking {
        val api = FakeSpacesApi().apply { server += teatro }
        val cache = MemoryCache<Space>()
        val repo = RemoteSpaceRepository(api, cache, immediateScope())

        api.offline = true
        repo.refresh()

        assertEquals(1, repo.spaces.value.size)
        assertEquals(1, cache.items.size)
    }

    @Test fun adding_a_space_normalizes_the_code_and_refreshes_the_list() = runBlocking {
        val api = FakeSpacesApi()
        val cache = MemoryCache<Space>()
        val repo = RemoteSpaceRepository(api, cache, immediateScope())

        val result = repo.addSpace(" lab-01 ", " Laboratorio ", 20, " Piso 3 ", equipment, null)

        assertTrue(result is SpaceSaveResult.Success)
        assertEquals("LAB-01", api.server.single().code)
        assertEquals("Laboratorio", repo.spaces.value.single().name)
        assertEquals(7, cache.items.single().id)
    }

    @Test fun server_conflict_is_returned_with_its_own_message() = runBlocking {
        val api = FakeSpacesApi().apply { createError = httpError(409, "Ya existe un espacio con ese código") }
        val repo = RemoteSpaceRepository(api, MemoryCache(), immediateScope())

        val result = repo.addSpace("TEA-01", "Teatro", 10, "", emptyList(), null)

        assertEquals(SpaceSaveResult.Failure("Ya existe un espacio con ese código"), result)
        assertTrue(repo.spaces.value.isEmpty())
    }

    @Test fun adding_without_connection_explains_it() = runBlocking {
        val api = FakeSpacesApi().apply { offline = true }
        val repo = RemoteSpaceRepository(api, MemoryCache(), immediateScope())

        val result = repo.addSpace("LAB-01", "Laboratorio", 20, "", emptyList(), null)

        assertEquals(SpaceSaveResult.Failure(NetworkException().userMessage), result)
    }

    @Test fun updating_a_space_replaces_its_data() = runBlocking {
        val api = FakeSpacesApi().apply { server += teatro }
        val repo = RemoteSpaceRepository(api, MemoryCache(), immediateScope())

        val result = repo.updateSpace(1, "TEA-01", "Teatro Mayor", 150, "Edificio B", equipment, null)

        assertTrue(result is SpaceSaveResult.Success)
        assertEquals("Teatro Mayor", repo.spaces.value.single().name)
        assertEquals(150, repo.spaces.value.single().capacity)
    }

    @Test fun deleting_a_space_removes_it() = runBlocking {
        val api = FakeSpacesApi().apply { server += teatro }
        val repo = RemoteSpaceRepository(api, MemoryCache(), immediateScope())

        assertEquals(SpaceDeleteResult.Success, repo.deleteSpace(1))
        assertTrue(repo.spaces.value.isEmpty())
    }

    @Test fun deleting_a_space_with_active_reservations_shows_the_server_reason() = runBlocking {
        val api = FakeSpacesApi().apply {
            server += teatro
            deleteResponse = httpError(409, "No se puede eliminar: tiene 2 reserva(s) vigente(s)")
        }
        val repo = RemoteSpaceRepository(api, MemoryCache(), immediateScope())

        val result = repo.deleteSpace(1)

        assertEquals(SpaceDeleteResult.Failure("No se puede eliminar: tiene 2 reserva(s) vigente(s)"), result)
        assertEquals(1, repo.spaces.value.size) // sigue en la lista
    }

    @Test fun deleting_an_already_deleted_space_counts_as_done() = runBlocking {
        val api = FakeSpacesApi().apply { deleteResponse = httpError(404, "El espacio no existe") }
        val repo = RemoteSpaceRepository(api, MemoryCache(), immediateScope())

        assertEquals(SpaceDeleteResult.Success, repo.deleteSpace(99))
    }
}
