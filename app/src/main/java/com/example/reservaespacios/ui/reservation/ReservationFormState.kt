package com.example.reservaespacios.ui.reservation

import com.example.reservaespacios.model.AcademicClass
import com.example.reservaespacios.model.Holiday
import com.example.reservaespacios.model.RolePolicy
import com.example.reservaespacios.model.Space

enum class ReservationField { SPACE, ACTIVITY, ATTENDEES, DATE, START_TIME, END_TIME }

/** Único objeto de estado de la pantalla: la UI solo lo lee. */
data class ReservationFormUiState(
    val spaces: List<Space> = emptyList(),
    val academicClasses: List<AcademicClass> = emptyList(),
    val holidays: List<Holiday> = emptyList(),
    val space: Space? = null,
    val activity: String = "",
    val attendees: String = "",
    val date: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val touched: Set<ReservationField> = emptySet(),
    val errors: Map<ReservationField, String> = emptyMap(),
    val isSubmitting: Boolean = false,
    val isSubmitted: Boolean = false,
    /** Privilegios del perfil con sesión iniciada (límites de anticipación, duración y cupo). */
    val policy: RolePolicy? = null,
    /** Solicitudes activas del usuario (pendientes o aprobadas futuras). */
    val activeRequests: Int = 0,
    /** Error general del perfil (no pertenece a un campo): se alcanzó el máximo de solicitudes activas. */
    val limitError: String? = null,
    /** Error del servidor al enviar (sin conexión, regla del perfil, choque con una clase...). */
    val submitError: String? = null
) {
    val isFormValid: Boolean get() = errors.isEmpty() && limitError == null

    /** El error solo se muestra cuando el usuario ya interactuó con el campo. */
    fun errorOf(field: ReservationField): String? =
        if (field in touched) errors[field] else null

    fun isFieldValid(field: ReservationField): Boolean =
        field in touched && field !in errors
}

/** Todo lo que el usuario puede hacer en la pantalla. */
sealed interface ReservationFormEvent {
    data class SpaceSelected(val space: Space) : ReservationFormEvent
    data class ActivityChanged(val value: String) : ReservationFormEvent
    data class AttendeesChanged(val value: String) : ReservationFormEvent
    data class DateChanged(val value: String) : ReservationFormEvent
    data class StartTimeChanged(val value: String) : ReservationFormEvent
    data class EndTimeChanged(val value: String) : ReservationFormEvent
    data class FieldBlurred(val field: ReservationField) : ReservationFormEvent
    data object Submit : ReservationFormEvent
    data object SubmissionHandled : ReservationFormEvent
}