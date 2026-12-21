package com.veyra.app.domain.usecase

import com.veyra.app.domain.repository.HealthRepository

class CheckServerHealth(private val repository: HealthRepository) {
    suspend operator fun invoke() = repository.checkHealth()
}
