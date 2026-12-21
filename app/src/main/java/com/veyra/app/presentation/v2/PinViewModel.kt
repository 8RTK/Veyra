package com.veyra.app.presentation.v2

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.veyra.app.core.BindingStore
import com.veyra.app.core.LocalBinding
import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.AccountDeviceService
import com.veyra.app.data.remote.AccountRequestFailure
import com.veyra.app.data.remote.BindDevice
import com.veyra.app.data.remote.ChangePin
import com.veyra.app.data.remote.DeviceStatus
import com.veyra.app.data.remote.PasswordRequest
import com.veyra.app.data.remote.PinLogin
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PinState(
    val bound: Boolean = false,
    val busy: Boolean = false,
    val devices: List<DeviceStatus> = emptyList(),
    val error: String? = null,
    val message: String? = null,
    val lockedUntil: String? = null,
    val pinLength: Int? = null,
)

@HiltViewModel
class PinViewModel
@Inject
constructor(
    private val service: AccountDeviceService,
    private val vault: BindingStore,
    private val session: SessionStore,
) : ViewModel() {
    private fun bindingState(message: String? = null): PinState {
        val binding = vault.read()
        return PinState(bound = binding != null, message = message, pinLength = binding?.pinLength)
    }

    private val mutable = MutableStateFlow(bindingState())
    val state = mutable.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            session.state.collect {
                job?.cancel()
                mutable.update { old -> bindingState(old.message) }
            }
        }
    }

    private fun run(block: suspend () -> Unit) {
        if (state.value.busy) return
        mutable.update { it.copy(busy = true, error = null, message = null) }
        job =
            viewModelScope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutable.update { it.copy(error = accountErrorMessage(e)) }
                } finally {
                    val binding = vault.read()
                    mutable.update {
                        it.copy(
                            busy = false,
                            bound = binding != null,
                            pinLength = binding?.pinLength,
                        )
                    }
                }
            }
    }

    fun status() = run {
        val result = service.call { service.api.status(it) }
        val binding = vault.read()
        if (binding != null && result.devices.none { it.id == binding.id && it.active })
            vault.clear()
        mutable.update {
            it.copy(devices = result.devices, lockedUntil = result.account_locked_until)
        }
    }

    fun login(pin: String) {
        val binding = vault.read() ?: return
        if (pin.length != 4 && pin.length != 6 || pin.any { it !in '0'..'9' }) return
        if (binding.pinLength != null && pin.length != binding.pinLength) return
        run {
            val token =
                service.call(false) { service.api.login(PinLogin(binding.id, binding.secret, pin)) }
            if (binding.pinLength == null)
                vault.save(LocalBinding(binding.id, binding.secret, pin.length))
            session.open(token)
        }
    }

    fun configure(
        name: String,
        password: String,
        pin: String,
        confirmation: String,
        change: Boolean,
    ) {
        if (
            !pin.matches(Regex("[0-9]{6}")) ||
                pin != confirmation ||
                password.isEmpty() ||
                password.length > 128 ||
                name.trim().length !in 1..60
        ) {
            mutable.update {
                it.copy(error = "Podaj nazwę, hasło i dwa identyczne PIN-y po 6 cyfr.")
            }
            return
        }
        run {
            val binding = vault.read()
            try {
                val result =
                    service.call {
                        if (change)
                            service.api.change(
                                it,
                                checkNotNull(binding).id,
                                ChangePin(password, pin),
                            )
                        else service.api.bind(it, BindDevice(name.trim(), password, pin))
                    }
                try {
                    vault.save(LocalBinding(result.device.id, result.device_secret, pin.length))
                } catch (e: Exception) {
                    vault.clear()
                    runCatching { service.call { service.api.revoke(it, result.device.id) } }
                    mutable.update {
                        it.copy(
                            error =
                                "Nie zapisano bezpiecznie przypisania. Zaloguj się hasłem i sprawdź listę urządzeń."
                        )
                    }
                    return@run
                }
                mutable.update { it.copy(message = "Zapisano PIN urządzenia.") }
                if (change)
                    session.close(expired = true) // PIN tokens from the old version are revoked.
                else {
                    val resultStatus = service.call { service.api.status(it) }
                    mutable.update { it.copy(devices = resultStatus.devices) }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (e !is AccountRequestFailure || e.status >= 500) {
                    if (change) vault.clear()
                    mutable.update {
                        it.copy(
                            error =
                                "Wynik zapisu PIN-u jest nieznany. Zaloguj się hasłem, odwołaj wpis na liście urządzeń i przypisz ponownie."
                        )
                    }
                } else throw e
            }
        }
    }

    fun revoke(id: String) = run {
        service.call { service.api.revoke(it, id) }
        val local = vault.read()?.id == id
        if (local) vault.clear()
        mutable.update {
            it.copy(
                devices = it.devices.filterNot { d -> d.id == id },
                message = "Odwołano urządzenie.",
            )
        }
        if (local) session.close()
    }

    fun reset(password: String) = run {
        service.call { service.api.reset(it, PasswordRequest(password)) }
        vault.clear()
        mutable.update { it.copy(message = "Odwołano wszystkie urządzenia.") }
        session.close()
    }

    fun logout() = run {
        val binding = vault.read()
        var failed = false
        try {
            if (binding != null) service.call { service.api.revoke(it, binding.id) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            failed = true
        } finally {
            vault.clear()
            if (failed)
                mutable.update {
                    it.copy(
                        message =
                            "Dane lokalne usunięte. Odwołanie urządzenia na serwerze wymaga połączenia; sprawdź urządzenia po zalogowaniu hasłem."
                    )
                }
        }
        try {
            session.logoutRemote()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            mutable.update {
                it.copy(
                    message =
                        it.message
                            ?: "Wylogowano lokalnie. Serwer nie potwierdził zamknięcia sesji."
                )
            }
        }
    }

    fun lockDeviceSession() {
        if (session.state.value.authenticated && vault.read() != null) session.close()
    }

    fun forget() {
        job?.cancel()
        vault.clear()
        session.close()
        mutable.value =
            PinState(
                message =
                    "Usunięto lokalne przypisanie. Aktywne urządzenie możesz odwołać po zalogowaniu hasłem."
            )
    }
}
