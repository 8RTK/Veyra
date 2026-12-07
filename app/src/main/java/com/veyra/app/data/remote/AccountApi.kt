package com.veyra.app.data.remote

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET

data class AccountDto(
    @SerializedName("account_id") val id: Long?,
    val currency: String?,
    val balance: String?
)

interface AccountApi {
    @GET("demo/account")
    suspend fun account(): AccountDto
}
