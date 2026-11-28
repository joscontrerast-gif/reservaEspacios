package com.example.reservaespacios.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.reservaespacios.AppContainer
import com.example.reservaespacios.data.AuthRepository
import com.example.reservaespacios.data.AuthResult
import com.example.reservaespacios.data.SessionStore
import com.example.reservaespacios.validation.AuthValidators
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val authRepository: AuthRepository = AppContainer.authRepository,
    private val sessionStore: SessionStore = AppContainer.sessionStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(initialState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    fun onEvent(event: ProfileEvent) {
        when (event) {
            is ProfileEvent.NameChanged -> update { it.copy(name = event.value, submitError = null) }
            is ProfileEvent.CurrentPasswordChanged -> update { it.copy(currentPassword = event.value, submitError = null) }
            is ProfileEvent.NewPasswordChanged -> update { it.copy(newPassword = event.value) }
            is ProfileEvent.ConfirmPasswordChanged -> update { it.copy(confirmPassword = event.value) }
            is ProfileEvent.FieldBlurred -> update { it.copy(touched = it.touched + event.field) }
            ProfileEvent.TogglePasswordVisibility -> update { it.copy(passwordVisible = !it.passwordVisible) }
            ProfileEvent.Submit -> submit()
            ProfileEvent.MessageShown -> update { it.copy(savedMessage = null) }
        }
    }

    private fun submit() {
        if (_uiState.value.isLoading) return
        update { it.copy(touched = ProfileField.entries.toSet()) }
        val state = _uiState.value
        if (!state.isFormValid) return
        val user = sessionStore.currentUser.value ?: return

        // La contraseña solo viaja si la persona quiere cambiarla (el servidor exige la actual).
        val changingPassword =
            AuthValidators.wantsPasswordChange(state.currentPassword, state.newPassword, state.confirmPassword)

        viewModelScope.launch {
            update { it.copy(isLoading = true, submitError = null) }
            val result = authRepository.updateProfile(
                userId = user.id,
                name = state.name,
                currentPassword = if (changingPassword) state.currentPassword else null,
                newPassword = if (changingPassword) state.newPassword else null
            )
            when (result) {
                is AuthResult.Success -> {
                    sessionStore.updateUser(result.user) // el nombre del encabezado se actualiza solo
                    _uiState.value = initialState(result.user.name)
                        .copy(savedMessage = "Perfil actualizado correctamente")
                }
                is AuthResult.Failure -> update { it.copy(isLoading = false, submitError = result.message) }
            }
        }
    }

    private fun initialState(name: String = sessionStore.currentUser.value?.name.orEmpty()) =
        validate(ProfileUiState(name = name))

    private fun update(transform: (ProfileUiState) -> ProfileUiState) {
        _uiState.update { validate(transform(it)) }
    }

    private fun validate(state: ProfileUiState): ProfileUiState {
        val errors = buildMap {
            AuthValidators.validateName(state.name)?.let { put(ProfileField.NAME, it) }
            if (AuthValidators.wantsPasswordChange(state.currentPassword, state.newPassword, state.confirmPassword)) {
                AuthValidators.validateLoginPassword(state.currentPassword)
                    ?.let { put(ProfileField.CURRENT_PASSWORD, it) }
                (AuthValidators.validateNewPassword(state.newPassword)
                    ?: AuthValidators.validateDifferentPassword(state.currentPassword, state.newPassword))
                    ?.let { put(ProfileField.NEW_PASSWORD, it) }
                AuthValidators.validateConfirmPassword(state.newPassword, state.confirmPassword)
                    ?.let { put(ProfileField.CONFIRM_PASSWORD, it) }
            }
        }
        return state.copy(errors = errors)
    }
}
