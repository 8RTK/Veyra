package com.veyra.app.data.repository

import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.BankApi
import com.veyra.app.data.remote.Credentials
import com.veyra.app.data.remote.FxApi
import com.veyra.app.domain.repository.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

class RemoteBankRepository @Inject constructor(
    private val api: BankApi,
    private val accountsApi: FxApi,
    private val session: SessionStore,
    private val vault: com.veyra.app.core.DeviceVault
) : BankRepository {
    override suspend fun register(email: String, password: String) {
        api.register(Credentials(email, password))
    }
    override suspend fun login(email: String, password: String) {
        val result = api.login(Credentials(email, password))
        require(result.type == "bearer" && !result.token.isNullOrBlank() && (result.expiresIn ?: 0) > 0)
        vault.clear() // Password login may select another user; never retain a different user binding.
        session.open(result)
    }
    override fun logout() = session.close()
    override suspend fun overview(): BankOverview = coroutineScope {
        val user = async { session.authorized { api.user(it) } }
        val accounts = async { session.authorized { accountsApi.accounts(it) } }
        val profile = user.await()
        val pln = accounts.await().filter { it.currency == "PLN" }
        val account = checkNotNull(pln.firstOrNull { it.is_default } ?: pln.firstOrNull())
        BankOverview(
            BankUser(requireNotNull(profile.id), requireNotNull(profile.email)),
            BankAccount(account.account_id, account.currency, account.balance.toBigDecimal())
        )
    }
}
