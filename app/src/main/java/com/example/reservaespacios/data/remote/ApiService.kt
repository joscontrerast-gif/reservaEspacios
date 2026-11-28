package com.example.reservaespacios.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

/** auth-service (puerto 3001): usuarios, sesión, recuperación de contraseña y perfil. */
interface AuthApiService {
    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<UserDto>

    @POST("api/auth/register")
    suspend fun register(@Body request: RegisterRequest): Response<UserDto>

    @POST("api/auth/forgot-password")
    suspend fun forgotPassword(@Body request: ForgotPasswordRequest): Response<ForgotPasswordResponse>

    @POST("api/auth/reset-password")
    suspend fun resetPassword(@Body request: ResetPasswordRequest): Response<MessageResponse>

    @PUT("api/auth/users/{id}")
    suspend fun updateProfile(@Path("id") id: Int, @Body request: UpdateProfileRequest): Response<UserDto>

    @GET("api/auth/users/{id}")
    suspend fun getUserById(@Path("id") id: Int): Response<UserDto>
}

/** spaces-service (puerto 3002): espacios con su equipamiento y planificación académica. */
interface SpacesApiService {
    @GET("api/spaces")
    suspend fun getSpaces(): Response<List<SpaceDto>>

    @GET("api/spaces/{id}")
    suspend fun getSpace(@Path("id") id: Int): Response<SpaceDto>

    @POST("api/spaces")
    suspend fun createSpace(@Body space: SpaceDto): Response<SpaceDto>

    @PUT("api/spaces/{id}")
    suspend fun updateSpace(@Path("id") id: Int, @Body space: SpaceDto): Response<SpaceDto>

    @DELETE("api/spaces/{id}")
    suspend fun deleteSpace(@Path("id") id: Int): Response<Unit>

    @GET("api/schedules")
    suspend fun getSchedules(): Response<List<AcademicClassDto>>

    @POST("api/schedules")
    suspend fun createSchedule(@Body schedule: AcademicClassDto): Response<AcademicClassDto>

    @PUT("api/schedules/{id}")
    suspend fun updateSchedule(@Path("id") id: Int, @Body schedule: AcademicClassDto): Response<AcademicClassDto>

    @DELETE("api/schedules/{id}")
    suspend fun deleteSchedule(@Path("id") id: Int): Response<Unit>
}

/** reservations-service (puerto 3003): solicitudes de reserva y su ciclo de aprobación. */
interface ReservationsApiService {
    @GET("api/reservations")
    suspend fun getReservations(): Response<List<ReservationDto>>

    @GET("api/reservations/{id}")
    suspend fun getReservation(@Path("id") id: Int): Response<ReservationDto>

    @POST("api/reservations")
    suspend fun createReservation(@Body reservation: ReservationDto): Response<ReservationDto>

    @PUT("api/reservations/{id}")
    suspend fun updateReservation(@Path("id") id: Int, @Body reservation: ReservationDto): Response<ReservationDto>

    @DELETE("api/reservations/{id}")
    suspend fun deleteReservation(@Path("id") id: Int): Response<Unit>

    @PUT("api/reservations/{id}/approve")
    suspend fun approveReservation(@Path("id") id: Int): Response<MessageResponse>

    @PUT("api/reservations/{id}/reject")
    suspend fun rejectReservation(@Path("id") id: Int, @Body request: RejectRequest): Response<MessageResponse>

    @PUT("api/reservations/{id}/cancel")
    suspend fun cancelReservation(@Path("id") id: Int): Response<MessageResponse>
}

/** API externa pública (IE 3.1.3): feriados de Chile en Nager.Date. */
interface ExternalHolidayApiService {
    @GET("api/v3/PublicHolidays/{year}/CL")
    suspend fun getChileHolidays(@Path("year") year: Int): Response<List<PublicHolidayDto>>
}
