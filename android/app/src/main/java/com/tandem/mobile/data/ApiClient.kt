package com.tandem.mobile.data

import com.google.gson.Gson
import okhttp3.*
import okhttp3.EventListener
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit

internal const val API_CONNECT_TIMEOUT_SECONDS = 30L
internal const val API_READ_TIMEOUT_SECONDS = 120L
internal const val API_WRITE_TIMEOUT_SECONDS = 30L
internal const val API_CALL_TIMEOUT_SECONDS = 120L

internal fun isCredentialIssuancePath(path: String): Boolean =
    path.endsWith("/auth/login") || path.endsWith("/auth/refresh") || path.endsWith("/auth/logout")

internal fun authorizationHeader(path: String, accessToken: String?): String? =
    accessToken?.takeIf { it.isNotBlank() && !isCredentialIssuancePath(path) }?.let { "Bearer $it" }

internal fun invalidRefreshStatus(status: Int): Boolean = status == 400 || status == 401 || status == 403

class InvalidSessionException : IOException("Your session expired or was revoked. Sign in again.")

/**
 * Exact local hosts that may use cleartext HTTP in debug builds.
 *
 * <p>This list and `src/debug/res/xml/network_security_config_debug.xml` must
 * stay in step: the debug network security config permits cleartext only for
 * these hosts (the 192.168.0.0/24 LAN range is enumerated there because a
 * domain-config cannot express an IP subnet), and release builds ship no such
 * config, so release stays HTTPS-only. Hosts are compared after URI parsing,
 * never by string prefix, so lookalikes such as `192.168.0.example.com` or
 * `127.0.0.1@example.com` do not qualify.
 */
internal fun isLocalHttpHost(host: String): Boolean {
    val normalized = host.lowercase()
    if (normalized == "localhost" || normalized == "127.0.0.1" || normalized == "10.0.2.2") return true
    if (!normalized.startsWith("192.168.0.")) return false
    val lastOctet = normalized.removePrefix("192.168.0.")
    return lastOctet.isNotEmpty() && lastOctet.all { it.isDigit() } &&
        (lastOctet.toIntOrNull() ?: -1) in 0..255
}

internal fun isAllowedApiBaseUrl(baseUrl: String): Boolean {
    val uri = runCatching { URI(baseUrl.trim()) }.getOrNull() ?: return false
    val host = uri.host?.takeIf { it.isNotBlank() } ?: return false
    return when (uri.scheme?.lowercase()) {
        "https" -> true
        "http" -> isLocalHttpHost(host)
        else -> false
    }
}

