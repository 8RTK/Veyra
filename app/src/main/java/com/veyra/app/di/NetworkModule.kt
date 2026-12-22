package com.veyra.app.di

import com.veyra.app.BuildConfig
import com.veyra.app.data.remote.AccountApi
import com.veyra.app.data.remote.HealthApi
import com.veyra.app.data.repository.RemoteAccountRepository
import com.veyra.app.data.repository.RemoteHealthRepository
import com.veyra.app.domain.repository.AccountRepository
import com.veyra.app.domain.repository.HealthRepository
import com.veyra.app.domain.usecase.CheckServerHealth
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun client(): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .build()

    @Provides
    @Singleton
    fun retrofit(client: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

    @Provides
    @Singleton
    fun accountRepository(retrofit: Retrofit): AccountRepository =
        RemoteAccountRepository(retrofit.create(AccountApi::class.java))

    @Provides
    @Singleton
    fun healthApi(retrofit: Retrofit): HealthApi = retrofit.create(HealthApi::class.java)

    @Provides
    @Singleton
    fun healthRepository(api: HealthApi): HealthRepository = RemoteHealthRepository(api)

    @Provides fun checkHealth(repository: HealthRepository) = CheckServerHealth(repository)
}
