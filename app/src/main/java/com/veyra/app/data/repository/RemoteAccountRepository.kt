package com.veyra.app.data.repository

import com.veyra.app.data.remote.AccountApi
import com.veyra.app.domain.model.DemoAccount
import com.veyra.app.domain.repository.AccountRepository
import java.util.Currency

class RemoteAccountRepository(private val api: AccountApi) : AccountRepository {
    override suspend fun getDemoAccount(): DemoAccount {
        val dto = api.account()
        val id = requireNotNull(dto.id)
        require(id > 0)
        val currency = Currency.getInstance(requireNotNull(dto.currency))
        val balance = requireNotNull(dto.balance).toBigDecimal()
        require(balance.scale() <= currency.defaultFractionDigits)
        return DemoAccount(id, currency.currencyCode, balance)
    }
}