object ApiClient {
    fun create(baseUrl: String, vault: SessionTokenStore, onSessionExpired: () -> Unit = {}): TandemApi {
        require(isAllowedApiBaseUrl(baseUrl)) {
            "Use HTTPS for any API host outside the Android emulator, localhost, or the local network."
        }
        val gson = Gson()
        val raw = OkHttpClient.Builder()
            .connectTimeout(API_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(API_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(API_WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(API_CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        val authenticated = OkHttpClient.Builder()
            .connectTimeout(API_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(API_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(API_WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(API_CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .eventListenerFactory { call ->
                val stage = authDiagnosticStage(call.request().url.encodedPath)
                if (stage == null) EventListener.NONE else object : EventListener() {
                    private var span: AuthDiagnostics.Span? = null
                    override fun callStart(call: Call) { span = AuthDiagnostics.start(stage) }
                    override fun requestHeadersEnd(call: Call, request: Request) {
                        if (request.body == null) AuthDiagnostics.event(stage, "request_sent")
                    }
                    override fun requestBodyEnd(call: Call, byteCount: Long) { AuthDiagnostics.event(stage, "request_sent") }
                    override fun responseHeadersEnd(call: Call, response: Response) {
                        AuthDiagnostics.event(stage, "response_received", response.code)
                        span?.let { AuthDiagnostics.complete(it, response.code) }
                    }
                    override fun callFailed(call: Call, ioe: IOException) {
                        span?.let { AuthDiagnostics.fail(it, ioe) }
                    }
                }
            }
            .addInterceptor { chain ->
                val original = chain.request()
                val builder = original.newBuilder().header("X-Request-ID", UUID.randomUUID().toString())
                authorizationHeader(original.url.encodedPath, vault.read()?.accessToken)?.let { builder.header("Authorization", it) }
                chain.proceed(builder.build())
            }
            .authenticator(object : Authenticator {
                override fun authenticate(route: Route?, response: Response): Request? {
                    if (responseCount(response) >= 2 || isCredentialIssuancePath(response.request.url.encodedPath)) return null
                    val failed = response.request.header("Authorization")?.removePrefix("Bearer ") ?: return null
                    synchronized(this) {
                        val current = vault.read() ?: return null
                        if (current.accessToken != failed) {
                            // Reuse a concurrently refreshed token only for the same server session.
                            // A different session means the user switched accounts while this
                            // request was in flight; never replay its data under the new identity.
                            val failedSession = failed.substringBefore('.', failed)
                            val currentSession = current.accessToken.substringBefore('.', current.accessToken)
                            if (failedSession != currentSession) return null
                            return response.request.newBuilder().header("Authorization", "Bearer ${current.accessToken}").build()
                        }
                        val body = gson.toJson(RefreshRequest(current.refreshToken)).toRequestBody(JSON)
                        val request = Request.Builder().url(baseUrl.trimEnd('/') + "/api/v1/auth/refresh").post(body).header("Content-Type", "application/json").build()
                        val refreshSpan = AuthDiagnostics.start("refresh_request")
                        val refreshed = try {
                            raw.newCall(request).execute().use { result ->
                                AuthDiagnostics.event("refresh_request", "response_received", result.code)
                                if (!result.isSuccessful) {
                                    if (invalidRefreshStatus(result.code)) {
                                        vault.clear()
                                        // Background expiry: cancel reminders too.
                                        runCatching { onSessionExpired() }
                                        throw InvalidSessionException()
                                    }
                                    throw IOException("Session refresh failed with HTTP ${result.code}.")
                                }
                                gson.fromJson(result.body?.string(), TokenResponse::class.java)
                                    ?: throw IOException("Session refresh response was empty.")
                            }
                        } catch (failure: IOException) {
                            AuthDiagnostics.fail(refreshSpan, failure)
                            throw failure
                        } catch (failure: Exception) {
                            AuthDiagnostics.fail(refreshSpan, failure)
                            throw IOException("Session refresh response could not be read.", failure)
                        }
                        AuthDiagnostics.complete(refreshSpan)
                        try {
                            vault.updateAccess(refreshed)
                        } catch (failure: Exception) {
                            throw IOException("Refreshed session could not be saved securely.", failure)
                        }
                        return response.request.newBuilder().header("Authorization", "Bearer ${refreshed.accessToken}").build()
                    }
                }
                private fun responseCount(response: Response): Int { var count = 1; var prior = response.priorResponse; while (prior != null) { count++; prior = prior.priorResponse }; return count }
            }).build()
        return Retrofit.Builder().baseUrl(if (baseUrl.endsWith('/')) baseUrl else "$baseUrl/")
            .client(authenticated).addConverterFactory(GsonConverterFactory.create(gson)).build().create(TandemApi::class.java)
    }

    private val JSON = "application/json; charset=utf-8".toMediaType()
}

internal fun authDiagnosticStage(path: String): String? = when {
    path.endsWith("/auth/login") -> "login_http_request"
    path.endsWith("/auth/me") -> "profile_request"
    path.endsWith("/settings") -> "appearance_settings_request"
    path.endsWith("/dashboard") -> "dashboard_data_request"
    path.endsWith("/access") -> "module_access_request"
    else -> null
}
