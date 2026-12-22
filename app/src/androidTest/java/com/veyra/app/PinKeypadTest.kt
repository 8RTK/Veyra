package com.veyra.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.veyra.app.presentation.v2.PinKeypad
import com.veyra.app.presentation.v2.PinState
import com.veyra.app.ui.theme.VeyraTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PinKeypadTest {
    @get:Rule val compose = createComposeRule()
    private val submissions = mutableListOf<String>()

    private fun show(length: Int?) {
        compose.setContent {
            VeyraTheme { PinKeypad(PinState(pinLength = length), { submissions.add(it) }, {}, {}) }
        }
        compose.mainClock.autoAdvance = false
    }

    @Test fun cancellingUserSwitchPreservesBindingAndOffersPasswordLogin() {
        var forgotten = false
        var passwordRequested = false
        compose.setContent {
            VeyraTheme {
                PinKeypad(
                    state = PinState(pinLength = 6),
                    login = { error("Unexpected PIN submission") },
                    passwordLogin = { passwordRequested = true },
                    forget = { forgotten = true }
                )
            }
        }
        compose.onNodeWithText("Zmień użytkownika").performScrollTo().performClick()
        compose.onNodeWithText("Anuluj").performClick()
        compose.onNodeWithText("Nie pamiętam PIN-u").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(false, forgotten)
            assertEquals(true, passwordRequested)
        }
    }

    private fun enter(digits: String) {
        for (digit in digits) {
            compose.onNodeWithText(digit.toString()).performClick()
            compose.mainClock.advanceTimeByFrame()
        }
    }

    @Test fun fourDigitsSubmitImmediatelyAndSupportCorrection() {
        show(4)
        enter("129")
        compose.onNodeWithContentDescription("Usuń ostatnią cyfrę").performClick()
        enter("34")
        assertEquals(listOf("1234"), submissions)
    }

    @Test fun continuingToSixDigitsSendsOnlyOneAttempt() {
        show(6)
        enter("1234")
        compose.mainClock.advanceTimeBy(5000)
        assertEquals(emptyList<String>(), submissions)
        enter("5")
        compose.mainClock.advanceTimeBy(5000)
        assertEquals(emptyList<String>(), submissions)
        enter("6")
        assertEquals(listOf("123456"), submissions)
    }

    @Test fun legacyBindingWaitsForChosenLength() {
        show(null)
        compose.onNodeWithText("3").assertIsNotEnabled()
        compose.onNodeWithText("4 cyfry").performClick()
        compose.mainClock.advanceTimeByFrame()
        enter("1234")
        assertEquals(listOf("1234"), submissions)
    }
}
