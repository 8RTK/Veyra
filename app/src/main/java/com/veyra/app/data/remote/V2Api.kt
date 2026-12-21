package com.veyra.app.data.remote

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

data class NewAccount(val currency: String, val name: String)

data class RenameAccount(val name: String)

data class TransferRequest(
    val source_account_id: Long,
    val target_account_id: Long,
    val amount: String,
    val description: String? = null,
)

data class Transfer(
    val id: String,
    val source_account_id: Long,
    val target_account_id: Long,
    val currency: String,
    val amount: String,
    val description: String?,
    val source_balance_after: String,
    val target_balance_after: String,
    val created_at: String,
)

data class TransactionRow(
    val id: String,
    val type: String,
    val created_at: String,
    val description: String?,
    val source_account_id: Long,
    val target_account_id: Long,
    val source_currency: String,
    val target_currency: String,
    val source_amount: String,
    val target_amount: String,
)

data class TransactionPage(val items: List<TransactionRow>, val next_cursor: String?)

data class DeviceStatus(
    val id: String,
    val name: String,
    val created_at: String,
    val expires_at: String,
    val revoked_at: String?,
    val locked_until: String?,
    val active: Boolean,
)

data class DeviceSecret(val device: DeviceStatus, val device_secret: String)

data class PinStatus(val devices: List<DeviceStatus>, val account_locked_until: String?)

class BindDevice(val name: String, val password: String, val pin: String)

class ChangePin(val password: String, val pin: String)

class PasswordRequest(val password: String)

class PinLogin(val device_id: String, val device_secret: String, val pin: String)

interface V2Api {
    @GET("transactions")
    suspend fun transactions(
        @Header("Authorization") auth: String,
        @Query("type") type: String?,
        @Query("account_id") accountId: Long?,
        @Query("currency") currency: String?,
        @Query("from_at") from: String?,
        @Query("to_at") to: String?,
        @Query("q") search: String?,
        @Query("limit") limit: Int,
        @Query("cursor") cursor: String?,
    ): TransactionPage

    @POST("accounts")
    suspend fun create(@Header("Authorization") auth: String, @Body body: NewAccount): FxAccount

    @PATCH("accounts/{id}")
    suspend fun rename(
        @Header("Authorization") auth: String,
        @Path("id") id: Long,
        @Body body: RenameAccount,
    ): FxAccount

    @POST("accounts/transfers")
    suspend fun transfer(
        @Header("Authorization") auth: String,
        @Header("Idempotency-Key") key: String,
        @Body body: TransferRequest,
    ): Transfer

    @GET("accounts/transfers")
    suspend fun transfers(
        @Header("Authorization") auth: String,
        @Query("offset") offset: Int,
        @Query("limit") limit: Int = 20,
    ): List<Transfer>

    @POST("auth/pin/demo-device")
    suspend fun bindDemo(
        @Header("Authorization") auth: String,
        @Body body: PasswordRequest,
    ): DeviceSecret

    @POST("auth/pin/devices")
    suspend fun bind(@Header("Authorization") auth: String, @Body body: BindDevice): DeviceSecret

    @POST("auth/pin/login") suspend fun login(@Body body: PinLogin): TokenDto

    @GET("auth/pin/status") suspend fun status(@Header("Authorization") auth: String): PinStatus

    @PUT("auth/pin/devices/{id}/pin")
    suspend fun change(
        @Header("Authorization") auth: String,
        @Path("id") id: String,
        @Body body: ChangePin,
    ): DeviceSecret

    @DELETE("auth/pin/devices/{id}")
    suspend fun revoke(@Header("Authorization") auth: String, @Path("id") id: String)

    @POST("auth/pin/reset")
    suspend fun reset(@Header("Authorization") auth: String, @Body body: PasswordRequest)
}
