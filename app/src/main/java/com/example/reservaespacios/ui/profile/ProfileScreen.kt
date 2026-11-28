package com.example.reservaespacios.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.reservaespacios.model.User
import com.example.reservaespacios.ui.components.AuthButton
import com.example.reservaespacios.ui.components.FormErrorMessage
import com.example.reservaespacios.ui.components.PasswordTextField
import com.example.reservaespacios.ui.components.ValidatedTextField

@Composable
fun ProfileRoute(
    user: User,
    onBack: () -> Unit,
    viewModel: ProfileViewModel = viewModel(key = "profile-${user.id}")
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ProfileScreen(state = state, user = user, onEvent = viewModel::onEvent, onBack = onBack)
}

@Composable
fun ProfileScreen(
    state: ProfileUiState,
    user: User,
    onEvent: (ProfileEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.savedMessage) {
        state.savedMessage?.let {
            onEvent(ProfileEvent.MessageShown)
            snackbarHostState.showSnackbar(it)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            // Encabezado con el mismo estilo que la pantalla principal
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.primary,
                        RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
                    )
                    .statusBarsPadding()
                    .padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = Color.White)
                }
                Text(
                    "Mi perfil",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Estos dos datos no se pueden cambiar: el correo identifica la cuenta y el perfil lo define la institución.
                OutlinedTextField(
                    value = user.email,
                    onValueChange = {},
                    label = { Text("Correo (no se puede cambiar)") },
                    leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                    enabled = false,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = user.profile.label,
                    onValueChange = {},
                    label = { Text("Perfil") },
                    leadingIcon = { Icon(Icons.Filled.Badge, contentDescription = null) },
                    enabled = false,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                ValidatedTextField(
                    value = state.name,
                    onValueChange = { onEvent(ProfileEvent.NameChanged(it)) },
                    label = "Nombre y apellido",
                    error = state.errorOf(ProfileField.NAME),
                    isValid = state.isFieldValid(ProfileField.NAME),
                    onBlur = { onEvent(ProfileEvent.FieldBlurred(ProfileField.NAME)) },
                    leadingIcon = Icons.Filled.Person,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    "Cambiar contraseña (opcional)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    "Déjalo en blanco si solo quieres cambiar tu nombre.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                PasswordTextField(
                    value = state.currentPassword,
                    onValueChange = { onEvent(ProfileEvent.CurrentPasswordChanged(it)) },
                    label = "Contraseña actual",
                    error = state.errorOf(ProfileField.CURRENT_PASSWORD),
                    isValid = state.isFieldValid(ProfileField.CURRENT_PASSWORD),
                    visible = state.passwordVisible,
                    onToggleVisibility = { onEvent(ProfileEvent.TogglePasswordVisibility) },
                    onBlur = { onEvent(ProfileEvent.FieldBlurred(ProfileField.CURRENT_PASSWORD)) },
                    modifier = Modifier.fillMaxWidth()
                )
                PasswordTextField(
                    value = state.newPassword,
                    onValueChange = { onEvent(ProfileEvent.NewPasswordChanged(it)) },
                    label = "Nueva contraseña",
                    error = state.errorOf(ProfileField.NEW_PASSWORD),
                    isValid = state.isFieldValid(ProfileField.NEW_PASSWORD),
                    visible = state.passwordVisible,
                    onToggleVisibility = { onEvent(ProfileEvent.TogglePasswordVisibility) },
                    onBlur = { onEvent(ProfileEvent.FieldBlurred(ProfileField.NEW_PASSWORD)) },
                    modifier = Modifier.fillMaxWidth()
                )
                PasswordTextField(
                    value = state.confirmPassword,
                    onValueChange = { onEvent(ProfileEvent.ConfirmPasswordChanged(it)) },
                    label = "Confirma la nueva contraseña",
                    error = state.errorOf(ProfileField.CONFIRM_PASSWORD),
                    isValid = state.isFieldValid(ProfileField.CONFIRM_PASSWORD),
                    visible = state.passwordVisible,
                    onToggleVisibility = { onEvent(ProfileEvent.TogglePasswordVisibility) },
                    onBlur = { onEvent(ProfileEvent.FieldBlurred(ProfileField.CONFIRM_PASSWORD)) },
                    imeAction = ImeAction.Done,
                    modifier = Modifier.fillMaxWidth()
                )

                FormErrorMessage(state.submitError)

                AuthButton(
                    text = "Guardar cambios",
                    onClick = { onEvent(ProfileEvent.Submit) },
                    isLoading = state.isLoading
                )
            }
        }
    }
}
