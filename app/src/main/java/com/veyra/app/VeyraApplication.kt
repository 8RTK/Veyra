package com.veyra.app

import android.app.Application
import com.veyra.app.data.local.WalletCache
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class VeyraApplication : Application() {
    @Inject lateinit var cache: WalletCache

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { cache.watchSessions() }
    }
}
