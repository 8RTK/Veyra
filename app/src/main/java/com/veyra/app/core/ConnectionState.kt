package com.veyra.app.core
sealed interface ConnectionState {
    data object Idle : ConnectionState

    data object Loading : ConnectionState

    data object Connected : ConnectionState

    data object DatabaseUnavailable : ConnectionState

    data object Unavailable : ConnectionState
}
