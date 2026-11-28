package com.example.reservaespacios.data.remote

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {
    /**
     * Dirección del computador donde corren los microservicios.
     *  - Emulador de Android Studio: 10.0.2.2 (es "localhost" del computador visto desde el emulador).
     *  - Celular real en la misma red Wi-Fi: la IP del computador, por ejemplo "192.168.1.50".
     *  - Servicios publicados (Render, Railway...): cambia también las URLs de abajo a https.
     */
    private const val BACKEND_HOST = "192.168.100.11"

    private const val AUTH_BASE_URL = "http://$BACKEND_HOST:3001/"
    private const val SPACES_BASE_URL = "http://$BACKEND_HOST:3002/"
    private const val RESERVATIONS_BASE_URL = "http://$BACKEND_HOST:3003/"
    private const val EXTERNAL_HOLIDAYS_URL = "https://date.nager.at/"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        })
        .build()

    private fun buildRetrofit(baseUrl: String): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    val authApi: AuthApiService by lazy { buildRetrofit(AUTH_BASE_URL).create(AuthApiService::class.java) }
    val spacesApi: SpacesApiService by lazy { buildRetrofit(SPACES_BASE_URL).create(SpacesApiService::class.java) }
    val reservationsApi: ReservationsApiService by lazy { buildRetrofit(RESERVATIONS_BASE_URL).create(ReservationsApiService::class.java) }
    val externalHolidayApi: ExternalHolidayApiService by lazy { buildRetrofit(EXTERNAL_HOLIDAYS_URL).create(ExternalHolidayApiService::class.java) }
}