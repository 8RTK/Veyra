package com.veyra.app.presentation.health

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.veyra.app.core.ConnectionState
import com.veyra.app.domain.model.ServerHealth
import com.veyra.app.domain.usecase.CheckServerHealth
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class HealthViewModel @Inject constructor(private val checkHealth: CheckServerHealth) :
    ViewModel() {
    private val mutableState = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val state = mutableState.asStateFlow()

    fun checkConnection() {
        if (mutableState.value == ConnectionState.Loading) return
        mutableState.value = ConnectionState.Loading
        viewModelScope.launch {
            mutableState.value =
                try {
                    when (checkHealth()) {
                        ServerHealth.Ready -> ConnectionState.Connected
                        ServerHealth.DatabaseUnavailable -> ConnectionState.DatabaseUnavailable
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    ConnectionState.Unavailable
                }
        }
    }
}
