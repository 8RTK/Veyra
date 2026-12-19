package com.veyra.app.presentation.v2

import com.veyra.app.core.*
import com.veyra.app.data.remote.V2Api
import com.veyra.app.data.remote.parseErrorDetail
import javax.inject.Inject
import retrofit2.HttpException

class V2Failure(val code: String, val status: Int, val retry: String?) : Exception()

fun v2Message(e: Exception): String =
    when ((e as? V2Failure)?.code) {
        "password_reauthentication_failed" -> "Niepoprawne hasło. Sprawdź je i spróbuj ponownie."
        "pin_authentication_failed" ->
            "Nie udało się zalogować PIN-em. Sprawdź PIN lub zaloguj się hasłem; przypisanie może być zablokowane lub wygasłe."
        "pin_rate_limited" -> "Zbyt wiele prób. Spróbuj ponownie za ${e.retry ?: "60"} sekund."
        "account_limit_reached" -> "Osiągnięto limit 20 rachunków."
        "device_limit_reached" -> "Osiągnięto limit 5 urządzeń. Odwołaj nieużywane przypisanie."
        "device_inactive" ->
            "Przypisanie jest nieaktywne. Zaloguj się hasłem i przypisz urządzenie ponownie."
        "device_not_found" -> "Nie znaleziono urządzenia. Odśwież listę."
        "account_not_found" -> "Rachunek jest niedostępny. Odśwież listę."
        "insufficient_funds" -> "Brak wystarczających środków."
        "balance_limit_exceeded" -> "Przekroczono limit salda."
        "currency_mismatch" -> "Przeniesienie wymaga tej samej waluty."
        "idempotency_key_reused" -> "Klucz operacji jest już użyty. Sprawdź historię."
        "https_required" -> "Ta usługa wymaga bezpiecznego połączenia HTTPS."
        else ->
            if (e is V2Failure && e.status == 422) "Sprawdź dane formularza."
            else "Nie udało się wykonać żądania. Sprawdź połączenie i spróbuj ponownie."
    }

@javax.inject.Singleton
class V2Service @Inject constructor(val api: V2Api, private val session: SessionStore) {
    suspend fun <T> call(authenticated: Boolean = true, block: suspend (String) -> T): T {
        try {
            if (!authenticated) return block("")
            return session.authorized(
                rejected = {
                    it.code() == 401 && details(it) != "password_reauthentication_failed"
                },
                block = block,
            )
        } catch (e: HttpException) {
            val code = details(e)
            throw V2Failure(code, e.code(), e.response()?.headers()?.get("Retry-After"))
        }
    }

    private fun details(error: HttpException): String =
        runCatching {
                // Session rejection and error mapping both inspect the same response.
                val body = error.response()?.errorBody()?.source()?.peek()?.readUtf8()
                parseErrorDetail(body)?.asString
            }
            .getOrNull()
            .orEmpty()
}
