package com.veyra.app.domain.repository

import com.veyra.app.domain.model.ServerHealth

interface HealthRepository {
    suspend fun checkHealth(): ServerHealth
}
