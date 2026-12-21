package com.veyra.app.di

import com.veyra.app.core.BindingStore
import com.veyra.app.core.DeviceVault
import com.veyra.app.data.remote.BankApi
import com.veyra.app.data.remote.FxApi
import com.veyra.app.data.remote.V2Api
import com.veyra.app.data.repository.FxRepository
import com.veyra.app.data.repository.RemoteBankRepository
import com.veyra.app.data.repository.RemoteFxRepository
import com.veyra.app.domain.repository.BankRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import retrofit2.Retrofit

@Module
@InstallIn(SingletonComponent::class)
object BankModule {
    @Provides fun bindingStore(vault: DeviceVault): BindingStore = vault

    @Provides
    @Singleton
    fun accountDeviceApi(retrofit: Retrofit): V2Api = retrofit.create(V2Api::class.java)

    @Provides @Singleton fun fxApi(retrofit: Retrofit): FxApi = retrofit.create(FxApi::class.java)

    @Provides
    @Singleton
    fun bankApi(retrofit: Retrofit): BankApi = retrofit.create(BankApi::class.java)

    @Provides fun fxRepository(impl: RemoteFxRepository): FxRepository = impl

    @Provides fun bankRepository(impl: RemoteBankRepository): BankRepository = impl
}
