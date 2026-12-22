package com.veyra.app.data.repository

import com.veyra.app.data.remote.HealthApi
import com.veyra.app.domain.model.ServerHealth
import com.veyra.app.domain.repository.HealthRepository
import java.io.IOException
import retrofit2.HttpException

class RemoteHealthRepository(private val api: HealthApi) : HealthRepository {
    override suspend fun checkHealth(): ServerHealth {
        val response = api.health()
        if (response.code() == 503) return ServerHealth.DatabaseUnavailable
        if (!response.isSuccessful) throw HttpException(response)
        val body = response.body() ?: throw IOException("Empty health response")
        if (body.status != "ok" || body.database !in setOf("available", "connected"))
            throw IOException("Invalid health response")
        return ServerHealth.Ready
    }
}
