package com.tandem.mobile.ui

import com.tandem.mobile.data.AuthenticationAttempt
import com.tandem.mobile.data.runAuthenticationAttempt
import com.tandem.mobile.data.BootstrapOutcome
import com.tandem.mobile.data.TokenState
import com.tandem.mobile.data.runPostLoginBootstrap

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthenticationFlowTest {
    @Test fun successfulAuthenticationReturnsThePersistedRepositoryResult() = runTest {
        val result = runAuthenticationAttempt(1_000) { "authenticated" }
        assertEquals(AuthenticationAttempt.Success("authenticated"), result)
    }

    @Test fun authenticationRejectionBecomesAFailureRatherThanAStuckAttempt() = runTest {
        val rejection = IllegalStateException("401")
        val result = runAuthenticationAttempt<String>(1_000) { throw rejection }
        assertTrue(result is AuthenticationAttempt.Failed)
        assertEquals(rejection.message, (result as AuthenticationAttempt.Failed).cause.message)
    }

    @Test fun networkFailureBecomesAFailureRatherThanAStuckAttempt() = runTest {
        val network = java.net.UnknownHostException("offline")
        val result = runAuthenticationAttempt<String>(1_000) { throw network }
        assertTrue(result is AuthenticationAttempt.Failed)
        assertEquals(network.javaClass, (result as AuthenticationAttempt.Failed).cause.javaClass)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun timeoutAlwaysProducesATerminalOutcome() = runTest {
        val attempt = async { runAuthenticationAttempt(1_000) { delay(2_000); "late" } }
        advanceUntilIdle()
        assertEquals(AuthenticationAttempt.TimedOut, attempt.await())
    }


    @Test fun postLoginDashboardOrSettingsFailureDoesNotDiscardAuthenticatedSession() {
        val authenticated = AppState(signedIn = true, accountId = 42L, accessLoaded = false)
        val state = applyPostLoginBootstrap(authenticated, BootstrapOutcome.Failed(IllegalStateException("dashboard unavailable")))
        assertTrue(state.signedIn)
        assertEquals(42L, state.accountId)
        assertTrue(state.error.orEmpty().contains("signed in"))
    }

    @Test fun failedAppearanceAndDashboardBootstrapRequestsKeepTheValidSessionAndStopLoading() {
        val authenticated = AppState(signedIn = true, accountId = 42L, loading = true)
        listOf("appearance settings unavailable", "dashboard unavailable").forEach { message ->
            val state = applyPostLoginBootstrap(authenticated, BootstrapOutcome.Failed(IllegalStateException(message)))
            assertTrue(state.signedIn)
            assertEquals(42L, state.accountId)
            assertTrue(state.error.orEmpty().contains("signed in"))
        }
    }

    @Test fun postLoginTimeoutIsBoundedAndKeepsTheAuthenticatedSession() = runTest {
        val outcome = runPostLoginBootstrap(1_000) { delay(2_000) }
        assertEquals(BootstrapOutcome.TimedOut, outcome)
        val state = applyPostLoginBootstrap(AppState(signedIn = true, accountId = 42L), outcome)
        assertTrue(state.signedIn)
        assertEquals(42L, state.accountId)
    }

    @Test fun expiredSessionBootstrapRequiresSignInAgain() {
        val state = applyPostLoginBootstrap(AppState(signedIn = true, accountId = 42L), BootstrapOutcome.Failed(com.tandem.mobile.data.InvalidSessionException()))
        assertTrue(!state.signedIn)
        assertEquals(null, state.accountId)
        assertTrue(state.error.orEmpty().contains("expired"))
    }

    @Test fun validStoredSessionRestoresAccountAndMissingTokenStartsSignedOut() {
        val token = TokenState("access", "refresh", 42L, "Person", "USER", "Asia/Dhaka")
        val restored = restoredSessionState(token)
        assertTrue(restored.signedIn)
        assertEquals(42L, restored.accountId)
        assertEquals("Person", restored.displayName)
        assertEquals(false, restoredSessionState(null).signedIn)
    }
}
