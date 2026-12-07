package com.veyra.app.di
import com.veyra.app.BuildConfig
import com.veyra.app.data.remote.HealthApi
import com.veyra.app.data.repository.RemoteHealthRepository
import com.veyra.app.domain.repository.HealthRepository
import com.veyra.app.domain.usecase.CheckServerHealth
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides @Singleton
    fun accountRepository(client: OkHttpClient): com.veyra.app.domain.repository.AccountRepository =
        com.veyra.app.data.repository.RemoteAccountRepository(
            Retrofit.Builder().baseUrl(BuildConfig.API_BASE_URL).client(client)
                .addConverterFactory(GsonConverterFactory.create()).build()
                .create(com.veyra.app.data.remote.AccountApi::class.java)
        )
    @Provides @Singleton
    fun client(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS).build()
    @Provides @Singleton
    fun api(client: OkHttpClient): HealthApi = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL).client(client)
        .addConverterFactory(GsonConverterFactory.create()).build().create(HealthApi::class.java)
    @Provides @Singleton
    fun repository(api: HealthApi): HealthRepository = RemoteHealthRepository(api)
    @Provides
    fun checkHealth(repository: HealthRepository) = CheckServerHealth(repository)
}
