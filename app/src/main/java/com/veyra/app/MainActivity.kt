package com.veyra.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.veyra.app.presentation.auth.LoginViewModel
import com.veyra.app.presentation.auth.RegisterViewModel
import com.veyra.app.presentation.bank.BankApp
import com.veyra.app.presentation.bank.DashboardViewModel
import com.veyra.app.presentation.bank.TransactionHistoryViewModel
import com.veyra.app.presentation.fx.FxViewModel
import com.veyra.app.presentation.v2.AccountsViewModel
import com.veyra.app.presentation.v2.PinViewModel
import com.veyra.app.ui.theme.VeyraTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val login: LoginViewModel by viewModels()
    private val register: RegisterViewModel by viewModels()
    private val dashboard: DashboardViewModel by viewModels()
    private val fx: FxViewModel by viewModels()
    private val accounts: AccountsViewModel by viewModels()
    private val pin: PinViewModel by viewModels()
    private val history: TransactionHistoryViewModel by viewModels()

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) pin.lockDeviceSession()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val barStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        setContent {
            VeyraTheme {
                BankApp(
                    login = login,
                    register = register,
                    dashboard = dashboard,
                    fx = fx,
                    accounts = accounts,
                    pin = pin,
                    history = history,
                )
            }
        }
    }
}
