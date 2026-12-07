package com.veyra.app.domain.repository

import com.veyra.app.domain.model.DemoAccount

interface AccountRepository {
    suspend fun getDemoAccount(): DemoAccount
}
