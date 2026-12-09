package com.veyra.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.veyra.app.ui.theme.VeyraTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val login: com.veyra.app.presentation.auth.LoginViewModel by viewModels()
    private val register: com.veyra.app.presentation.auth.RegisterViewModel by viewModels()
    private val dashboard: com.veyra.app.presentation.bank.DashboardViewModel by viewModels()
    private val fx: com.veyra.app.presentation.fx.FxViewModel by viewModels()
    private val accounts: com.veyra.app.presentation.v2.AccountsViewModel by viewModels()
    private val pin: com.veyra.app.presentation.v2.PinViewModel by viewModels()
    private val history: com.veyra.app.presentation.bank.TransactionHistoryViewModel by viewModels()
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) pin.lockDeviceSession()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent { VeyraTheme { com.veyra.app.presentation.bank.BankApp(login, register, dashboard, fx, accounts, pin, history) } }
    }
}
