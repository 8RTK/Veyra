package com.veyra.app.data.remote

import com.veyra.app.core.SessionStore
import javax.inject.Inject
import javax.inject.Singleton
import retrofit2.HttpException

class AccountRequestFailure(val code: String, val status: Int, val retry: String?) : Exception()

@Singleton
class AccountDeviceService @Inject constructor(val api: V2Api, private val session: SessionStore) {
    suspend fun <T> call(authenticated: Boolean = true, block: suspend (String) -> T): T {
        try {
            if (!authenticated) return block("")
            return session.authorized(
                rejected = {
                    it.code() == 401 && details(it) != "password_reauthentication_failed"
                },
                block = block,
            )
        } catch (e: HttpException) {
            val code = details(e)
            throw AccountRequestFailure(code, e.code(), e.response()?.headers()?.get("Retry-After"))
        }
    }

    private fun details(error: HttpException): String =
        runCatching {
                // Session rejection and error mapping both inspect the same response.
                val body = error.response()?.errorBody()?.source()?.peek()?.readUtf8()
                parseErrorDetail(body)?.asString
            }
            .getOrNull()
            .orEmpty()
}
