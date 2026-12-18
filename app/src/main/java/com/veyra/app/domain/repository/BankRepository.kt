package com.veyra.app.domain.repository

import java.math.BigDecimal

data class BankUser(val id: Long, val email: String)

data class BankAccount(
    val id: Long,
    val currency: String,
    val balance: BigDecimal,
    val name: String? = null,
)

data class BankOverview(
    val user: BankUser,
    val accounts: List<BankAccount>,
    val cachedAt: Long? = null,
)

interface BankRepository {
    suspend fun register(email: String, password: String)

    suspend fun login(email: String, password: String, enrollmentPin: String? = null)

    suspend fun overview(): BankOverview

    fun logout()
}
