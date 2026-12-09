package com.veyra.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.veyra.app.domain.repository.BankAccount
import com.veyra.app.presentation.bank.AccountCarousel
import com.veyra.app.ui.theme.VeyraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

class AccountCarouselTest {
    @get:Rule val compose = createComposeRule()

    @Test fun sameCurrencyAccountsHaveSeparatePagesFollowedByAddAction() {
        val accounts = listOf(
            BankAccount(8, "EUR", BigDecimal.TEN, "Podróże"),
            BankAccount(12, "EUR", BigDecimal.ONE, "Oszczędności")
        )
        var adding = false
        compose.setContent {
            VeyraTheme {
                var index by remember { mutableIntStateOf(0) }
                AccountCarousel(accounts, index, { index = it }, false) { adding = true }
            }
        }
        compose.onNodeWithText("Podróże").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(1)
        compose.onNodeWithText("Oszczędności").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        compose.onNodeWithText("Dodaj rachunek walutowy").performClick()
        compose.runOnIdle { assertTrue(adding) }
    }
}
