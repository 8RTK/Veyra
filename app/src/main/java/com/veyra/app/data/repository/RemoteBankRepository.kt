package com.veyra.app.data.repository

import com.veyra.app.core.LocalBinding
import com.veyra.app.core.SessionStore
import com.veyra.app.data.local.WalletCache
import com.veyra.app.data.remote.BankApi
import com.veyra.app.data.remote.BindDevice
import com.veyra.app.data.remote.Credentials
import com.veyra.app.data.remote.FxApi
import com.veyra.app.data.remote.PasswordRequest
import com.veyra.app.data.remote.V2Api
import com.veyra.app.domain.repository.BankAccount
import com.veyra.app.domain.repository.BankOverview
import com.veyra.app.domain.repository.BankRepository
import com.veyra.app.domain.repository.BankUser
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

class RemoteBankRepository
@Inject
constructor(
    private val api: BankApi,
    private val accountsApi: FxApi,
    private val devices: V2Api,
    private val session: SessionStore,
    private val vault: com.veyra.app.core.DeviceVault,
    private val cache: WalletCache,
) : BankRepository {
    override suspend fun register(email: String, password: String) {
        api.register(Credentials(email, password))
    }

    override suspend fun login(email: String, password: String, enrollmentPin: String?) {
        val result = api.login(Credentials(email, password))
        require(
            result.type == "bearer" && !result.token.isNullOrBlank() && (result.expiresIn ?: 0) > 0
        )
        val authorization = "Bearer ${result.token}"
        val isDemo =
            com.veyra.app.BuildConfig.DEBUG &&
                email.equals("test@demo.example.com", ignoreCase = true)
        val local = vault.read()
        if (
            enrollmentPin == null &&
                local != null &&
                devices.status(authorization).devices.any { it.active && it.id == local.id }
        ) {
            session.open(result)
            return
        }
        val device =
            when {
                enrollmentPin != null ->
                    devices.bind(
                        authorization,
                        BindDevice(android.os.Build.MODEL.take(60), password, enrollmentPin),
                    )
                isDemo -> devices.bindDemo(authorization, PasswordRequest(password))
                else -> null
            }
        if (device == null) vault.clear()
        else {
            try {
                vault.save(
                    LocalBinding(device.device.id, device.device_secret, enrollmentPin?.length ?: 4)
                )
            } catch (failure: Exception) {
                runCatching { devices.revoke(authorization, device.device.id) }
                throw failure
            }
        }
        session.open(result)
    }

    override fun logout() = session.close()

    override suspend fun overview(): BankOverview = cache.overview { fetchOverview() }

    private suspend fun fetchOverview(): BankOverview = coroutineScope {
        val user = async { session.authorized { api.user(it) } }
        val accounts = async { session.authorized { accountsApi.accounts(it) } }
        val profile = user.await()
        val wallet = accounts.await().sortedByDescending { it.is_default && it.currency == "PLN" }
        BankOverview(
            BankUser(requireNotNull(profile.id), requireNotNull(profile.email)),
            wallet.map {
                BankAccount(it.account_id, it.currency, it.balance.toBigDecimal(), it.name)
            },
        )
    }
}
