package com.tandem.mobile.data

import android.util.Log
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Instant
import java.util.concurrent.TimeUnit

/** Privacy-safe auth diagnostics. Values, credentials, tokens, URLs and response bodies are never included. */
internal object AuthDiagnostics {
    private const val TAG = "TandemAuth"
    internal data class Span(val stage: String, val startedNanos: Long)

    fun start(stage: String): Span {
        val span = Span(stage, System.nanoTime())
        emit("stage_start", stage)
        return span
    }

    fun event(stage: String, event: String, status: Int? = null) {
        emit(event, stage, status = status)
    }

    fun complete(span: Span, status: Int? = null) {
        emit("stage_complete", span.stage, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - span.startedNanos), status)
    }

    fun fail(span: Span, failure: Throwable, status: Int? = (failure as? HttpException)?.code()) {
        emit("stage_failed", span.stage, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - span.startedNanos), status,
            failure.javaClass.simpleName, safeError(failure))
    }

    private fun safeError(failure: Throwable): String = when (failure) {
        is SocketTimeoutException -> "network_timeout"
        is DiagnosticTimeoutException -> "operation_timeout"
        is HttpException -> "http_error"
        is UnknownHostException -> "host_unreachable"
        is SecurityException -> "secure_storage_rejected"
        is IOException -> "network_or_storage_io_error"
        is com.google.gson.JsonParseException -> "response_parse_error"
        else -> "operation_failed"
    }

    private fun emit(event: String, stage: String, elapsedMs: Long? = null, status: Int? = null,
                     exceptionType: String? = null, safeError: String? = null) {
        val fields = mutableListOf(
            "timestamp" to Instant.now().toString(),
            "event" to event,
            "stage" to stage
        )
        elapsedMs?.let { fields += "elapsed_ms" to it.toString() }
        status?.let { fields += "http_status" to it.toString() }
        exceptionType?.let { fields += "exception_type" to it }
        safeError?.let { fields += "safe_error" to it }
        val line = fields.joinToString(prefix = "{", postfix = "}") { (key, value) -> "\"$key\":\"${escape(value)}\"" }
        // Local JVM tests do not provide Android's Log implementation; diagnostics must never break auth.
        runCatching { Log.i(TAG, line) }
    }

    private fun escape(value: String) = value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
}

internal class DiagnosticTimeoutException : IOException()

internal suspend fun <T> measuredAuthStage(stage: String, action: suspend () -> T): T {
    val span = AuthDiagnostics.start(stage)
    return try {
        action().also { AuthDiagnostics.complete(span) }
    } catch (failure: Throwable) {
        AuthDiagnostics.fail(span, failure)
        throw failure
    }
}
