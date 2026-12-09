package com.veyra.app.presentation.v2

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonParser
import com.veyra.app.core.*
import com.veyra.app.data.remote.*
import com.veyra.app.data.repository.FxRepository
import com.veyra.app.presentation.fx.parseFxAmount
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import retrofit2.HttpException
import java.util.UUID
import javax.inject.Inject

class V2Failure(val code: String, val status: Int, val retry: String?): Exception()
fun v2Message(e: Exception): String = when ((e as? V2Failure)?.code) {
    "password_reauthentication_failed" -> "Niepoprawne hasło. Sprawdź je i spróbuj ponownie."
    "pin_authentication_failed" -> "Nie udało się zalogować PIN-em. Sprawdź PIN lub zaloguj się hasłem; przypisanie może być zablokowane lub wygasłe."
    "pin_rate_limited" -> "Zbyt wiele prób. Spróbuj ponownie za ${e.retry ?: "60"} sekund."
    "account_limit_reached" -> "Osiągnięto limit 20 rachunków."
    "device_limit_reached" -> "Osiągnięto limit 5 urządzeń. Odwołaj nieużywane przypisanie."
    "device_inactive" -> "Przypisanie jest nieaktywne. Zaloguj się hasłem i przypisz urządzenie ponownie."
    "device_not_found" -> "Nie znaleziono urządzenia. Odśwież listę."
    "account_not_found" -> "Rachunek jest niedostępny. Odśwież listę."
    "insufficient_funds" -> "Brak wystarczających środków."
    "balance_limit_exceeded" -> "Przekroczono limit salda."
    "currency_mismatch" -> "Przeniesienie wymaga tej samej waluty."
    "idempotency_key_reused" -> "Klucz operacji jest już użyty. Sprawdź historię."
    "https_required" -> "Ta usługa wymaga bezpiecznego połączenia HTTPS."
    else -> if (e is V2Failure && e.status == 422) "Sprawdź dane formularza." else "Nie udało się wykonać żądania. Sprawdź połączenie i spróbuj ponownie."
}
@javax.inject.Singleton
class V2Service @Inject constructor(val api: V2Api, private val session: SessionStore) {
    suspend fun <T> call(authenticated: Boolean = true, block: suspend (String) -> T): T {
        try {
            if (!authenticated) return block("")
            return session.authorized(rejected = { it.code() == 401 && details(it) != "password_reauthentication_failed" }, block = block)
        } catch (e: HttpException) {
            val code = details(e)
            throw V2Failure(code, e.code(), e.response()?.headers()?.get("Retry-After"))
        }
    }

