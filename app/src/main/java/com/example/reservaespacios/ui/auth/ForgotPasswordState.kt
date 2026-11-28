package com.example.reservaespacios.ui.auth

/** Pasos de la recuperación: pedir el código → elegir la contraseña nueva → listo. */
enum class ForgotPasswordStep { REQUEST_CODE, RESET, DONE }

enum class ForgotPasswordField { EMAIL, CODE, PASSWORD, CONFIRM_PASSWORD }

data class ForgotPasswordUiState(
    val step: ForgotPasswordStep = ForgotPasswordStep.REQUEST_CODE,
    val email: String = "",
    val code: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val passwordVisible: Boolean = false,
    val touched: Set<ForgotPasswordField> = emptySet(),
    val errors: Map<ForgotPasswordField, String> = emptyMap(),
    val isLoading: Boolean = false,
    val submitError: String? = null,
    /** Aviso del servidor ("Te enviamos un código...") y, en modo demo, el código que simula el correo. */
    val infoMessage: String? = null,
    val demoCode: String? = null
) {
    val isFormValid: Boolean get() = errors.isEmpty()

    fun errorOf(field: ForgotPasswordField): String? = if (field in touched) errors[field] else null
    fun isFieldValid(field: ForgotPasswordField): Boolean = field in touched && field !in errors
}

sealed interface ForgotPasswordEvent {
    data class EmailChanged(val value: String) : ForgotPasswordEvent
    data class CodeChanged(val value: String) : ForgotPasswordEvent
    data class PasswordChanged(val value: String) : ForgotPasswordEvent
    data class ConfirmPasswordChanged(val value: String) : ForgotPasswordEvent
    data class FieldBlurred(val field: ForgotPasswordField) : ForgotPasswordEvent
    data object TogglePasswordVisibility : ForgotPasswordEvent
    data object RequestCode : ForgotPasswordEvent
    data object ResetPassword : ForgotPasswordEvent
    /** Volver al primer paso para usar otro correo. */
    data object ChangeEmail : ForgotPasswordEvent
    /** Limpia todo al salir de la pantalla. */
    data object Clear : ForgotPasswordEvent
}
