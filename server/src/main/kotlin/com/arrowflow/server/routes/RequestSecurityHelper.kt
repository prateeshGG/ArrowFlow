package com.arrowflow.server.routes

import com.arrowflow.server.ServerDependencies
import com.arrowflow.server.config.ServerConfig
import com.arrowflow.server.domain.ApiException
import com.arrowflow.server.persistence.UserRecord
import com.arrowflow.server.security.AuthResult
import com.arrowflow.server.security.IntegrityResult
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.origin
import io.ktor.server.request.header

internal object RequestSecurityHelper {
    private const val HEADER_PLAY_INTEGRITY = "X-Play-Integrity-Token"
    private const val HEADER_APP_CHECK = "X-Firebase-AppCheck"
    private const val HEADER_FORWARDED_FOR = "X-Forwarded-For"
    private const val BEARER_PREFIX = "Bearer "

    fun clientIp(
        call: ApplicationCall,
        config: ServerConfig,
    ): String {
        if (config.trustProxyHeaders) {
            val forwardedIps =
                call.request.headers
                    .getAll(HEADER_FORWARDED_FOR)
                    .orEmpty()
                    .asSequence()
                    .flatMap { it.split(',').asSequence() }
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toList()
            if (forwardedIps.isNotEmpty()) {
                val hops = config.trustedProxyHops.coerceAtLeast(1)
                val idx = (forwardedIps.size - hops).coerceAtLeast(0)
                return forwardedIps[idx]
            }
        }
        return call.request.origin.remoteAddress
    }

    fun enforceIpRateLimit(
        call: ApplicationCall,
        deps: ServerDependencies,
    ) {
        val decision = deps.rateLimiter.checkIp(clientIp(call, deps.config))
        if (!decision.allowed) {
            throw ApiException(
                status = HttpStatusCode.TooManyRequests,
                code = "RATE_LIMITED",
                message = "Too many requests from IP",
                retryAfterSeconds = decision.retryAfterSeconds,
            )
        }
    }

    suspend fun requireUser(
        call: ApplicationCall,
        deps: ServerDependencies,
        isSubmitOrBilling: Boolean = false,
    ): UserRecord {
        enforceIpRateLimit(call, deps)
        enforceAppCheck(call, deps)
        val uid = verifyBearerUid(call, deps)
        val user = deps.userRepository.ensureUser(uid, deps.timeProvider.nowEpochMs())
        enforceNotBannedAndRateLimit(user, deps, isSubmitOrBilling)
        return user
    }

    private suspend fun enforceAppCheck(
        call: ApplicationCall,
        deps: ServerDependencies,
    ) {
        val appCheckToken = call.request.header(HEADER_APP_CHECK)
        if (!deps.appCheckVerifier.verify(appCheckToken)) {
            throw ApiException(
                status = HttpStatusCode.Forbidden,
                code = "INTEGRITY_FAILED",
                message = "App Check verification failed",
            )
        }
    }

    private suspend fun verifyBearerUid(
        call: ApplicationCall,
        deps: ServerDependencies,
    ): String {
        val authHeader = call.request.header(HttpHeaders.Authorization)
        val rawToken =
            if (authHeader != null && authHeader.startsWith(BEARER_PREFIX, ignoreCase = true)) {
                authHeader.substring(BEARER_PREFIX.length).trim()
            } else {
                ""
            }
        if (rawToken.isEmpty()) {
            throw ApiException(HttpStatusCode.Unauthorized, "UNAUTHORIZED", "Missing Bearer authorization token")
        }
        return when (val result = deps.authVerifier.verifyIdToken(rawToken)) {
            is AuthResult.Success -> result.uid
            AuthResult.Expired, AuthResult.Invalid -> {
                val msg = if (result == AuthResult.Expired) "Bearer token expired" else "Invalid Bearer token"
                throw ApiException(HttpStatusCode.Unauthorized, "UNAUTHORIZED", msg)
            }
        }
    }

    private fun enforceNotBannedAndRateLimit(
        user: UserRecord,
        deps: ServerDependencies,
        isSubmitOrBilling: Boolean,
    ) {
        if (user.banned) {
            throw ApiException(HttpStatusCode.Forbidden, "ACCOUNT_BANNED", "Account is banned")
        }
        val userDecision = deps.rateLimiter.checkUser(user.id, isSubmitOrBilling = isSubmitOrBilling)
        if (!userDecision.allowed) {
            throw ApiException(
                status = HttpStatusCode.TooManyRequests,
                code = "RATE_LIMITED",
                message = "Rate limit exceeded for user",
                retryAfterSeconds = userDecision.retryAfterSeconds,
            )
        }
    }

    suspend fun requirePlayIntegrity(
        call: ApplicationCall,
        bodyToken: String?,
        deps: ServerDependencies,
    ) {
        val headerToken = call.request.header(HEADER_PLAY_INTEGRITY)?.trim()
        val token = headerToken?.takeIf { it.isNotEmpty() } ?: bodyToken?.trim().orEmpty()
        when (val verdict = deps.playIntegrityVerifier.verify(token, deps.config.androidPackageName)) {
            is IntegrityResult.Pass -> Unit
            is IntegrityResult.Fail ->
                throw ApiException(
                    status = HttpStatusCode.Forbidden,
                    code = "INTEGRITY_FAILED",
                    message = "Play Integrity check failed: ${verdict.reason}",
                )
        }
    }
}
