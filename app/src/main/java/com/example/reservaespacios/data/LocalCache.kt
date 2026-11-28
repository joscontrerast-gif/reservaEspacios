package com.example.reservaespacios.data

import com.example.reservaespacios.model.Reservation
import com.example.reservaespacios.model.User

/**
 * Caché local (SQLite) de lo que vive en los microservicios.
 *
 * El servidor es la fuente de verdad; la caché permite abrir la app y ver los últimos datos
 * conocidos aunque no haya conexión. Se reemplaza completa cada vez que el servidor responde.
 */
interface LocalCache<T> {
    suspend fun loadCached(): List<T>
    suspend fun saveCache(items: List<T>)
}

/** Caché del usuario con sesión, para restaurarla sin conexión. Nunca guarda contraseñas. */
interface UserCache {
    suspend fun saveUser(user: User)
    suspend fun findUser(id: Int): User?
}

/**
 * Caché de reservas + el dato que solo existe en el teléfono: si el solicitante ya fue
 * notificado del cambio de estado (el servidor no sabe nada de las notificaciones locales).
 */
interface ReservationLocalStore : LocalCache<Reservation> {
    suspend fun unnotifiedFor(userId: Int): List<Reservation>
    suspend fun markNotified(ids: List<Int>)
    suspend fun pendingCount(): Int
}
