package com.veyra.app.presentation.v2

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.AccountDeviceService
import com.veyra.app.data.remote.AccountRequestFailure
import com.veyra.app.data.remote.FxAccount
import com.veyra.app.data.remote.NewAccount
import com.veyra.app.data.remote.RenameAccount
import com.veyra.app.data.remote.Transfer
import com.veyra.app.data.remote.TransferRequest
import com.veyra.app.data.repository.FxRepository
import com.veyra.app.domain.model.parseTransactionAmount
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PendingTransfer(val body: TransferRequest, val key: String)

data class AccountsState(
    val accounts: List<FxAccount> = emptyList(),
    val history: List<Transfer> = emptyList(),
    val more: Boolean = true,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val pending: PendingTransfer? = null,
    val uncertain: Boolean = false,
)

@HiltViewModel
class AccountsViewModel
@Inject
constructor(
    private val service: AccountDeviceService,
    private val fx: FxRepository,
    private val session: SessionStore,
) : ViewModel() {
    private val mutable = MutableStateFlow(AccountsState())
    val state = mutable.asStateFlow()
    private var offset = 0
    private var job: Job? = null

    init {
        viewModelScope.launch {
            session.state.collect {
                job?.cancel()
                offset = 0
                mutable.value = AccountsState()
                if (it.authenticated) refresh()
            }
        }
    }

    private fun run(block: suspend () -> Unit) {
        if (state.value.busy) return
        val generation = session.state.value.generation
        mutable.update { it.copy(busy = true, error = null) }
        job =
            viewModelScope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (session.state.value.generation == generation)
                        mutable.update { it.copy(error = accountErrorMessage(e)) }
                } finally {
                    if (session.state.value.generation == generation)
                        mutable.update { it.copy(busy = false) }
                }
            }
    }

    fun refresh() = run {
        val accounts = fx.accounts()
        val rows = service.call { service.api.transfers(it, 0) }
        currentCoroutineContext().ensureActive()
        offset = rows.size
        mutable.update { it.copy(accounts = accounts, history = rows, more = rows.size == 20) }
    }

    fun more() = run {
        val rows = service.call { service.api.transfers(it, offset) }
        currentCoroutineContext().ensureActive()
        offset += rows.size
        mutable.update {
            it.copy(
                history = (it.history + rows).distinctBy { row -> row.id },
                more = rows.size == 20,
            )
        }
    }

    fun save(currency: String, name: String, id: Long? = null) {
        if (state.value.pending != null) return
        val cleaned = name.trim()
        if (cleaned.length !in 1..60 || cleaned.any { it.isISOControl() }) {
            mutable.update {
                it.copy(error = "Nazwa musi mieć 1–60 znaków, bez znaków sterujących.")
            }
            return
        }
        run {
            val account =
                service.call {
                    if (id == null) service.api.create(it, NewAccount(currency, cleaned))
                    else service.api.rename(it, id, RenameAccount(cleaned))
                }
            currentCoroutineContext().ensureActive()
            mutable.update {
                it.copy(
                    accounts =
                        (it.accounts.filterNot { a -> a.account_id == account.account_id } +
                            account),
                    message = "Zapisano rachunek ${account.name ?: account.currency}.",
                )
            }
        }
    }

    fun prepare(source: Long?, target: Long?, amount: String, description: String) {
        if (state.value.busy || state.value.pending != null) return
        val a = state.value.accounts.find { it.account_id == source }
        val b = state.value.accounts.find { it.account_id == target }
        val parsed = parseTransactionAmount(amount)
        if (
            a == null ||
                b == null ||
                a.account_id == b.account_id ||
                a.currency != b.currency ||
                parsed == null ||
                description.length > 200
        ) {
            mutable.update {
                it.copy(
                    error =
                        "Wybierz dwa różne rachunki tej samej waluty, poprawną kwotę i opis do 200 znaków."
                )
            }
            return
        }
        mutable.update {
            it.copy(
                pending =
                    PendingTransfer(
                        TransferRequest(
                            a.account_id,
                            b.account_id,
                            parsed.toPlainString(),
                            description.takeIf { d -> d.isNotBlank() },
                        ),
                        UUID.randomUUID().toString(),
                    ),
                error = null,
                message = null,
            )
        }
    }

    fun dismiss() {
        if (!state.value.busy && !state.value.uncertain) mutable.update { it.copy(pending = null) }
    }

    fun confirm() {
        val pending = state.value.pending ?: return
        run {
            try {
                val result = service.call { service.api.transfer(it, pending.key, pending.body) }
                currentCoroutineContext().ensureActive()
                mutable.update {
                    it.copy(
                        pending = null,
                        uncertain = false,
                        message = "Przeniesienie zakończone. Numer: ${result.id}",
                        history = (listOf(result) + it.history).distinctBy { row -> row.id },
                    )
                }
                val accounts = fx.accounts()
                currentCoroutineContext().ensureActive()
                mutable.update { it.copy(accounts = accounts) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (state.value.pending == null) throw e
                val unknown = e !is AccountRequestFailure || e.status >= 500
                mutable.update {
                    it.copy(
                        uncertain = unknown,
                        pending = if (unknown) pending else null,
                        error =
                            if (unknown) "Wynik nieznany. Sprawdź ponownie tę samą operację."
                            else accountErrorMessage(e),
                    )
                }
            }
        }
    }
}
