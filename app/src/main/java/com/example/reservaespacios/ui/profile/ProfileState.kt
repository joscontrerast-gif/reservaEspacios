package com.example.reservaespacios.ui.profile

enum class ProfileField { NAME, CURRENT_PASSWORD, NEW_PASSWORD, CONFIRM_PASSWORD }

data class ProfileUiState(
    val name: String = "",
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val passwordVisible: Boolean = false,
    val touched: Set<ProfileField> = emptySet(),
    val errors: Map<ProfileField, String> = emptyMap(),
    val isLoading: Boolean = false,
    val submitError: String? = null,
    val savedMessage: String? = null
) {
    val isFormValid: Boolean get() = errors.isEmpty()

    fun errorOf(field: ProfileField): String? = if (field in touched) errors[field] else null
    fun isFieldValid(field: ProfileField): Boolean = field in touched && field !in errors
}

sealed interface ProfileEvent {
    data class NameChanged(val value: String) : ProfileEvent
    data class CurrentPasswordChanged(val value: String) : ProfileEvent
    data class NewPasswordChanged(val value: String) : ProfileEvent
    data class ConfirmPasswordChanged(val value: String) : ProfileEvent
    data class FieldBlurred(val field: ProfileField) : ProfileEvent
    data object TogglePasswordVisibility : ProfileEvent
    data object Submit : ProfileEvent
    data object MessageShown : ProfileEvent
}
