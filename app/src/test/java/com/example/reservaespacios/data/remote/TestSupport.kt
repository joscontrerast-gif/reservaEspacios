package com.example.reservaespacios.data.remote

import com.example.reservaespacios.data.LocalCache
import com.example.reservaespacios.data.ReservationLocalStore
import com.example.reservaespacios.data.UserCache
import com.example.reservaespacios.model.Reservation
import com.example.reservaespacios.model.User
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

/** Scope que ejecuta el arranque del repositorio al instante, para que los tests sean deterministas. */
internal fun immediateScope() = CoroutineScope(Dispatchers.Unconfined)

/** Respuesta de error como la mandan los microservicios: {"message": "..."} */
internal fun <T> httpError(code: Int, message: String): Response<T> =
    Response.error(code, """{"message":"$message"}""".toResponseBody("application/json".toMediaType()))

internal class MemoryCache<T>(var items: List<T> = emptyList()) : LocalCache<T> {
    var saves = 0
    override suspend fun loadCached(): List<T> = items
    override suspend fun saveCache(items: List<T>) {
        this.items = items
        saves++
    }
}

internal class MemoryReservationStore(
    var items: List<Reservation> = emptyList(),
    var pending: Int = 0,
    var unnotified: List<Reservation> = emptyList()
) : ReservationLocalStore {
    var markedNotified: List<Int> = emptyList()
    override suspend fun loadCached(): List<Reservation> = items
    override suspend fun saveCache(items: List<Reservation>) {
        this.items = items
    }
    override suspend fun unnotifiedFor(userId: Int): List<Reservation> = unnotified
    override suspend fun markNotified(ids: List<Int>) {
        markedNotified = ids
    }
    override suspend fun pendingCount(): Int = pending
}

internal class MemoryUserCache(var user: User? = null) : UserCache {
    override suspend fun saveUser(user: User) {
        this.user = user
    }
    override suspend fun findUser(id: Int): User? = user?.takeIf { it.id == id }
}
