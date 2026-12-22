package com.veyra.app

import com.veyra.app.data.repository.fxError
import com.veyra.app.presentation.auth.authError
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class ApiErrorTest {
    private fun failure(body: String) =
        HttpException(Response.error<Any>(422, body.toResponseBody()))

    @Test
    fun mapsKnownExchangeErrorsBeforeHttpStatus() {
        val error = failure("""{"detail":"insufficient_funds"}""")
        assertEquals("Brak wystarczających środków.", fxError(error))
    }

    @Test
    fun invalidResponsesUseFeatureSpecificFallbacks() {
        for (body in listOf("", "not JSON", "{}", """{"detail":[{"msg":"invalid"}]}""")) {
            assertEquals(
                "Sprawdź waluty i kwotę (maksymalnie 2 miejsca po przecinku).",
                fxError(failure(body)),
            )
            assertEquals(
                "Nie udało się zapisać danych. Sprawdź formularz i spróbuj ponownie.",
                authError(failure(body)),
            )
        }
    }

    @Test
    fun limitsAuthenticationMessagesTo240Characters() {
        val message = "a".repeat(250)
        assertEquals(message.take(240), authError(failure("""{"detail":"$message"}""")))
    }
}
