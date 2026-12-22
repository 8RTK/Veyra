package com.veyra.app

import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.BankApi
import com.veyra.app.data.remote.Credentials
import com.veyra.app.data.remote.RefreshRequest
import com.veyra.app.data.remote.TokenDto
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class SessionExpiryTest {
    private class RotationApi : BankApi {
        val refreshes = mutableListOf<String>()
        val logouts = mutableListOf<String>()
        var rejectRefresh = false

        override suspend fun register(credentials: Credentials) = error("Unexpected registration")

        override suspend fun login(credentials: Credentials) = error("Unexpected login")

        override suspend fun user(authorization: String) = error("Unexpected profile request")

        override suspend fun account(authorization: String) = error("Unexpected account request")

        override suspend fun refresh(request: RefreshRequest): TokenDto {
            refreshes += request.refreshToken
            delay(50.milliseconds)
            if (rejectRefresh) throw unauthorized()
            return TokenDto("new-access", "bearer", 10, "new-refresh", 29)
        }

        override suspend fun logout(request: RefreshRequest) {
            logouts += request.refreshToken
        }
    }

    @Test
    fun concurrentUnauthorizedCallsShareOneRotationAndLogoutUsesNewToken() = runTest {
        val api = RotationApi()
        val session = SessionStore(backgroundScope, api) { testScheduler.currentTime }
        session.open(TokenDto("old-access", "bearer", 1, "old-refresh", 30))
        val generation = session.state.value.generation
        val cacheId = session.state.value.cacheId
        val first = async {
            session.authorized { if (it == "Bearer old-access") throw unauthorized() else it }
        }
        val second = async {
            session.authorized { if (it == "Bearer old-access") throw unauthorized() else it }
        }
        assertEquals("Bearer new-access", first.await())
        assertEquals("Bearer new-access", second.await())
        assertEquals(listOf("old-refresh"), api.refreshes)
        assertEquals(generation, session.state.value.generation)
        assertEquals(cacheId, session.state.value.cacheId)
        session.logoutRemote()
        assertNull(session.state.value.cacheId)
        assertEquals(listOf("new-refresh"), api.logouts)
        assertFalse(session.state.value.authenticated)
    }

    @Test
    fun expiredAccessUsesRefreshAndRejectedRefreshEndsSession() = runTest {
        val api = RotationApi().apply { rejectRefresh = true }
        val session = SessionStore(backgroundScope, api) { testScheduler.currentTime }
        session.open(TokenDto("old-access", "bearer", 1, "old-refresh", 30))
        advanceTimeBy(1000.milliseconds)
        assertTrue(session.state.value.authenticated)
        try {
            session.authorized { error("Expired token reached protected endpoint") }
        } catch (failure: HttpException) {
            assertEquals(401, failure.code())
        }
        assertEquals(listOf("old-refresh"), api.refreshes)
        assertTrue(session.state.value.expired)
    }

    @Test
    fun queuedLogoutCannotCloseAReplacementSession() = runTest {
        val api = RotationApi()
        val session = SessionStore(backgroundScope, api) { testScheduler.currentTime }
        session.open(TokenDto("old-access", "bearer", 1, "old-refresh", 30))
        advanceTimeBy(1000.milliseconds)

        val request = async { runCatching { session.authorized { it } } }
        runCurrent()
        val logout = async { session.logoutRemote() }
        runCurrent()
        session.open(TokenDto("other-access", "bearer", 10, "other-refresh", 30))

        assertTrue(request.await().exceptionOrNull() is IllegalStateException)
        logout.await()
        assertTrue(api.logouts.isEmpty())
        assertEquals("other-access", session.token())
    }

    @Test
    fun logoutWaitsForRotationAndRevokesTheLatestRefreshToken() = runTest {
        val api = RotationApi()
        val session = SessionStore(backgroundScope, api) { testScheduler.currentTime }
        session.open(TokenDto("old-access", "bearer", 1, "old-refresh", 30))
        advanceTimeBy(1000.milliseconds)

        val request = async { session.authorized { it } }
        runCurrent()
        session.logoutRemote()

        assertEquals("Bearer new-access", request.await())
        assertEquals(listOf("new-refresh"), api.logouts)
        assertFalse(session.state.value.authenticated)
    }

    @Test
    fun lateRefreshRejectionCannotExpireAReplacementSessionWithTheSameAccessToken() = runTest {
        val api = RotationApi().apply { rejectRefresh = true }
        val session = SessionStore(backgroundScope, api) { testScheduler.currentTime }
        session.open(TokenDto("access", "bearer", 1, "old-refresh", 30))
        advanceTimeBy(1000.milliseconds)

        val request = async { runCatching { session.authorized { it } } }
        runCurrent()
        session.open(TokenDto("access", "bearer", 10, "other-refresh", 30))

        assertTrue(request.await().exceptionOrNull() is HttpException)
        assertEquals("access", session.token())
        assertFalse(session.state.value.expired)
    }

    @Test
    fun expiresWithoutNetworkRequest() = runTest {
        val session = SessionStore(backgroundScope) { testScheduler.currentTime }
        session.open("token", 2)
        advanceTimeBy(1999.milliseconds)
        assertTrue(session.state.value.authenticated)
        advanceTimeBy(1.milliseconds)
        runCurrent()
        assertTrue(session.state.value.expired)
        assertNull(session.token())
    }

    @Test
    fun replacedSessionSurvivesOldDeadline() = runTest {
        val session = SessionStore(backgroundScope) { testScheduler.currentTime }
        session.open("old", 1)
        session.open("new", 3)
        advanceTimeBy(1000.milliseconds)
        runCurrent()
        assertEquals("new", session.token())
        session.close()
        advanceTimeBy(4000.milliseconds)
        assertFalse(session.state.value.expired)
    }

    @Test
    fun checksDeadlineEvenWhenTimerHasNotRun() = runTest {
        var clock = 0L
        val session = SessionStore(backgroundScope) { clock }
        session.open("token", 1)
        clock = 1000
        assertNull(session.token())
        assertTrue(session.state.value.expired)
    }

    @Test
    fun rejectsInvalidLifetime() = runTest {
        val session = SessionStore(backgroundScope) { 0L }
        for (lifetime in listOf(0L, -1L, Long.MAX_VALUE)) {
            assertThrows(IllegalArgumentException::class.java) { session.open("token", lifetime) }
        }
        assertFalse(session.state.value.authenticated)
    }

    private companion object {
        fun unauthorized() = HttpException(Response.error<Any>(401, "".toResponseBody()))
    }
}
