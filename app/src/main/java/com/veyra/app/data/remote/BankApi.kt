package com.veyra.app.data.remote

import com.google.gson.annotations.SerializedName
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

class Credentials(val email: String, val password: String)

class TokenDto(
    @SerializedName("access_token") val token: String?,
    @SerializedName("token_type") val type: String?,
    @SerializedName("expires_in") val expiresIn: Long? = null,
    @SerializedName("refresh_token") val refreshToken: String? = null,
    @SerializedName("refresh_expires_in") val refreshExpiresIn: Long? = null,
)

class RefreshRequest(@SerializedName("refresh_token") val refreshToken: String)

data class UserDto(val id: Long?, val email: String?)

interface BankApi {
    @POST("auth/register") suspend fun register(@Body credentials: Credentials): UserDto

    @POST("auth/login") suspend fun login(@Body credentials: Credentials): TokenDto

    @POST("auth/refresh") suspend fun refresh(@Body request: RefreshRequest): TokenDto

    @POST("auth/logout") suspend fun logout(@Body request: RefreshRequest)

    @GET("users/me") suspend fun user(@Header("Authorization") authorization: String): UserDto

    @GET("accounts/me")
    suspend fun account(@Header("Authorization") authorization: String): AccountDto
}
