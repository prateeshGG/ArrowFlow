package com.arrowflow.server.security

import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.ConcurrentHashMap

public sealed interface BillingVerificationResult {
    public data object Purchased : BillingVerificationResult

    public data object Pending : BillingVerificationResult

    public data object Voided : BillingVerificationResult

    public data object Invalid : BillingVerificationResult
}

public interface PlayBillingVerifier {
    public suspend fun verifyPurchase(
        productId: String,
        purchaseToken: String,
    ): BillingVerificationResult
}

/**
 * Production Google Play Developer Android Publisher API verifier.
 */
public class HttpPlayBillingVerifier(
    private val httpClient: HttpClient,
    private val packageName: String,
    private val accessTokenProvider: suspend () -> String?,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : PlayBillingVerifier {
    override suspend fun verifyPurchase(
        productId: String,
        purchaseToken: String,
    ): BillingVerificationResult {
        if (productId.isBlank() || purchaseToken.isBlank()) {
            return BillingVerificationResult.Invalid
        }
        val accessToken = accessTokenProvider() ?: return BillingVerificationResult.Invalid
        val url =
            "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/" +
                "$packageName/purchases/products/$productId/tokens/$purchaseToken"
        val response =
            runCatching {
                httpClient.get(url) {
                    bearerAuth(accessToken)
                }
            }.getOrNull() ?: return BillingVerificationResult.Invalid

        if (!response.status.isSuccess()) {
            return BillingVerificationResult.Invalid
        }
        val root =
            runCatching { json.parseToJsonElement(response.bodyAsText()).jsonObject }.getOrNull()
                ?: return BillingVerificationResult.Invalid
        return when (root["purchaseState"]?.jsonPrimitive?.intOrNull) {
            STATE_PURCHASED -> BillingVerificationResult.Purchased
            STATE_CANCELED -> BillingVerificationResult.Voided
            STATE_PENDING -> BillingVerificationResult.Pending
            else -> BillingVerificationResult.Invalid
        }
    }

    private companion object {
        private const val STATE_PURCHASED: Int = 0
        private const val STATE_CANCELED: Int = 1
        private const val STATE_PENDING: Int = 2
    }
}

/**
 * Deterministic stub [PlayBillingVerifier] matching `FIX-BILLING-PRODUCTS.json` and supporting
 * runtime token state transitions (`PURCHASED` -> `VOIDED`) for refund tests.
 */
public class StubPlayBillingVerifier : PlayBillingVerifier {
    private val overrides = ConcurrentHashMap<String, BillingVerificationResult>()

    public fun setTokenState(
        purchaseToken: String,
        state: BillingVerificationResult,
    ) {
        overrides[purchaseToken] = state
    }

    public fun clearOverrides() {
        overrides.clear()
    }

    override suspend fun verifyPurchase(
        productId: String,
        purchaseToken: String,
    ): BillingVerificationResult {
        val trimmed = purchaseToken.trim()
        if (trimmed.isEmpty() || productId.isBlank()) {
            return BillingVerificationResult.Invalid
        }
        overrides[trimmed]?.let { return it }
        return when {
            trimmed == TOKEN_FORGED_INVALID -> BillingVerificationResult.Invalid
            trimmed.startsWith(VOIDED_PREFIX) -> BillingVerificationResult.Voided
            trimmed.startsWith(PENDING_PREFIX) -> BillingVerificationResult.Pending
            trimmed.startsWith(VALID_PREFIX) -> BillingVerificationResult.Purchased
            else -> BillingVerificationResult.Invalid
        }
    }

    public companion object {
        public const val VALID_PREFIX: String = "tok_valid_"
        public const val PENDING_PREFIX: String = "tok_pending_"
        public const val VOIDED_PREFIX: String = "tok_voided_"
        public const val TOKEN_FORGED_INVALID: String = "tok_forged_invalid"
    }
}
