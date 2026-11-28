package com.example.reservaespacios.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.reservaespacios.AppContainer
import com.example.reservaespacios.data.AuthRepository
import com.example.reservaespacios.data.PasswordResetResult
import com.example.reservaespacios.data.ResetCodeResult
import com.example.reservaespacios.data.local.UserPreferences
import com.example.reservaespacios.validation.AuthValidators
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ForgotPasswordViewModel(
    private val authRepository: AuthRepository = AppContainer.authRepository,
    private val preferences: UserPreferences = AppContainer.preferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(initialState())
    val uiState: StateFlow<ForgotPasswordUiState> = _uiState.asStateFlow()

    fun onEvent(event: ForgotPasswordEvent) {
        when (event) {
            is ForgotPasswordEvent.EmailChanged -> update { it.copy(email = event.value, submitError = null) }
            is ForgotPasswordEvent.CodeChanged ->
                update { it.copy(code = event.value.filter(Char::isDigit).take(CODE_LENGTH), submitError = null) }
            is ForgotPasswordEvent.PasswordChanged -> update { it.copy(password = event.value, submitError = null) }
            is ForgotPasswordEvent.ConfirmPasswordChanged -> update { it.copy(confirmPassword = event.value) }
            is ForgotPasswordEvent.FieldBlurred -> update { it.copy(touched = it.touched + event.field) }
            ForgotPasswordEvent.TogglePasswordVisibility -> update { it.copy(passwordVisible = !it.passwordVisible) }
            ForgotPasswordEvent.RequestCode -> requestCode()
            ForgotPasswordEvent.ResetPassword -> resetPassword()
            ForgotPasswordEvent.ChangeEmail ->
                update { it.copy(step = ForgotPasswordStep.REQUEST_CODE, touched = emptySet(), submitError = null, demoCode = null) }
            ForgotPasswordEvent.Clear -> _uiState.value = initialState()
        }
    }

    private fun requestCode() {
        if (_uiState.value.isLoading) return
        update { it.copy(touched = it.touched + ForgotPasswordField.EMAIL) }
        val state = _uiState.value
        if (!state.isFormValid) return

        viewModelScope.launch {
            update { it.copy(isLoading = true, submitError = null) }
            when (val result = authRepository.requestPasswordReset(state.email)) {
                is ResetCodeResult.Sent -> update {
                    it.copy(
                        isLoading = false,
                        step = ForgotPasswordStep.RESET,
                        infoMessage = result.message,
                        demoCode = result.demoCode,
                        code = "",
                        password = "",
                        confirmPassword = "",
                        touched = emptySet()
                    )
                }
                is ResetCodeResult.Failure -> update { it.copy(isLoading = false, submitError = result.message) }
            }
        }
    }

    private fun resetPassword() {
        if (_uiState.value.isLoading) return
        update { it.copy(touched = ForgotPasswordField.entries.toSet()) }
        val state = _uiState.value
        if (!state.isFormValid) return

        viewModelScope.launch {
            update { it.copy(isLoading = true, submitError = null) }
            when (val result = authRepository.resetPassword(state.email, state.code, state.password)) {
                PasswordResetResult.Success -> {
                    preferences.lastEmail = state.email // el login ya aparece con el correo escrito
                    update {
                        it.copy(
                            isLoading = false,
                            step = ForgotPasswordStep.DONE,
                            code = "",
                            password = "",
                            confirmPassword = "",
                            demoCode = null
                        )
                    }
                }
                is PasswordResetResult.Failure -> update { it.copy(isLoading = false, submitError = result.message) }
            }
        }
    }

    private fun initialState() = validate(ForgotPasswordUiState(email = preferences.lastEmail))

    private fun update(transform: (ForgotPasswordUiState) -> ForgotPasswordUiState) {
        _uiState.update { validate(transform(it)) }
    }

    /** Solo se validan los campos del paso en el que está la persona. */
    private fun validate(state: ForgotPasswordUiState): ForgotPasswordUiState {
        val errors = buildMap {
            if (state.step != ForgotPasswordStep.DONE) {
                AuthValidators.validateEmail(state.email)?.let { put(ForgotPasswordField.EMAIL, it) }
            }
            if (state.step == ForgotPasswordStep.RESET) {
                AuthValidators.validateResetCode(state.code)?.let { put(ForgotPasswordField.CODE, it) }
                AuthValidators.validateNewPassword(state.password)?.let { put(ForgotPasswordField.PASSWORD, it) }
                AuthValidators.validateConfirmPassword(state.password, state.confirmPassword)
                    ?.let { put(ForgotPasswordField.CONFIRM_PASSWORD, it) }
            }
        }
        return state.copy(errors = errors)
    }

    private companion object {
        const val CODE_LENGTH = 6
    }
}
