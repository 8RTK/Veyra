package com.veyra.app

import com.veyra.app.core.SessionStore
import com.veyra.app.domain.repository.*
import com.veyra.app.presentation.auth.*
import com.veyra.app.presentation.bank.DashboardViewModel
import java.math.BigDecimal
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModelsTest {
    private class FakeBank(val session: SessionStore) : BankRepository {
        var calls = 0
        var registrations = 0

        override suspend fun register(email: String, password: String) {
            registrations++
        }

        override suspend fun login(email: String, password: String, enrollmentPin: String?) {
            session.open("test-session")
        }

        override fun logout() {
            session.close()
        }

        override suspend fun overview(): BankOverview {
            calls++
            delay(10.milliseconds)
            return BankOverview(
                BankUser(1, "test@example.com"),
                listOf(BankAccount(2, "PLN", BigDecimal("12.34"))),
            )
        }
    }

    @Test
    fun registrationRequiresMatchingPinBeforeOpeningSession() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val session = SessionStore()
            val bank = FakeBank(session)
            val model = RegisterViewModel(bank)
            model.submit("test@example.com", "long-test-password")
            advanceUntilIdle()
            assertEquals(0, bank.registrations)
            model.submit("test@example.com", "long-test-password", "314159", "314159")
            advanceUntilIdle()
            assertTrue(model.state.value.complete)
            assertTrue(session.state.value.authenticated)
            assertEquals(1, bank.registrations)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun loginValidatesAndOpensSession() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val session = SessionStore()
            val model = LoginViewModel(FakeBank(session))
            model.submit("bad", "")
            assertNotNull(model.state.value.error)
            assertFalse(session.state.value.authenticated)
            model.submit("test@example.com", "password")
            advanceUntilIdle()
            assertTrue(session.state.value.authenticated)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun oldUnauthorizedResponseCannotCloseNewSession() {
        val session = SessionStore()
        session.open("old")
        val previous = session.state.value.generation
        session.open("new")
        val current = session.state.value.generation

        session.reject(previous, "old")
        session.reject(current, "old")
        assertTrue(session.state.value.authenticated)
        session.reject(current, "new")
        assertTrue(session.state.value.expired)
        assertNull(session.token())
    }

    @Test
    fun syncDuringAnActiveDashboardRequestSchedulesOneNewRead() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val session = SessionStore()
            val bank = FakeBank(session)
            val model = DashboardViewModel(bank, session)
            session.open("first")
            runCurrent()
            model.sync()
            model.sync()
            advanceUntilIdle()
            assertEquals(2, bank.calls)
            assertFalse(model.state.value.loading)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun dashboardDeduplicatesAndClearsData() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val session = SessionStore()
            val bank = FakeBank(session)
            val model = DashboardViewModel(bank, session)
            session.open("first")
            runCurrent()
            model.refresh()
            model.refresh()
            advanceUntilIdle()
            assertEquals(1, bank.calls)
            assertNotNull(model.state.value.data)
            model.refresh(staleOnly = true)
            assertEquals(1, bank.calls)
            model.logout()
            assertNull(model.state.value.data)
            runCurrent()
            session.open("second")
            advanceUntilIdle()
            assertEquals(2, bank.calls)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
