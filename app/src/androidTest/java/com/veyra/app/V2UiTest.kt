package com.veyra.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.*
import com.veyra.app.data.repository.FxRepository
import com.veyra.app.presentation.v2.*
import com.veyra.app.ui.theme.VeyraTheme
import org.junit.Rule
import org.junit.Test
import java.lang.reflect.Proxy

/** UI-only test; no production API or user data. */
class V2UiTest {
    @get:Rule val compose = createComposeRule()
    @Test fun accountsAndTransferConfirmation() {
        val rows = listOf(
            FxAccount(1, "PLN", "100.00", "Główny", true),
            FxAccount(2, "PLN", "0.00", "Wakacje", false),
            FxAccount(3, "USD", "0.00", "Dolarowy", false)
        )
        val api = Proxy.newProxyInstance(V2Api::class.java.classLoader, arrayOf(V2Api::class.java)) { _, method, _ ->
            if (method.name == "transfers") emptyList<Transfer>() else error("Unexpected API call")
        } as V2Api
        val fx = Proxy.newProxyInstance(FxRepository::class.java.classLoader, arrayOf(FxRepository::class.java)) { _, method, _ ->
            if (method.name == "accounts") rows else error("Unexpected API call")
        } as FxRepository
        val session = SessionStore()
        lateinit var model: AccountsViewModel
        compose.runOnUiThread { model = AccountsViewModel(V2Service(api, session), fx, session); session.open("ui-test") }
        var exchange: Triple<Long, Long, String>? = null
        compose.setContent {
            VeyraTheme {
                AccountsScreen(model, {}, {}, exchange = { source, target, amount ->
                    exchange = Triple(source.account_id, target.account_id, amount)
                })
            }
        }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Główny", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Przenieś").performClick()
        compose.onAllNodesWithText("Wybierz rachunek")[0].performScrollTo().performClick()
        compose.onNodeWithText("Główny", substring = true).performClick()
        compose.onNodeWithText("Wybierz rachunek").performScrollTo().performClick()
        compose.onNodeWithText("Wakacje", substring = true).performClick()
        compose.onNodeWithText("Kwota w PLN").performScrollTo().performTextInput("12,50")
        compose.onNodeWithText("Przejdź do potwierdzenia").performScrollTo().performClick()
        compose.onNodeWithText("Potwierdź przeniesienie").assertExists()
        compose.onNodeWithText("12,50 PLN").assertExists()
        compose.onNodeWithText("Anuluj").performClick()
        compose.onNodeWithText("Wakacje", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Dolarowy", substring = true).performClick()
        compose.onNodeWithText("Przejdź do wyceny").performScrollTo().performClick()
        compose.runOnIdle {
            org.junit.Assert.assertEquals(Triple(1L, 3L, "12,50"), exchange)
            session.close()
        }
    }
}
