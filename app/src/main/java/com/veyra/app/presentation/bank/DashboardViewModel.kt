package com.veyra.app.presentation.bank

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.veyra.app.core.SessionStore
import com.veyra.app.domain.repository.BankOverview
import com.veyra.app.domain.repository.BankRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DashboardState(
    val data: BankOverview? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class DashboardViewModel
@Inject
constructor(private val repository: BankRepository, private val session: SessionStore) :
    ViewModel() {
    val sessionState = session.state
    private val mutableState = MutableStateFlow(DashboardState())
    val state = mutableState.asStateFlow()
    private var request: Job? = null
    private var updatedAt = 0L
    private var refreshPending = false

    init {
        viewModelScope.launch {
            session.state.collect {
                request?.cancel()
                request = null
                updatedAt = 0
                refreshPending = false
                mutableState.value = DashboardState()
                if (it.authenticated) refresh()
            }
        }
    }

    // A transfer or reconnect may occur while the old balances are still in flight.
    fun sync() {
        if (request?.isActive == true) refreshPending = true else refresh()
    }

    fun refresh(staleOnly: Boolean = false) {
        session.expireIfNeeded()
        if (!session.state.value.authenticated || request?.isActive == true) return
        if (staleOnly && updatedAt != 0L && System.nanoTime() - updatedAt < 30_000_000_000L) return
        val generation = session.state.value.generation
        mutableState.value = mutableState.value.copy(loading = true, error = null)
        request =
            viewModelScope.launch {
                try {
                    val result = repository.overview()
                    if (session.state.value.generation == generation) {
                        updatedAt = if (result.cachedAt == null) System.nanoTime() else 0L
                        mutableState.value = DashboardState(data = result)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    if (session.state.value.generation == generation)
                        mutableState.value =
                            mutableState.value.copy(
                                loading = false,
                                error = "Nie udało się odświeżyć danych. Spróbuj ponownie.",
                            )
                } finally {
                    if (session.state.value.generation == generation && refreshPending) {
                        refreshPending = false
                        request = null
                        refresh()
                    }
                }
            }
    }

    fun logout() {
        repository.logout()
        mutableState.value = DashboardState()
    }
}
