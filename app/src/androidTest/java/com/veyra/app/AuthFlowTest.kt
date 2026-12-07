package com.veyra.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import java.util.UUID

/** Integration test: requires local VeyraBackend and creates two virtual test users. */
class AuthFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun registerLoginRefreshLogoutTwoUsers() {
        repeat(2) {
            val email = "veyra-test-${UUID.randomUUID()}@example.com"
            val password = UUID.randomUUID().toString()
            compose.onNodeWithText("Utwórz konto").performScrollTo().performClick()
            compose.onNodeWithText("Adres email").performTextInput(email)
            compose.onNodeWithText("Hasło", substring = false).performTextInput(password)
            compose.onNodeWithText("Utwórz konto", substring = false).performScrollTo().performClick()
            waitFor("Przejdź do logowania")
            compose.onNodeWithText("Przejdź do logowania").performScrollTo().performClick()
            compose.onNodeWithText("Adres email").performTextInput(email)
            compose.onNodeWithText("Hasło", substring = false).performTextInput(password)
            compose.onNodeWithText("Zaloguj się", substring = false).performScrollTo().performClick()
            waitFor(email)
            compose.onNodeWithText("Odśwież saldo").performScrollTo().performClick()
            compose.onNodeWithText("Profil").performClick()
            compose.onNodeWithText(email).assertExists()
            compose.onNodeWithText("Wyloguj się").performScrollTo().performClick()
            waitFor("Utwórz konto")
            compose.onNodeWithText(email).assertDoesNotExist()
        }
    }

    private fun waitFor(text: String) {
        compose.waitUntil(20_000) { compose.onAllNodesWithText(text, substring = false).fetchSemanticsNodes().isNotEmpty() }
    }
}
