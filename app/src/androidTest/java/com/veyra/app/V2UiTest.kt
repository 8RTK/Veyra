package com.veyra.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.*
import com.veyra.app.data.repository.FxRepository
import com.veyra.app.presentation.v2.*
import com.veyra.app.ui.theme.VeyraTheme
import java.lang.reflect.Proxy
import org.junit.Rule
import org.junit.Test

/** UI-only test; no production API or user data. */
class V2UiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun draggingTheRateChartChangesTheSelectedDate() {
        compose.setContent {
            VeyraTheme {
                com.veyra.app.presentation.fx.RateChart(
                    listOf(RatePoint("2026-12-01", "4.20"), RatePoint("2026-12-02", "4.30")),
                    "EUR",
                    "PLN",
                )
            }
        }
        val chart = compose.onNodeWithContentDescription("Wykres kursu EUR do PLN")
        val state = androidx.compose.ui.semantics.SemanticsProperties.StateDescription
        chart.assert(SemanticsMatcher.expectValue(state, "02.12.2026, 4,3000 PLN"))
        chart.performTouchInput { swipeRight() }
        chart.performTouchInput { swipeLeft() }
        chart.assert(SemanticsMatcher.expectValue(state, "01.12.2026, 4,2000 PLN"))
        chart.performMouseInput { moveTo(centerRight) }
        chart.assert(SemanticsMatcher.expectValue(state, "02.12.2026, 4,3000 PLN"))
    }

    @Test
    fun recipientTransferPreviewsDetailsAndFee() {
        val api =
            Proxy.newProxyInstance(V2Api::class.java.classLoader, arrayOf(V2Api::class.java)) {
                _,
                method,
                _ ->
                if (method.name == "transfers") emptyList<Transfer>()
                else error("Unexpected API call")
            } as V2Api
        val fx =
            Proxy.newProxyInstance(
                FxRepository::class.java.classLoader,
                arrayOf(FxRepository::class.java),
            ) { _, method, _ ->
                if (method.name == "accounts") listOf(FxAccount(1, "PLN", "100.00", "Główny"))
                else error("Unexpected API call")
            } as FxRepository
        val session = SessionStore()
        lateinit var model: AccountsViewModel
        compose.runOnUiThread {
            model = AccountsViewModel(AccountDeviceService(api, session), fx, session)
            session.open("ui-test")
        }
        compose.setContent { VeyraTheme { RecipientTransferScreen(model, 1L) {} } }
        compose.waitUntil(10000) {
            compose
                .onAllNodesWithText("Główny", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        val review = compose.onNodeWithText("Sprawdź dane przelewu")
        review.assertIsNotEnabled()
        compose
            .onNodeWithText("Imię i nazwisko lub nazwa firmy")
            .performScrollTo()
            .performTextInput("Odbiorca testowy")
        compose
            .onNodeWithText("Na rachunek · 26 cyfr")
            .performScrollTo()
            .performTextInput("74000000000000000000000001")
        compose.onNodeWithText("Kwota w PLN").performScrollTo().performTextInput("20,00")
        compose.onNodeWithText("Tytuł przelewu").performScrollTo().performTextInput("Test")
        compose.onNodeWithText("Natychmiastowy").performScrollTo().performClick()
        review.assertIsEnabled().performClick()
        compose.onNodeWithText("Podgląd przelewu").assertExists()
        compose
            .onNode(hasText("Razem · 25,00 PLN") and hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
    }

    @Test
    fun exchangeShortcutShowsOnlyTheExchangeAndUpdatesTheEstimate() {
        val repo =
            Proxy.newProxyInstance(
                FxRepository::class.java.classLoader,
                arrayOf(FxRepository::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "accounts" -> listOf(FxAccount(1, "PLN", "100.00"), FxAccount(2, "EUR", "0.00"))
                    "rates" ->
                        FxRates("2026-12-01", "A", "NBP", mapOf("PLN" to "1", "EUR" to "4"), "")
                    else -> error("Unexpected API call")
                }
            } as FxRepository
        lateinit var model: com.veyra.app.presentation.fx.FxViewModel
        compose.runOnUiThread {
            model = com.veyra.app.presentation.fx.FxViewModel(repo, SessionStore())
        }
        compose.setContent { VeyraTheme { com.veyra.app.presentation.fx.FxScreen(model, true) {} } }
        compose.waitUntil(10000) {
            compose
                .onAllNodesWithContentDescription("Kwota w PLN")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText("Historia").assertDoesNotExist()
        compose.onNodeWithText("Twoje rachunki").assertDoesNotExist()
        for (digit in "40") compose
            .onNodeWithText(digit.toString())
            .assertIsDisplayed()
            .performClick()
        compose.onNodeWithText(",").performClick()
        compose.onNodeWithText("5").performClick()
        compose.onNodeWithContentDescription("Kwota w PLN").assert(hasText("40,5"))
        repeat(2) { compose.onNodeWithContentDescription("Usuń ostatnią cyfrę").performClick() }
        compose.onNodeWithText("≈ 10,00").assertExists()
        compose.onNodeWithText("100 PLN").performClick()
        compose.onNodeWithContentDescription("Kwota w PLN").assert(hasText("100"))
        compose.onNodeWithText("≈ 25,00").assertExists()
        compose.onNodeWithText("Sprawdź wycenę").assertIsEnabled()
        compose.onNodeWithContentDescription("Odwróć wymianę").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Kwota w EUR").assertExists()
        compose.onNodeWithText("Opcje wymiany").performClick()
        compose.onNodeWithText("Wymiana cykliczna").assertIsDisplayed()
        compose.onNodeWithText("Dodaj comiesięczne przypomnienie w kalendarzu").assertIsDisplayed()
    }

    @Test
    fun accountsAndTransferConfirmation() {
        val rows =
            listOf(
                FxAccount(1, "PLN", "100.00", "Główny", true),
                FxAccount(2, "PLN", "0.00", "Wakacje", false),
                FxAccount(3, "USD", "0.00", "Dolarowy", false),
            )
        val api =
            Proxy.newProxyInstance(V2Api::class.java.classLoader, arrayOf(V2Api::class.java)) {
                _,
                method,
                _ ->
                if (method.name == "transfers") emptyList<Transfer>()
                else error("Unexpected API call")
            } as V2Api
        val fx =
            Proxy.newProxyInstance(
                FxRepository::class.java.classLoader,
                arrayOf(FxRepository::class.java),
            ) { _, method, _ ->
                if (method.name == "accounts") rows else error("Unexpected API call")
            } as FxRepository
        val session = SessionStore()
        lateinit var model: AccountsViewModel
        compose.runOnUiThread {
            model = AccountsViewModel(AccountDeviceService(api, session), fx, session)
            session.open("ui-test")
        }
        var exchange: Triple<Long, Long, String>? = null
        compose.setContent {
            VeyraTheme {
                AccountsScreen(
                    model,
                    {},
                    {},
                    exchange = { source, target, amount ->
                        exchange = Triple(source.account_id, target.account_id, amount)
                    },
                )
            }
        }
        compose.waitUntil(5000) {
            compose
                .onAllNodesWithText("Główny", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText("Przenieś środki").performClick()
        compose.waitUntil(5000) {
            compose
                .onAllNodesWithContentDescription("Kwota w PLN")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText("Wybierz rachunek").performScrollTo().performClick()
        compose.onNodeWithText("Wakacje", substring = true).performClick()
        compose.onNodeWithText("Całe saldo").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Kwota w PLN").assert(hasText("100,00"))
        repeat(6) {
            compose
                .onNodeWithContentDescription("Usuń ostatnią cyfrę")
                .performScrollTo()
                .performClick()
        }
        for (key in "12,50") compose.onNodeWithText(key.toString()).performScrollTo().performClick()
        compose.onNodeWithText("Przejdź do potwierdzenia").performClick()
        compose.onNodeWithText("Potwierdź przeniesienie").assertExists()
        compose.onNodeWithText("12,50 PLN").assertExists()
        compose.onNodeWithText("Anuluj").performClick()
        compose.onNodeWithText("Wakacje", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Dolarowy", substring = true).performClick()
        compose.onNodeWithText("Przejdź do wyceny").performClick()
        compose.runOnIdle {
            org.junit.Assert.assertEquals(Triple(1L, 3L, "12,50"), exchange)
            session.close()
        }
    }
}
