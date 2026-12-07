package com.veyra.app

import com.veyra.app.data.remote.HealthApi
import com.veyra.app.data.remote.HealthDto
import com.veyra.app.data.repository.RemoteHealthRepository
import com.veyra.app.domain.model.ServerHealth
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class HealthRepositoryTest {
    private fun repository(response: Response<HealthDto>) = RemoteHealthRepository(object : HealthApi {
        override suspend fun health() = response
    })

    @Test fun connectedRequiresHealthyDatabase() = runBlocking {
        assertEquals(ServerHealth.Ready, repository(Response.success(HealthDto("ok", "connected"))).checkHealth())
    }

    @Test fun serviceUnavailableMeansDatabaseUnavailable() = runBlocking {
        assertEquals(ServerHealth.DatabaseUnavailable,
            repository(Response.error(503, "{}".toResponseBody())).checkHealth())
    }

    @Test(expected = IOException::class)
    fun invalidSuccessIsNotReportedAsConnected(): Unit = runBlocking {
        repository(Response.success(HealthDto("degraded", "unavailable"))).checkHealth()
        Unit
    }
}
