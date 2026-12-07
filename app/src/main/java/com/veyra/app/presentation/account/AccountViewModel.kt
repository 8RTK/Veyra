package com.veyra.app.presentation.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.veyra.app.domain.model.DemoAccount
import com.veyra.app.domain.repository.AccountRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AccountState {
    data object Loading : AccountState
    data class Ready(val account: DemoAccount) : AccountState
    data object Error : AccountState
}

@HiltViewModel
class AccountViewModel @Inject constructor(private val repository: AccountRepository) : ViewModel() {
    private val mutableState = MutableStateFlow<AccountState>(AccountState.Loading)
    val state = mutableState.asStateFlow()
    private var fetching = false

    init { refresh() }

    fun refresh() {
        if (fetching) return
        fetching = true
        mutableState.value = AccountState.Loading
        viewModelScope.launch {
            try {
                mutableState.value = AccountState.Ready(repository.getDemoAccount())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = AccountState.Error
            } finally {
                fetching = false
            }
        }
    }
}
