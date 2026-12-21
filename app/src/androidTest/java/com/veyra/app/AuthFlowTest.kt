package com.veyra.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.util.UUID
import org.junit.Rule
import org.junit.Test

/** Integration test: requires local VeyraBackend and creates two virtual test users. */
class AuthFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun registerLoginRefreshLogoutTwoUsers() {
        if (compose.onAllNodesWithText("Witaj ponownie").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Nie pamiętam PIN-u").performScrollTo().performClick()
            compose.onNodeWithText("Nie masz konta? Utwórz konto").performScrollTo().performClick()
        }
        repeat(2) {
            val email = "veyra-test-${UUID.randomUUID()}@example.com"
            val password = UUID.randomUUID().toString()
            if (compose.onAllNodesWithText("Rejestracja").fetchSemanticsNodes().isEmpty()) {
                compose.onNodeWithText("Utwórz konto").performScrollTo().performClick()
            }
            compose.onNodeWithText("Adres email").performTextInput(email)
            compose.onNodeWithText("Hasło", substring = false).performTextInput(password)
            compose.onNodeWithText("PIN urządzenia").performScrollTo().performTextInput("314159")
            compose.onNodeWithText("Powtórz PIN").performScrollTo().performTextInput("314159")
            compose
                .onNodeWithText("Utwórz konto", substring = false)
                .performScrollTo()
                .performClick()
            waitFor("Portfel")
            compose.onNodeWithText("Ostatnie operacje").performScrollTo().assertExists()
            compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            waitFor("Witaj ponownie")
            for (digit in "314159") compose
                .onNodeWithText(digit.toString())
                .performScrollTo()
                .performClick()
            waitFor("Portfel")
            compose.onNodeWithText("Menu").performClick()
            compose.onNodeWithText("Dane osobowe").performClick()
            waitFor(email)
            compose.onNodeWithText("Menu").performClick()
            compose.onNodeWithText("Wyloguj się").performScrollTo().performClick()
            compose.onNode(hasText("Wyloguj się") and hasAnyAncestor(isDialog())).performClick()
            waitFor("Utwórz konto")
            compose.onNodeWithText(email).assertDoesNotExist()
        }
    }

    private fun waitFor(text: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithText(text, substring = false).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
