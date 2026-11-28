package com.example.reservaespacios

import android.content.Context
import com.example.reservaespacios.data.AuthRepository
import com.example.reservaespacios.data.HolidayRepository
import com.example.reservaespacios.data.RemoteHolidayRepository
import com.example.reservaespacios.data.ReservationRepository
import com.example.reservaespacios.data.ScheduleRepository
import com.example.reservaespacios.data.SessionStore
import com.example.reservaespacios.data.SpaceRepository
import com.example.reservaespacios.data.local.AppDatabaseHelper
import com.example.reservaespacios.data.local.AppPreferences
import com.example.reservaespacios.data.local.SqliteAuthRepository
import com.example.reservaespacios.data.local.SqliteReservationRepository
import com.example.reservaespacios.data.local.SqliteScheduleRepository
import com.example.reservaespacios.data.local.SqliteSpaceRepository
import com.example.reservaespacios.data.remote.ApiClient
import com.example.reservaespacios.data.remote.RemoteAuthRepository
import com.example.reservaespacios.data.remote.RemoteReservationRepository
import com.example.reservaespacios.data.remote.RemoteScheduleRepository
import com.example.reservaespacios.data.remote.RemoteSpaceRepository
import com.example.reservaespacios.nativeres.ReservationNotifier

/**
 * Instancias compartidas (sin librería de inyección por ahora).
 * Se inicializa una sola vez en [ReservaApp.onCreate], antes de que exista cualquier pantalla.
 *
 * Almacenamiento local vs. externo:
 *  - EXTERNO (microservicios propios en Node.js): usuarios, espacios, horarios y reservas. Es la fuente de
 *    verdad: compartida entre dispositivos y con las reglas de negocio aplicadas en el servidor.
 *  - LOCAL (SQLite): copia de lo anterior para abrir la app y ver los últimos datos sin conexión, más
 *    lo que solo le importa al teléfono (si ya se notificó un cambio de estado).
 *  - LOCAL (SharedPreferences): sesión activa y último correo usado.
 * Los repositorios Fake* quedan solo para las pruebas unitarias.
 */
object AppContainer {
    lateinit var preferences: AppPreferences
        private set
    lateinit var authRepository: AuthRepository
        private set
    lateinit var sessionStore: SessionStore
        private set
    lateinit var spaceRepository: SpaceRepository
        private set
    lateinit var scheduleRepository: ScheduleRepository
        private set
    lateinit var reservationRepository: ReservationRepository
        private set
    lateinit var notifier: ReservationNotifier
        private set
    val holidayRepository: HolidayRepository by lazy { RemoteHolidayRepository(ApiClient.externalHolidayApi) }

    fun init(context: Context) {
        val appContext = context.applicationContext
        val helper = AppDatabaseHelper(appContext)
        preferences = AppPreferences(appContext)
        sessionStore = SessionStore(preferences)

        // Cada repositorio remoto recibe su servicio HTTP y la caché local que le corresponde.
        authRepository = RemoteAuthRepository(ApiClient.authApi, SqliteAuthRepository(helper))
        spaceRepository = RemoteSpaceRepository(ApiClient.spacesApi, SqliteSpaceRepository(helper))
        scheduleRepository = RemoteScheduleRepository(ApiClient.spacesApi, SqliteScheduleRepository(helper))
        reservationRepository = RemoteReservationRepository(ApiClient.reservationsApi, SqliteReservationRepository(helper))
        notifier = ReservationNotifier(appContext)
    }
}
