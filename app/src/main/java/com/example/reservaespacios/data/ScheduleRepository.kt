package com.example.reservaespacios.data

import com.example.reservaespacios.model.AcademicClass
import kotlinx.coroutines.flow.StateFlow
import java.time.DayOfWeek
import java.time.LocalTime

data class ClassDraft(
    val spaceId: Int,
    val spaceName: String,
    val dayOfWeek: DayOfWeek,
    val subject: String,
    val teacher: String,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val students: Int
)

sealed interface ScheduleSaveResult {
    data class Success(val academicClass: AcademicClass) : ScheduleSaveResult
    data class Failure(val message: String) : ScheduleSaveResult
}

/** Contrato para la planificación académica. Implementaciones: RemoteScheduleRepository (app real) y FakeScheduleRepository (pruebas). */
interface ScheduleRepository {
    val classes: StateFlow<List<AcademicClass>>

    /** Vuelve a pedir los datos al servidor. Las implementaciones locales no necesitan hacer nada. */
    suspend fun refresh() {}

    /** Falla si el espacio ya tiene una clase que se solapa ese día. */
    suspend fun addClass(draft: ClassDraft): ScheduleSaveResult

    /** Lanza [AppException] si el servidor no pudo eliminarla (sin conexión, no existe, etc.). */
    suspend fun removeClass(id: Int)
}