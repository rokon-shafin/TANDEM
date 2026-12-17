package com.tandem.mobile.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

internal const val LOGIN_ATTEMPT_TIMEOUT_MILLIS = 125_000L
internal const val POST_LOGIN_BOOTSTRAP_TIMEOUT_MILLIS = 90_000L

internal sealed interface AuthenticationAttempt<out T> {
    data class Success<T>(val value: T) : AuthenticationAttempt<T>
    data object TimedOut : AuthenticationAttempt<Nothing>
    data class Failed(val cause: Exception) : AuthenticationAttempt<Nothing>
}

internal suspend fun <T> runAuthenticationAttempt(
    timeoutMillis: Long = LOGIN_ATTEMPT_TIMEOUT_MILLIS,
    authenticate: suspend () -> T
): AuthenticationAttempt<T> = try {
    AuthenticationAttempt.Success(withTimeout(timeoutMillis) { authenticate() })
} catch (_: TimeoutCancellationException) {
    AuthenticationAttempt.TimedOut
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    AuthenticationAttempt.Failed(failure)
}

internal sealed interface BootstrapOutcome {
    data object Ready : BootstrapOutcome
    data object TimedOut : BootstrapOutcome
    data class Failed(val cause: Exception) : BootstrapOutcome
}

internal suspend fun runPostLoginBootstrap(
    timeoutMillis: Long,
    bootstrap: suspend () -> Unit
): BootstrapOutcome = try {
    withTimeout(timeoutMillis) { bootstrap() }
    BootstrapOutcome.Ready
} catch (_: TimeoutCancellationException) {
    BootstrapOutcome.TimedOut
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    BootstrapOutcome.Failed(failure)
}