    private fun details(error: HttpException): String = runCatching {
        val body = error.response()?.errorBody()?.source()?.peek()?.readUtf8()
        JsonParser.parseString(body).asJsonObject["detail"].asString
    }.getOrDefault("")
}
data class PendingTransfer(val body: TransferRequest, val key: String)
data class AccountsState(val accounts: List<FxAccount> = emptyList(), val history: List<Transfer> = emptyList(), val more: Boolean = true, val busy: Boolean = false, val error: String? = null, val message: String? = null, val pending: PendingTransfer? = null, val uncertain: Boolean = false)
@HiltViewModel
class AccountsViewModel @Inject constructor(private val service: V2Service, private val fx: FxRepository, private val session: SessionStore): ViewModel() {
    private val mutable = MutableStateFlow(AccountsState()); val state = mutable.asStateFlow()
    private var offset = 0
    private var job: Job? = null
    init { viewModelScope.launch { session.state.collect { job?.cancel(); offset = 0; mutable.value = AccountsState(); if (it.authenticated) refresh() } } }
    private fun run(block: suspend () -> Unit) {
        if (state.value.busy) return
        val generation = session.state.value.generation
        mutable.update { it.copy(busy = true, error = null) }
        job = viewModelScope.launch {
            try { block() } catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (session.state.value.generation == generation) mutable.update { it.copy(error = v2Message(e)) } }
            finally { if (session.state.value.generation == generation) mutable.update { it.copy(busy = false) } }
        }
    }
    fun refresh() = run {
        val accounts = fx.accounts()
        val rows = service.call { service.api.transfers(it, 0) }
        currentCoroutineContext().ensureActive(); offset = rows.size
        mutable.update { it.copy(accounts = accounts, history = rows, more = rows.size == 20) }
    }
    fun more() = run {
        val rows = service.call { service.api.transfers(it, offset) }; currentCoroutineContext().ensureActive(); offset += rows.size
        mutable.update { it.copy(history = (it.history + rows).distinctBy { row -> row.id }, more = rows.size == 20) }
    }
    fun save(currency: String, name: String, id: Long? = null) {
        if (state.value.pending != null) return
        val cleaned = name.trim()
        if (cleaned.length !in 1..60 || cleaned.any { it.isISOControl() }) { mutable.update { it.copy(error = "Nazwa musi mieć 1–60 znaków, bez znaków sterujących.") }; return }
        run {
            val account = service.call { if (id == null) service.api.create(it, NewAccount(currency, cleaned)) else service.api.rename(it, id, RenameAccount(cleaned)) }
            currentCoroutineContext().ensureActive()
            mutable.update { it.copy(accounts = (it.accounts.filterNot { a -> a.account_id == account.account_id } + account), message = "Zapisano rachunek ${account.name ?: account.currency}.") }
        }
    }
    fun prepare(source: Long?, target: Long?, amount: String, description: String) {
        if (state.value.busy || state.value.pending != null) return
        val a = state.value.accounts.find { it.account_id == source }; val b = state.value.accounts.find { it.account_id == target }
        val parsed = parseFxAmount(amount)
        if (a == null || b == null || a.account_id == b.account_id || a.currency != b.currency || parsed == null || description.length > 200) {
            mutable.update { it.copy(error = "Wybierz dwa różne rachunki tej samej waluty, poprawną kwotę i opis do 200 znaków.") }; return
        }
        mutable.update { it.copy(pending = PendingTransfer(TransferRequest(a.account_id, b.account_id, parsed.toPlainString(), description.takeIf { d -> d.isNotBlank() }), UUID.randomUUID().toString()), error = null, message = null) }
    }
    fun dismiss() { if (!state.value.busy && !state.value.uncertain) mutable.update { it.copy(pending = null) } }
    fun confirm() {
        val pending = state.value.pending ?: return
        run {
            try {
                val result = service.call { service.api.transfer(it, pending.key, pending.body) }
                currentCoroutineContext().ensureActive()
                mutable.update { it.copy(pending = null, uncertain = false, message = "Przeniesienie zakończone. Numer: ${result.id}", history = (listOf(result) + it.history).distinctBy { row -> row.id }) }
                val accounts = fx.accounts(); currentCoroutineContext().ensureActive(); mutable.update { it.copy(accounts = accounts) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (state.value.pending == null) throw e
                val unknown = e !is V2Failure || e.status >= 500
                mutable.update { it.copy(uncertain = unknown, pending = if (unknown) pending else null, error = if (unknown) "Wynik nieznany. Sprawdź ponownie tę samą operację." else v2Message(e)) }
            }
        }
    }
}
data class PinState(val bound: Boolean = false, val busy: Boolean = false, val devices: List<DeviceStatus> = emptyList(), val error: String? = null, val message: String? = null, val lockedUntil: String? = null, val pinLength: Int? = null)
@HiltViewModel
class PinViewModel @Inject constructor(private val service: V2Service, private val vault: BindingStore, private val session: SessionStore): ViewModel() {
    private fun bindingState(message: String? = null): PinState {
        val binding = vault.read()
        return PinState(bound = binding != null, message = message, pinLength = binding?.pinLength)
    }
    private val mutable = MutableStateFlow(bindingState()); val state = mutable.asStateFlow()
    private var job: Job? = null
    init { viewModelScope.launch { session.state.collect { job?.cancel(); mutable.update { old -> bindingState(old.message) } } } }
    private fun run(block: suspend () -> Unit) {
        if (state.value.busy) return
        mutable.update { it.copy(busy = true, error = null, message = null) }
        job = viewModelScope.launch {
            try { block() } catch (e: CancellationException) { throw e }
            catch (e: Exception) { mutable.update { it.copy(error = v2Message(e)) } }
            finally {
                val binding = vault.read()
                mutable.update { it.copy(busy = false, bound = binding != null, pinLength = binding?.pinLength) }
            }
        }
    }
    fun status() = run {
        val result = service.call { service.api.status(it) }
        val binding = vault.read()
        if (binding != null && result.devices.none { it.id == binding.id && it.active }) vault.clear()
        mutable.update { it.copy(devices = result.devices, lockedUntil = result.account_locked_until) }
    }
    fun login(pin: String) {
        val binding = vault.read() ?: return
        if (pin.length != 4 && pin.length != 6 || pin.any { it !in '0'..'9' }) return
        if (binding.pinLength != null && pin.length != binding.pinLength) return
        run {
            val token = service.call(false) { service.api.login(PinLogin(binding.id, binding.secret, pin)) }
            if (binding.pinLength == null) vault.save(LocalBinding(binding.id, binding.secret, pin.length))
            session.open(token)
        }
    }
    fun configure(name: String, password: String, pin: String, confirmation: String, change: Boolean) {
        if (!pin.matches(Regex("[0-9]{6}")) || pin != confirmation || password.isEmpty() || password.length > 128 || name.trim().length !in 1..60) {
            mutable.update { it.copy(error = "Podaj nazwę, hasło i dwa identyczne PIN-y po 6 cyfr.") }; return
        }
        run {
            val binding = vault.read()
            try {
                val result = service.call { if (change) service.api.change(it, checkNotNull(binding).id, ChangePin(password, pin)) else service.api.bind(it, BindDevice(name.trim(), password, pin)) }
                try { vault.save(LocalBinding(result.device.id, result.device_secret, pin.length)) }
                catch (e: Exception) {
                    vault.clear()
                    runCatching { service.call { service.api.revoke(it, result.device.id) } }
                    mutable.update { it.copy(error = "Nie zapisano bezpiecznie przypisania. Zaloguj się hasłem i sprawdź listę urządzeń.") }; return@run
                }
                mutable.update { it.copy(message = "Zapisano PIN urządzenia.") }
                if (change) session.close(expired = true) // PIN tokens from the old version are revoked.
                else { val resultStatus = service.call { service.api.status(it) }; mutable.update { it.copy(devices = resultStatus.devices) } }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (e !is V2Failure || e.status >= 500) {
                    if (change) vault.clear()
                    mutable.update { it.copy(error = "Wynik zapisu PIN-u jest nieznany. Zaloguj się hasłem, odwołaj wpis na liście urządzeń i przypisz ponownie.") }
                } else throw e
            }
        }
    }
    fun revoke(id: String) = run {
        service.call { service.api.revoke(it, id) }
        val local = vault.read()?.id == id
        if (local) vault.clear()
        mutable.update { it.copy(devices = it.devices.filterNot { d -> d.id == id }, message = "Odwołano urządzenie.") }
        if (local) session.close()
    }
    fun reset(password: String) = run {
        service.call { service.api.reset(it, PasswordRequest(password)) }; vault.clear()
        mutable.update { it.copy(message = "Odwołano wszystkie urządzenia.") }; session.close()
    }
    fun logout() = run {
        val binding = vault.read()
        var failed = false
        try { if (binding != null) service.call { service.api.revoke(it, binding.id) } }
        catch (e: Exception) { if (e is CancellationException) throw e; failed = true }
        finally {
            vault.clear()
            if (failed) mutable.update { it.copy(message = "Dane lokalne usunięte. Odwołanie urządzenia na serwerze wymaga połączenia; sprawdź urządzenia po zalogowaniu hasłem.") }
        }
        try {
            session.logoutRemote()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            mutable.update { it.copy(message = it.message ?: "Wylogowano lokalnie. Serwer nie potwierdził zamknięcia sesji.") }
        }
    }
    fun lockDeviceSession() {
        if (session.state.value.authenticated && vault.read() != null) session.close()
    }

    fun forget() {
        job?.cancel(); vault.clear(); session.close()
        mutable.value = PinState(message = "Usunięto lokalne przypisanie. Aktywne urządzenie możesz odwołać po zalogowaniu hasłem.")
    }
}
