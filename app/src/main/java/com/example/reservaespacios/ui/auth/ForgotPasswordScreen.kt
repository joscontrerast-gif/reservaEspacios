package com.example.reservaespacios.ui.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.reservaespacios.R
import com.example.reservaespacios.ui.components.AuthButton
import com.example.reservaespacios.ui.components.AuthLayout
import com.example.reservaespacios.ui.components.FormErrorMessage
import com.example.reservaespacios.ui.components.PasswordTextField
import com.example.reservaespacios.ui.components.ValidatedTextField

@Composable
fun ForgotPasswordRoute(
    onBack: () -> Unit,
    viewModel: ForgotPasswordViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ForgotPasswordScreen(
        state = state,
        onEvent = viewModel::onEvent,
        onBack = {
            viewModel.onEvent(ForgotPasswordEvent.Clear) // no deja códigos ni claves en memoria
            onBack()
        }
    )
}

@Composable
fun ForgotPasswordScreen(
    state: ForgotPasswordUiState,
    onEvent: (ForgotPasswordEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    AuthLayout(subtitle = "RESERVA DE SALAS") {
        // Animación entre pasos: el contenido se desvanece al avanzar
        AnimatedContent(targetState = state.step, label = "forgotPasswordStep") { step ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (step) {
                    ForgotPasswordStep.REQUEST_CODE -> RequestCodeStep(state, onEvent, onBack)
                    ForgotPasswordStep.RESET -> ResetStep(state, onEvent)
                    ForgotPasswordStep.DONE -> DoneStep(onBack)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.RequestCodeStep(
    state: ForgotPasswordUiState,
    onEvent: (ForgotPasswordEvent) -> Unit,
    onBack: () -> Unit
) {
    Title("Recupera tu contraseña")
    Text(
        "Escribe el correo de tu cuenta y te enviaremos un código de verificación.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))

    ValidatedTextField(
        value = state.email,
        onValueChange = { onEvent(ForgotPasswordEvent.EmailChanged(it)) },
        label = "Correo",
        error = state.errorOf(ForgotPasswordField.EMAIL),
        isValid = state.isFieldValid(ForgotPasswordField.EMAIL),
        onBlur = { onEvent(ForgotPasswordEvent.FieldBlurred(ForgotPasswordField.EMAIL)) },
        leadingIcon = Icons.Filled.Email,
        keyboardType = KeyboardType.Email,
        imeAction = ImeAction.Done,
        modifier = Modifier.fillMaxWidth()
    )

    FormErrorMessage(state.submitError)

    AuthButton(
        text = "Enviar código",
        onClick = { onEvent(ForgotPasswordEvent.RequestCode) },
        isLoading = state.isLoading
    )

    BackToLoginButton(onBack)
}

@Composable
private fun ColumnScope.ResetStep(state: ForgotPasswordUiState, onEvent: (ForgotPasswordEvent) -> Unit) {
    Title("Elige tu nueva contraseña")
    state.infoMessage?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    // Modo demo: como no hay servidor de correo, el código se muestra aquí.
    state.demoCode?.let { DemoCodeCard(it) }

    ValidatedTextField(
        value = state.code,
        onValueChange = { onEvent(ForgotPasswordEvent.CodeChanged(it)) },
        label = "Código de 6 dígitos",
        error = state.errorOf(ForgotPasswordField.CODE),
        isValid = state.isFieldValid(ForgotPasswordField.CODE),
        onBlur = { onEvent(ForgotPasswordEvent.FieldBlurred(ForgotPasswordField.CODE)) },
        leadingIcon = Icons.Filled.Pin,
        keyboardType = KeyboardType.NumberPassword,
        modifier = Modifier.fillMaxWidth()
    )

    PasswordTextField(
        value = state.password,
        onValueChange = { onEvent(ForgotPasswordEvent.PasswordChanged(it)) },
        label = "Nueva contraseña",
        error = state.errorOf(ForgotPasswordField.PASSWORD),
        isValid = state.isFieldValid(ForgotPasswordField.PASSWORD),
        visible = state.passwordVisible,
        onToggleVisibility = { onEvent(ForgotPasswordEvent.TogglePasswordVisibility) },
        onBlur = { onEvent(ForgotPasswordEvent.FieldBlurred(ForgotPasswordField.PASSWORD)) },
        modifier = Modifier.fillMaxWidth()
    )

    PasswordTextField(
        value = state.confirmPassword,
        onValueChange = { onEvent(ForgotPasswordEvent.ConfirmPasswordChanged(it)) },
        label = "Confirma la nueva contraseña",
        error = state.errorOf(ForgotPasswordField.CONFIRM_PASSWORD),
        isValid = state.isFieldValid(ForgotPasswordField.CONFIRM_PASSWORD),
        visible = state.passwordVisible,
        onToggleVisibility = { onEvent(ForgotPasswordEvent.TogglePasswordVisibility) },
        onBlur = { onEvent(ForgotPasswordEvent.FieldBlurred(ForgotPasswordField.CONFIRM_PASSWORD)) },
        imeAction = ImeAction.Done,
        modifier = Modifier.fillMaxWidth()
    )

    FormErrorMessage(state.submitError)

    AuthButton(
        text = "Cambiar contraseña",
        onClick = { onEvent(ForgotPasswordEvent.ResetPassword) },
        isLoading = state.isLoading
    )

    TextButton(
        onClick = { onEvent(ForgotPasswordEvent.ChangeEmail) },
        colors = ButtonDefaults.textButtonColors(contentColor = colorResource(R.color.therion_teal)),
        modifier = Modifier.align(Alignment.CenterHorizontally)
    ) {
        Text("Usar otro correo", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ColumnScope.DoneStep(onBack: () -> Unit) {
    Icon(
        Icons.Filled.CheckCircle,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.align(Alignment.CenterHorizontally)
    )
    Title("¡Contraseña actualizada!")
    Text(
        "Ya puedes iniciar sesión con tu nueva contraseña.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    AuthButton(text = "Ir a iniciar sesión", onClick = onBack, isLoading = false)
}

@Composable
private fun DemoCodeCard(code: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "Tu código de verificación: $code",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                "Modo demostración: no hay servidor de correo, por eso el código se muestra aquí. " +
                    "En una versión publicada llegaría a tu correo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = colorResource(R.color.therion_blue)
    )
}

@Composable
private fun ColumnScope.BackToLoginButton(onBack: () -> Unit) {
    TextButton(
        onClick = onBack,
        colors = ButtonDefaults.textButtonColors(contentColor = colorResource(R.color.therion_teal)),
        modifier = Modifier.align(Alignment.CenterHorizontally)
    ) {
        Text("Volver a iniciar sesión", fontWeight = FontWeight.SemiBold)
    }
}
