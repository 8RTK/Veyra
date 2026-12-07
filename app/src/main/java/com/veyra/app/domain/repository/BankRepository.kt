package com.veyra.app.domain.repository

import java.math.BigDecimal

data class BankUser(val id: Long, val email: String)
data class BankAccount(val id: Long, val currency: String, val balance: BigDecimal)
data class BankOverview(val user: BankUser, val account: BankAccount)

interface BankRepository {
    suspend fun register(email: String, password: String)
    suspend fun login(email: String, password: String)
    suspend fun overview(): BankOverview
    fun logout()
}
