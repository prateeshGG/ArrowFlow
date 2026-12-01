package com.arrowflow.server.domain

import com.arrowflow.core.common.time.TimeProvider
import com.arrowflow.server.config.ServerConfig
import com.arrowflow.server.persistence.BillingRepository
import com.arrowflow.server.persistence.BillingState
import com.arrowflow.server.persistence.UserRecord
import com.arrowflow.server.security.BillingVerificationResult
import com.arrowflow.server.security.PlayBillingVerifier
import io.ktor.http.HttpStatusCode

public class BillingService(
    private val config: ServerConfig,
    private val timeProvider: TimeProvider,
    private val billingVerifier: PlayBillingVerifier,
    private val billingRepository: BillingRepository,
) {
    public suspend fun verifyPurchase(
        user: UserRecord,
        request: BillingVerifyRequest,
    ): BillingVerifyResponse {
        val (productId, token) = validateRequest(request)
        val existing = billingRepository.findPurchaseByToken(token)
        if (existing != null) {
            if (existing.userId != user.id) {
                throw ApiException(
                    HttpStatusCode.Conflict,
                    "PURCHASE_TOKEN_CONFLICT",
                    "Purchase token is already claimed by another user",
                )
            }
            if (existing.productId != productId) {
                throw ApiException(
                    HttpStatusCode.Conflict,
                    "PURCHASE_TOKEN_CONFLICT",
                    "Purchase token is already bound to a different product",
                    field = "productId",
                )
            }
        }

        val verifiedState = resolveVerifiedState(productId, token)
        val outcome =
            billingRepository.applyVerification(
                userId = user.id,
                productId = productId,
                purchaseToken = token,
                newState = verifiedState,
                nowMs = timeProvider.nowEpochMs(),
            )
        return BillingVerifyResponse(
            verified = outcome.verified,
            state = outcome.state.name,
            grantedEntitlements = outcome.grantedEntitlements,
            coinsGranted = outcome.coinsGranted,
        )
    }

    private fun validateRequest(request: BillingVerifyRequest): Pair<String, String> {
        if (config.iapKillSwitch) {
            throw ApiException(
                HttpStatusCode.ServiceUnavailable,
                "FEATURE_DISABLED",
                "In-app purchases are temporarily disabled",
            )
        }
        val productId = request.productId.trim()
        val isSupported =
            productId in SUPPORTED_V1_PRODUCTS || (productId == ARROW_PASS_V11_SKU && config.arrowPassEnabled)
        if (!isSupported) {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "UNSUPPORTED_PRODUCT",
                "Unsupported productId: $productId",
                field = "productId",
            )
        }
        val token = request.purchaseToken.trim()
        require(token.isNotEmpty()) { "purchaseToken must not be blank" }
        return productId to token
    }

    private suspend fun resolveVerifiedState(
        productId: String,
        token: String,
    ): BillingState =
        when (billingVerifier.verifyPurchase(productId, token)) {
            BillingVerificationResult.Purchased -> BillingState.PURCHASED
            BillingVerificationResult.Pending -> BillingState.PENDING
            BillingVerificationResult.Voided -> BillingState.VOIDED
            BillingVerificationResult.Invalid ->
                throw ApiException(
                    HttpStatusCode.Forbidden,
                    "BILLING_VERIFICATION_FAILED",
                    "Play purchase verification rejected token",
                )
        }

    public companion object {
        public const val ARROW_PASS_V11_SKU: String = "arrow_pass_v1_1_gated"
        public val SUPPORTED_V1_PRODUCTS: Set<String> =
            setOf(
                "remove_ads",
                "starter_pack",
                "hint_pack_small",
                "undo_pack_small",
                "theme_pack",
            )
    }
}
