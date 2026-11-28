package com.example.reservaespacios.data.remote

import com.example.reservaespacios.data.ClassDraft
import com.example.reservaespacios.data.NetworkException
import com.example.reservaespacios.data.ScheduleSaveResult
import com.example.reservaespacios.model.AcademicClass
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalTime

class RemoteScheduleRepositoryTest {

    private class FakeSchedulesApi : SpacesApiService {
        val server = mutableListOf<AcademicClassDto>()
        var offline = false
        var createError: Response<AcademicClassDto>? = null
        var deleteResponse: Response<Unit>? = null

        private fun checkOnline() {
            if (offline) throw IOException("sin red")
        }

        override suspend fun getSchedules(): Response<List<AcademicClassDto>> {
            checkOnline()
            return Response.success(server.toList())
        }

        override suspend fun createSchedule(schedule: AcademicClassDto): Response<AcademicClassDto> {
            checkOnline()
            createError?.let { return it }
            val saved = schedule.copy(id = 5)
            server += saved
            return Response.success(201, saved)
        }

        override suspend fun deleteSchedule(id: Int): Response<Unit> {
            checkOnline()
            deleteResponse?.let { return it }
            server.removeAll { it.id == id }
            return Response.success(204, Unit)
        }

        override suspend fun getSpaces(): Response<List<SpaceDto>> = throw NotImplementedError()
        override suspend fun getSpace(id: Int): Response<SpaceDto> = throw NotImplementedError()
        override suspend fun createSpace(space: SpaceDto): Response<SpaceDto> = throw NotImplementedError()
        override suspend fun updateSpace(id: Int, space: SpaceDto): Response<SpaceDto> = throw NotImplementedError()
        override suspend fun deleteSpace(id: Int): Response<Unit> = throw NotImplementedError()
        override suspend fun updateSchedule(id: Int, schedule: AcademicClassDto): Response<AcademicClassDto> = throw NotImplementedError()
    }

    private val draft = ClassDraft(
        spaceId = 3, spaceName = "Taller de diseño", dayOfWeek = DayOfWeek.MONDAY,
        subject = "Dibujo Técnico", teacher = "Prof. Vega",
        startTime = LocalTime.of(9, 0), endTime = LocalTime.of(10, 30), students = 20
    )

    private val existing = AcademicClassDto(
        id = 1, subject = "Diseño Gráfico I", teacher = "Prof. Rojas", spaceId = 3,
        spaceName = "Taller de diseño", dayOfWeek = 1, startTime = "08:30", endTime = "10:00", students = 25
    )

    @Test fun loads_the_classes_from_the_server() {
        val api = FakeSchedulesApi().apply { server += existing }
        val cache = MemoryCache<AcademicClass>()
        val repo = RemoteScheduleRepository(api, cache, immediateScope())

        assertEquals(DayOfWeek.MONDAY, repo.classes.value.single().dayOfWeek)
        assertEquals(LocalTime.of(8, 30), repo.classes.value.single().startTime)
        assertEquals(1, cache.items.size)
    }

    @Test fun adding_a_class_sends_day_and_times_in_the_server_format() = runBlocking {
        val api = FakeSchedulesApi()
        val repo = RemoteScheduleRepository(api, MemoryCache(), immediateScope())

        val result = repo.addClass(draft)

        assertTrue(result is ScheduleSaveResult.Success)
        assertEquals(1, api.server.single().dayOfWeek) // lunes = 1
        assertEquals("09:00", api.server.single().startTime)
        assertEquals(1, repo.classes.value.size)
    }

    @Test fun an_overlap_detected_by_the_server_is_shown_as_a_message() = runBlocking {
        val api = FakeSchedulesApi().apply {
            createError = httpError(409, "Taller de diseño ya tiene la clase Diseño Gráfico I (08:30-10:00) en ese horario")
        }
        val repo = RemoteScheduleRepository(api, MemoryCache(), immediateScope())

        val result = repo.addClass(draft)

        assertEquals(
            ScheduleSaveResult.Failure("Taller de diseño ya tiene la clase Diseño Gráfico I (08:30-10:00) en ese horario"),
            result
        )
    }

    @Test fun removing_a_class_updates_the_list() = runBlocking {
        val api = FakeSchedulesApi().apply { server += existing }
        val repo = RemoteScheduleRepository(api, MemoryCache(), immediateScope())

        repo.removeClass(1)

        assertTrue(repo.classes.value.isEmpty())
    }

    @Test fun removing_a_class_that_no_longer_exists_is_not_an_error() = runBlocking {
        val api = FakeSchedulesApi().apply { deleteResponse = httpError(404, "La clase no existe") }
        val repo = RemoteScheduleRepository(api, MemoryCache(), immediateScope())

        repo.removeClass(99) // no debe lanzar
        assertTrue(repo.classes.value.isEmpty())
    }

    @Test fun removing_without_connection_throws_so_the_screen_can_warn() = runBlocking {
        val api = FakeSchedulesApi().apply { server += existing }
        val repo = RemoteScheduleRepository(api, MemoryCache(), immediateScope())
        api.offline = true

        val error = try {
            repo.removeClass(1)
            null
        } catch (e: NetworkException) {
            e
        }

        assertNotNull(error)
        assertEquals(1, repo.classes.value.size) // la clase sigue en la lista
    }
}
