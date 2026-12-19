package com.veyra.app.presentation.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.veyra.app.BuildConfig
import com.veyra.app.data.remote.parseErrorDetail
import com.veyra.app.domain.repository.BankRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class FormState(
    val loading: Boolean = false,
    val error: String? = null,
    val complete: Boolean = false,
)

fun validateCredentials(email: String, password: String, register: Boolean): String? =
    when {
        email.length > 254 || !Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(email) ->
            "Podaj poprawny adres email."
        password.length !in (if (register) 12 else 1)..128 ->
            if (register) "Hasło musi mieć od 12 do 128 znaków."
            else "Podaj hasło (maksymalnie 128 znaków)."
        else -> null
    }

fun authError(error: Exception): String {
    if (error !is HttpException) return "Nie udało się połączyć z serwerem. Spróbuj ponownie."
    if (error.code() == 401) return "Nieprawidłowy email lub hasło."
    if (error.code() >= 500) return "Serwer jest chwilowo niedostępny. Spróbuj ponownie."
    val detail =
        runCatching { parseErrorDetail(error.response()?.errorBody()?.string()) }.getOrNull()
    return if (detail?.isJsonPrimitive == true && detail.asJsonPrimitive.isString)
        detail.asString.take(240)
    else "Nie udało się zapisać danych. Sprawdź formularz i spróbuj ponownie."
}

abstract class AuthFormViewModel(
    private val repository: BankRepository,
    private val registration: Boolean,
) : ViewModel() {
    private val mutableState = MutableStateFlow(FormState())
    val state = mutableState.asStateFlow()

    fun reset() {
        if (!mutableState.value.loading) mutableState.value = FormState()
    }

    private var pendingEnrollment: String? = null

    fun submit(email: String, password: String, pin: String = "", confirmation: String = "") {
        if (mutableState.value.loading) return
        val normalized = email.trim()
        val error = validateCredentials(normalized, password, registration)
        if (error != null) {
            mutableState.value = FormState(error = error)
            return
        }
        if (registration && (!pin.matches(Regex("[0-9]{6}")) || pin != confirmation)) {
            mutableState.value = FormState(error = "Podaj dwa identyczne PIN-y po 6 cyfr.")
            return
        }
        mutableState.value = FormState(loading = true)
        viewModelScope.launch {
            try {
                if (registration) {
                    if (pendingEnrollment != normalized) {
                        repository.register(normalized, password)
                        pendingEnrollment = normalized
                    }
                    repository.login(normalized, password, pin)
                    pendingEnrollment = null
                } else repository.login(normalized, password)
                mutableState.value = FormState(complete = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.value =
                    FormState(
                        error =
                            if (registration && pendingEnrollment == normalized)
                                "Konto utworzone. Ponów przypisanie PIN-u. " + authError(e)
                            else authError(e)
                    )
            }
        }
    }
}

@HiltViewModel
class LoginViewModel @Inject constructor(repository: BankRepository) :
    AuthFormViewModel(repository, false) {
    val hasDevLogin =
        BuildConfig.DEBUG &&
            BuildConfig.DEV_LOGIN_EMAIL.isNotBlank() &&
            BuildConfig.DEV_LOGIN_PASSWORD.isNotEmpty()

    fun loginAsTestUser() {
        if (hasDevLogin) submit(BuildConfig.DEV_LOGIN_EMAIL, BuildConfig.DEV_LOGIN_PASSWORD)
    }
}

@HiltViewModel
class RegisterViewModel @Inject constructor(repository: BankRepository) :
    AuthFormViewModel(repository, true)
