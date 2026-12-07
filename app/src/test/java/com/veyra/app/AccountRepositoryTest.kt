package com.veyra.app

import com.google.gson.Gson
import com.veyra.app.data.remote.AccountApi
import com.veyra.app.data.remote.AccountDto
import com.veyra.app.data.repository.RemoteAccountRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class AccountRepositoryTest {
    private fun repository(json: String) = RemoteAccountRepository(object : AccountApi {
        override suspend fun account() = Gson().fromJson(json, AccountDto::class.java)
    })

    @Test fun mapsExactAmountFromJson() = runBlocking {
        val account = repository("""{"account_id":1,"currency":"PLN","balance":"9007199254740993.01"}""").getDemoAccount()
        assertEquals(BigDecimal("9007199254740993.01"), account.balance)
        assertEquals(1L, account.id)
        assertEquals("PLN", account.currency)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMissingBalance(): Unit = runBlocking {
        repository("""{"account_id":1,"currency":"PLN"}""").getDemoAccount()
        Unit
    }
}
