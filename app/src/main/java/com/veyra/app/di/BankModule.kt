package com.veyra.app.di

import com.veyra.app.BuildConfig
import com.veyra.app.data.remote.BankApi
import com.veyra.app.data.repository.RemoteBankRepository
import com.veyra.app.domain.repository.BankRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object BankModule {
    @Provides fun bindingStore(vault: com.veyra.app.core.DeviceVault): com.veyra.app.core.BindingStore = vault

    @Provides @Singleton fun v2Api(client: OkHttpClient): com.veyra.app.data.remote.V2Api =
        Retrofit.Builder().baseUrl(BuildConfig.API_BASE_URL).client(client).addConverterFactory(GsonConverterFactory.create()).build().create(com.veyra.app.data.remote.V2Api::class.java)

    @Provides @Singleton fun fxApi(client: OkHttpClient): com.veyra.app.data.remote.FxApi =
        Retrofit.Builder().baseUrl(BuildConfig.API_BASE_URL).client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(com.veyra.app.data.remote.FxApi::class.java)
    @Provides fun fxRepository(impl: com.veyra.app.data.repository.RemoteFxRepository): com.veyra.app.data.repository.FxRepository = impl
    @Provides @Singleton fun api(client: OkHttpClient): BankApi =
        Retrofit.Builder().baseUrl(BuildConfig.API_BASE_URL).client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(BankApi::class.java)
    @Provides fun repository(impl: RemoteBankRepository): BankRepository = impl
}
