package com.arrowflow.server.security

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

public sealed interface AuthResult {
    public data class Success(
        public val uid: String,
    ) : AuthResult

    public data object Expired : AuthResult

    public data object Invalid : AuthResult
}

public interface AuthVerifier {
    public suspend fun verifyIdToken(bearerToken: String): AuthResult
}

/**
 * Production [AuthVerifier] backed by Firebase Admin SDK.
 */
public class FirebaseAuthVerifier(
    private val firebaseAuth: FirebaseAuth,
) : AuthVerifier {
    override suspend fun verifyIdToken(bearerToken: String): AuthResult =
        withContext(Dispatchers.IO) {
            if (bearerToken.isBlank()) {
                return@withContext AuthResult.Invalid
            }
            try {
                val decoded = firebaseAuth.verifyIdToken(bearerToken, true)
                AuthResult.Success(decoded.uid)
            } catch (ex: FirebaseAuthException) {
                if (ex.authErrorCode?.name?.contains("EXPIRED", ignoreCase = true) == true) {
                    AuthResult.Expired
                } else {
                    AuthResult.Invalid
                }
            } catch (_: IllegalArgumentException) {
                AuthResult.Invalid
            }
        }
}

/**
 * Deterministic test/local [AuthVerifier] aligned with `FIX-DAILY-AUTH-INTEGRITY.json`.
 */
public class StubAuthVerifier : AuthVerifier {
    override suspend fun verifyIdToken(bearerToken: String): AuthResult {
        val trimmed = bearerToken.trim()
        if (trimmed.isEmpty()) {
            return AuthResult.Invalid
        }
        if (trimmed == EXPIRED_TOKEN) {
            return AuthResult.Expired
        }
        if (trimmed.startsWith(VALID_PREFIX)) {
            val uid = trimmed.removePrefix(VALID_PREFIX).trim()
            if (uid.isNotEmpty() && uid.length <= MAX_UID_LENGTH) {
                return AuthResult.Success(uid)
            }
        }
        return AuthResult.Invalid
    }

    public companion object {
        public const val VALID_PREFIX: String = "bearer_valid_"
        public const val EXPIRED_TOKEN: String = "bearer_expired"
        private const val MAX_UID_LENGTH: Int = 128
    }
}
