package com.arrowflow.core.data.security

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.IntegrityTokenRequest
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

public interface AuthTokenProvider {
    public suspend fun getIdToken(forceRefresh: Boolean = false): String?

    public suspend fun getUserId(): String?
}

public interface IntegrityTokenProvider {
    public suspend fun requestIntegrityToken(requestHashSeed: String): String?
}

/**
 * Production [AuthTokenProvider] backed by Firebase Auth (anonymous by default, upgradable to Google Sign-In).
 * Safely returns `null` when [FirebaseApp] is not initialized in local/offline builds.
 */
@Singleton
public class FirebaseAuthTokenProvider
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : AuthTokenProvider {
        override suspend fun getIdToken(forceRefresh: Boolean): String? {
            if (FirebaseApp.getApps(context).isEmpty()) {
                return null
            }
            val auth = FirebaseAuth.getInstance()
            val user =
                auth.currentUser ?: runCatching {
                    auth.signInAnonymously().awaitTask().user
                }.getOrNull() ?: return null
            return runCatching {
                user.getIdToken(forceRefresh).awaitTask().token
            }.getOrNull()
        }

        override suspend fun getUserId(): String? {
            if (FirebaseApp.getApps(context).isEmpty()) {
                return null
            }
            return FirebaseAuth.getInstance().currentUser?.uid
        }
    }

public class FakeAuthTokenProvider(
    public var token: String? = "bearer_valid_user_test_1",
    public var uid: String? = "user_test_1",
) : AuthTokenProvider {
    public var refreshCount: Int = 0
        private set

    override suspend fun getIdToken(forceRefresh: Boolean): String? {
        if (forceRefresh) {
            refreshCount += 1
        }
        return token
    }

    override suspend fun getUserId(): String? = uid
}

/**
 * Production [IntegrityTokenProvider] backed by Google Play Integrity Standard/Classic API.
 * Gracefully returns `null` when Play Services or Google Cloud project binding is unavailable.
 */
@Singleton
public class PlayIntegrityTokenProvider
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : IntegrityTokenProvider {
        override suspend fun requestIntegrityToken(requestHashSeed: String): String? =
            runCatching {
                val manager = IntegrityManagerFactory.create(context)
                val nonce = sha256Base64Url(requestHashSeed)
                val request =
                    IntegrityTokenRequest
                        .builder()
                        .setNonce(nonce)
                        .build()
                manager.requestIntegrityToken(request).awaitTask().token()
            }.getOrNull()

        private fun sha256Base64Url(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(StandardCharsets.UTF_8))
            return android.util.Base64.encodeToString(
                digest,
                android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING,
            )
        }
    }

public class FakeIntegrityTokenProvider(
    public var token: String? = "integrity_meets_device",
) : IntegrityTokenProvider {
    override suspend fun requestIntegrityToken(requestHashSeed: String): String? = token
}

private suspend fun <T> Task<T>.awaitTask(): T =
    suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { completed ->
            if (!continuation.isActive) return@addOnCompleteListener
            val error = completed.exception
            when {
                error != null -> continuation.resumeWithException(error)
                completed.isCanceled -> continuation.cancel()
                else -> continuation.resume(completed.result)
            }
        }
    }
