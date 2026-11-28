package com.example.reservaespacios.ui

import com.example.reservaespacios.data.AppException
import com.example.reservaespacios.data.HolidayRepository
import com.example.reservaespacios.data.HolidayResult
import com.example.reservaespacios.data.ReservationActionResult
import com.example.reservaespacios.data.ReservationDraft
import com.example.reservaespacios.data.ReservationRepository
import com.example.reservaespacios.data.ClassDraft
import com.example.reservaespacios.data.ScheduleRepository
import com.example.reservaespacios.data.ScheduleSaveResult
import com.example.reservaespacios.data.SpaceDeleteResult
import com.example.reservaespacios.data.SpaceRepository
import com.example.reservaespacios.data.SpaceSaveResult
import com.example.reservaespacios.model.AcademicClass
import com.example.reservaespacios.model.Equipment
import com.example.reservaespacios.model.Reservation
import com.example.reservaespacios.model.ReservationStatus
import com.example.reservaespacios.model.Space
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.time.LocalTime

/** Dobles de prueba: respuestas inmediatas y configurables (los Fake* de la app simulan demoras con delay). */

class StubSpaceRepository(initial: List<Space> = emptyList()) : SpaceRepository {
    val state = MutableStateFlow(initial)
    override val spaces: StateFlow<List<Space>> = state

    var saveResult: SpaceSaveResult? = null
    var deleteResult: SpaceDeleteResult = SpaceDeleteResult.Success
    var added: List<Any?>? = null
    var updated: List<Any?>? = null
    var deletedId: Int? = null

    override suspend fun addSpace(
        code: String, name: String, capacity: Int, location: String,
        equipment: List<Equipment>, photoPath: String?
    ): SpaceSaveResult {
        added = listOf(code, name, capacity, location, equipment, photoPath)
        return saveResult ?: SpaceSaveResult.Success(Space(99, name, capacity, code, location, equipment, photoPath))
    }

    override suspend fun updateSpace(
        id: Int, code: String, name: String, capacity: Int, location: String,
        equipment: List<Equipment>, photoPath: String?
    ): SpaceSaveResult {
        updated = listOf(id, code, name, capacity, location, equipment, photoPath)
        return saveResult ?: SpaceSaveResult.Success(Space(id, name, capacity, code, location, equipment, photoPath))
    }

    override suspend fun deleteSpace(id: Int): SpaceDeleteResult {
        deletedId = id
        return deleteResult
    }
}

class StubScheduleRepository(initial: List<AcademicClass> = emptyList()) : ScheduleRepository {
    val state = MutableStateFlow(initial)
    override val classes: StateFlow<List<AcademicClass>> = state

    var addResult: ScheduleSaveResult? = null
    var removeError: AppException? = null
    var lastDraft: ClassDraft? = null
    var removedId: Int? = null

    override suspend fun addClass(draft: ClassDraft): ScheduleSaveResult {
        lastDraft = draft
        return addResult ?: ScheduleSaveResult.Success(
            AcademicClass(1, draft.subject, draft.teacher, draft.spaceId, draft.spaceName,
                draft.dayOfWeek, draft.startTime, draft.endTime, draft.students)
        )
    }

    override suspend fun removeClass(id: Int) {
        removeError?.let { throw it }
        removedId = id
    }
}

class StubReservationRepository(initial: List<Reservation> = emptyList()) : ReservationRepository {
    val state = MutableStateFlow(initial)
    override val reservations: StateFlow<List<Reservation>> = state

    var submitError: AppException? = null
    var submitted: ReservationDraft? = null
    var approveResult: ReservationActionResult = ReservationActionResult.Success
    var rejectResult: ReservationActionResult = ReservationActionResult.Success
    var cancelResult: ReservationActionResult = ReservationActionResult.Success
    var lastRejectReason: String? = null
    var cancelledId: Int? = null
    var approvedId: Int? = null

    override suspend fun submit(draft: ReservationDraft): Reservation {
        submitError?.let { throw it }
        submitted = draft
        return reservation(id = 100, requesterId = draft.requesterId)
    }

    override suspend fun approve(id: Int): ReservationActionResult {
        approvedId = id
        return approveResult
    }

    override suspend fun reject(id: Int, reason: String): ReservationActionResult {
        lastRejectReason = reason
        return rejectResult
    }

    override suspend fun cancel(id: Int): ReservationActionResult {
        cancelledId = id
        return cancelResult
    }
}

class StubHolidayRepository(var result: HolidayResult = HolidayResult.Success(emptyList())) : HolidayRepository {
    var calls = 0
    override suspend fun getUpcomingHolidays(today: LocalDate): HolidayResult {
        calls++
        return result
    }
}

fun reservation(
    id: Int = 1,
    requesterId: Int = 1,
    status: ReservationStatus = ReservationStatus.PENDING,
    date: LocalDate = LocalDate.now().plusDays(3),
    start: LocalTime = LocalTime.of(10, 0)
) = Reservation(
    id = id, spaceId = 1, spaceName = "Sala 101", requesterId = requesterId, requesterName = "Ana Pérez",
    activity = "Estudio grupal", attendees = 5, date = date, startTime = start, endTime = start.plusHours(1),
    status = status
)
