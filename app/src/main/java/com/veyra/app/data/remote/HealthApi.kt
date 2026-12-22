package com.veyra.app.data.remote

import retrofit2.Response
import retrofit2.http.GET

data class HealthDto(val status: String, val database: String)

interface HealthApi {
    @GET("health/db") suspend fun health(): Response<HealthDto>
}
