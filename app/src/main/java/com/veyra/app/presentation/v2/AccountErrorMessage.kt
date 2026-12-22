package com.veyra.app.presentation.v2

import com.veyra.app.data.remote.AccountRequestFailure

fun accountErrorMessage(e: Exception): String =
    when ((e as? AccountRequestFailure)?.code) {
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
            if (e is AccountRequestFailure && e.status == 422) "Sprawdź dane formularza."
            else "Nie udało się wykonać żądania. Sprawdź połączenie i spróbuj ponownie."
    }
