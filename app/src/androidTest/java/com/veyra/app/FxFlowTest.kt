package com.veyra.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

/** Explicit opt-in integration test; credentials supplied as instrumentation arguments. */
class FxFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun quoteExchangeAndHistory() {
        val args = InstrumentationRegistry.getArguments()
        val email = requireNotNull(args.getString("fxEmail"))
        val password = requireNotNull(args.getString("fxPassword"))
        compose.onNodeWithText("Zaloguj się").performScrollTo().performClick()
        compose.onNodeWithText("Adres email").performTextInput(email)
        compose.onNodeWithText("Hasło").performTextInput(password)
        compose.onNodeWithText("Zaloguj się").performScrollTo().performClick()
        waitFor("Portfel")
        compose.onNodeWithText("Kursy walut").performClick()
        waitFor("Notowania")
        compose.onNodeWithText("1R").performScrollTo().performClick()
        kotlinx.coroutines.runBlocking {
            val retrofit =
                retrofit2.Retrofit.Builder()
                    .baseUrl(BuildConfig.API_BASE_URL)
                    .addConverterFactory(retrofit2.converter.gson.GsonConverterFactory.create())
                    .build()
            val token =
                retrofit
                    .create(com.veyra.app.data.remote.BankApi::class.java)
                    .login(com.veyra.app.data.remote.Credentials(email, password))
            val auth = "Bearer ${token.token}"
            val api = retrofit.create(com.veyra.app.data.remote.FxApi::class.java)
            val rows = api.accounts(auth)
            if (rows.none { it.currency == "EUR" }) {
                retrofit
                    .create(com.veyra.app.data.remote.V2Api::class.java)
                    .create(auth, com.veyra.app.data.remote.NewAccount("EUR", "Test EUR"))
            }
        }
        // Refresh data after creating the target account through the test fixture.
        compose.onNodeWithText("← Wróć").performClick()
        compose.onNodeWithText("Wymiana").performClick()
        compose.waitUntil(20000) {
            compose
                .onAllNodesWithContentDescription("Kwota w PLN")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        for (key in "1,00") compose.onNodeWithText(key.toString()).performClick()
        compose.onNodeWithText("Sprawdź wycenę").performClick()
        waitFor("Potwierdzam wymianę")
        compose.onNodeWithText("Potwierdzam wymianę").performScrollTo().performClick()
        waitFor("Wymiana zakończona")
        compose.onNodeWithText("← Wróć").performScrollTo().performClick()
        compose.onNodeWithText("Kursy walut").performClick()
        compose.onNodeWithText("Historia", substring = false).performClick()
        waitFor("PLN → EUR")
        compose.onAllNodesWithText("PLN → EUR")[0].assertExists()
    }

    @Test
    fun backendBalancesAndIdempotentRetry() =
        kotlinx.coroutines.runBlocking {
            val args = InstrumentationRegistry.getArguments()
            val retrofit =
                retrofit2.Retrofit.Builder()
                    .baseUrl(BuildConfig.API_BASE_URL)
                    .addConverterFactory(retrofit2.converter.gson.GsonConverterFactory.create())
                    .build()
            val login =
                retrofit
                    .create(com.veyra.app.data.remote.BankApi::class.java)
                    .login(
                        com.veyra.app.data.remote.Credentials(
                            requireNotNull(args.getString("fxEmail")),
                            requireNotNull(args.getString("fxPassword")),
                        )
                    )
            val auth = "Bearer ${login.token}"
            val api = retrofit.create(com.veyra.app.data.remote.FxApi::class.java)
            val before = api.accounts(auth)
            val source = before.first { it.currency == "PLN" }
            val target = before.first { it.currency == "EUR" }
            val end = java.time.LocalDate.now()
            val series = api.history("EUR", "PLN", end.minusDays(364).toString(), end.toString())
            org.junit.Assert.assertTrue(
                series.points.zipWithNext().all { (a, b) -> a.date < b.date }
            )
            val q =
                api.quote(
                    auth,
                    com.veyra.app.data.remote.QuoteRequest(
                        "PLN",
                        "EUR",
                        "1.00",
                        source.account_id,
                        target.account_id,
                    ),
                )
            val key = java.util.UUID.randomUUID().toString()
            val body = com.veyra.app.data.remote.ConfirmRequest(q.id)
            val result = api.exchange(auth, key, body)
            val repeated = api.exchange(auth, key, body)
            org.junit.Assert.assertEquals(result.id, repeated.id)
            val after = api.accounts(auth)
            fun balance(accountId: Long) =
                after.single { it.account_id == accountId }.balance.toBigDecimal()
            org.junit.Assert.assertEquals(
                0,
                balance(source.account_id)
                    .compareTo(source.balance.toBigDecimal() - q.source_amount.toBigDecimal()),
            )
            org.junit.Assert.assertEquals(
                0,
                balance(target.account_id)
                    .compareTo(target.balance.toBigDecimal() + q.target_amount.toBigDecimal()),
            )
            org.junit.Assert.assertTrue(api.exchanges(auth, offset = 0).any { it.id == result.id })
        }

    private fun waitFor(text: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
