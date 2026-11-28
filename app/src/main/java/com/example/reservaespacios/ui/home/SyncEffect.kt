package com.example.reservaespacios.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.reservaespacios.AppContainer
import com.example.reservaespacios.model.RolePolicy
import com.example.reservaespacios.model.User
import kotlinx.coroutines.delay

private const val SYNC_INTERVAL_MS = 15_000L

/**
 * Mantiene la app al día con los microservicios mientras está visible: cada 15 segundos vuelve a pedir
 * espacios, horarios y reservas. Así lo que hace otra persona (por ejemplo, el administrador aprueba una
 * solicitud) aparece sin tocar nada. Se pausa solo cuando la app pasa a segundo plano.
 *
 * Si la sincronización detecta que una solicitud del usuario fue aprobada o rechazada, lo avisa con una
 * notificación (el administrador recibe su resumen de pendientes solo al iniciar sesión).
 */
@Composable
fun SyncEffect(user: User) {
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(user.id) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                AppContainer.spaceRepository.refresh()
                AppContainer.scheduleRepository.refresh()
                AppContainer.reservationRepository.refresh()
                if (!RolePolicy.of(user.profile).canManage) {
                    AppContainer.notifier.notifyOnLogin(user, AppContainer.reservationRepository)
                }
                delay(SYNC_INTERVAL_MS)
            }
        }
    }
}
