package com.arrowflow.e2e.server.contract

import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.e2e.server.contract.ContractTestSupport.HEADER_INTEGRITY
import com.arrowflow.e2e.server.contract.ContractTestSupport.VALID_INTEGRITY
import com.arrowflow.e2e.server.contract.ContractTestSupport.bearer
import com.arrowflow.e2e.server.contract.ContractTestSupport.fetchDailyToday
import com.arrowflow.e2e.server.contract.ContractTestSupport.jsonBody
import com.arrowflow.e2e.server.contract.ContractTestSupport.runContractTest
import com.arrowflow.e2e.server.contract.ContractTestSupport.solveDailyTaps
import com.arrowflow.server.config.ServerConfig
import com.arrowflow.server.domain.AcceptedResponse
import com.arrowflow.server.domain.AddFriendRequest
import com.arrowflow.server.domain.AddFriendResponse
import com.arrowflow.server.domain.AllTimeLeaderboardResponse
import com.arrowflow.server.domain.BillingVerifyRequest
import com.arrowflow.server.domain.BillingVerifyResponse
import com.arrowflow.server.domain.ConfigResponse
import com.arrowflow.server.domain.DailyLeaderboardResponse
import com.arrowflow.server.domain.DailySubmitRequest
import com.arrowflow.server.domain.DeleteProfileResponse
import com.arrowflow.server.domain.ErrorResponse
import com.arrowflow.server.domain.FriendsListResponse
import com.arrowflow.server.domain.InventoryDeltaDto
import com.arrowflow.server.domain.ProfileUpdateRequest
import com.arrowflow.server.domain.ProfileUpdateResponse
import com.arrowflow.server.domain.ProgressGetResponse
import com.arrowflow.server.domain.ProgressSyncRequest
import com.arrowflow.server.domain.ProgressSyncResponse
import com.arrowflow.server.domain.RemoveFriendResponse
import com.arrowflow.server.domain.ReportProfileRequest
import com.arrowflow.server.security.BillingVerificationResult
import com.arrowflow.server.security.StubPlayBillingVerifier
import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test

@Tag("ktor-embedded")
class LeaderboardProgressProfileBillingContractTest {
    @Test
    fun `T1-F16-04 leaderboard supports daily and alltime scopes aroundMe and limit validation`() {
        val clock = FakeTimeProvider(initialEpochMs = DEC_01_EPOCH_MS)
        runContractTest(timeProvider = clock) { client, _ ->
            updateProfile(client, U1_TOKEN, "AlphaOne", 1, "US")
            val u2Profile = updateProfile(client, U2_TOKEN, "BetaTwo", 2, "US")
            updateProfile(client, U3_TOKEN, "GammaIn", 3, "IN")

            val today = fetchDailyToday(client, U1_TOKEN)
            val fastTaps = solveDailyTaps(today, stepMs = FAST_VALID_STEP_MS)
            val slowTaps = solveDailyTaps(today, stepMs = SLOW_VALID_STEP_MS)

            submitDaily(client, U1_TOKEN, today.dateUtc, fastTaps)
            submitDaily(client, U2_TOKEN, today.dateUtc, slowTaps)
            submitDaily(client, U3_TOKEN, today.dateUtc, slowTaps)

            client.post("/v1/friends") {
                bearer(U1_TOKEN)
                jsonBody()
                setBody(AddFriendRequest(friendCode = u2Profile.friendCode))
            }

            val globalDaily =
                client
                    .get("/v1/leaderboard/daily?scope=global&limit=2&around=me") { bearer(U1_TOKEN) }
                    .body<DailyLeaderboardResponse>()
            assertThat(globalDaily.entries.map { it.userId }).containsExactly("u1", "u2").inOrder()
            assertThat(globalDaily.myEntry?.rank).isEqualTo(1)

            val indiaDaily =
                client
                    .get("/v1/leaderboard/daily?scope=country") { bearer(U3_TOKEN) }
                    .body<DailyLeaderboardResponse>()
            assertThat(indiaDaily.entries.map { it.userId }).containsExactly("u3")

            val friendsDaily =
                client
                    .get("/v1/leaderboard/daily?scope=friends") { bearer(U1_TOKEN) }
                    .body<DailyLeaderboardResponse>()
            assertThat(friendsDaily.entries.map { it.userId }).containsExactly("u1", "u2")

            val allTime =
                client
                    .get("/v1/leaderboard/alltime?scope=global&limit=10") { bearer(U1_TOKEN) }
                    .body<AllTimeLeaderboardResponse>()
            assertThat(allTime.entries).hasSize(THREE)

            val badLimit =
                client.get("/v1/leaderboard/daily?limit=notanint") { bearer(U1_TOKEN) }
            assertThat(badLimit.status).isEqualTo(HttpStatusCode.BadRequest)
            assertThat(badLimit.body<ErrorResponse>().error.code).isEqualTo("INVALID_REQUEST")
        }
    }

    @Test
    fun `T1-F16-05 progress sync merges monotonically deduplicates deltas and rejects negative balance`() {
        val clock = FakeTimeProvider(initialEpochMs = DEC_01_EPOCH_MS)
        runContractTest(timeProvider = clock) { client, _ ->
            val first =
                client
                    .post("/v1/progress/sync") {
                        bearer(U1_TOKEN)
                        jsonBody()
                        setBody(
                            ProgressSyncRequest(
                                maxLevel = 8,
                                levelStars = mapOf(1 to 3, 2 to 2),
                                inventoryDeltas =
                                    listOf(InventoryDeltaDto("coin-delta-1", "COINS", COINS_50, "win", 100L)),
                            ),
                        )
                    }.body<ProgressSyncResponse>()
            assertThat(first.mergedMaxLevel).isEqualTo(8)
            assertThat(first.mergedLevelStars).containsExactly(1, 3, 2, 2)
            assertThat(first.inventory.coins).isEqualTo(COINS_50)

            // Lower maxLevel, lower stars for level 1, duplicate deltaId must not regress or double-credit
            val replay =
                client
                    .post("/v1/progress/sync") {
                        bearer(U1_TOKEN)
                        jsonBody()
                        setBody(
                            ProgressSyncRequest(
                                maxLevel = 3,
                                levelStars = mapOf(1 to 1, 2 to 3),
                                inventoryDeltas =
                                    listOf(InventoryDeltaDto("coin-delta-1", "COINS", COINS_50, "win", 100L)),
                            ),
                        )
                    }.body<ProgressSyncResponse>()
            assertThat(replay.mergedMaxLevel).isEqualTo(8)
            assertThat(replay.mergedLevelStars[1]).isEqualTo(3)
            assertThat(replay.mergedLevelStars[2]).isEqualTo(3)
            assertThat(replay.inventory.coins).isEqualTo(COINS_50)

            val getResp = client.get("/v1/progress") { bearer(U1_TOKEN) }.body<ProgressGetResponse>()
            assertThat(getResp.maxLevel).isEqualTo(8)
            assertThat(getResp.inventory.coins).isEqualTo(COINS_50)

            val negativeResp =
                client.post("/v1/progress/sync") {
                    bearer(U1_TOKEN)
                    jsonBody()
                    setBody(
                        ProgressSyncRequest(
                            maxLevel = 8,
                            levelStars = emptyMap(),
                            inventoryDeltas =
                                listOf(InventoryDeltaDto("bad-neg", "COINS", NEGATIVE_COINS, "spend", 200L)),
                        ),
                    )
                }
            assertThat(negativeResp.status).isEqualTo(HttpStatusCode.BadRequest)
            assertThat(negativeResp.body<ErrorResponse>().error.code).isEqualTo("INVALID_REQUEST")
        }
    }

    @Test
    fun `T1-F16-06 profile profanity friends report shadow-ban and GDPR deletion work end-to-end`() {
        val clock = FakeTimeProvider(initialEpochMs = DEC_01_EPOCH_MS)
        runContractTest(
            config = ServerConfig(reportShadowBanThreshold = 2),
            timeProvider = clock,
        ) { client, _ ->
            val profane =
                client.post("/v1/profile") {
                    bearer(U1_TOKEN)
                    jsonBody()
                    setBody(ProfileUpdateRequest("fuck_admin", 1, "US"))
                }
            assertThat(profane.status).isEqualTo(HttpStatusCode.BadRequest)
            assertThat(profane.body<ErrorResponse>().error.code).isEqualTo("INVALID_DISPLAY_NAME")

            val p1 = updateProfile(client, U1_TOKEN, "CleanPlayer", 2, "US")
            val p2 = updateProfile(client, U2_TOKEN, "FriendTarget", 3, "US")
            updateProfile(client, U3_TOKEN, "ReporterThree", 4, "US")

            val today = fetchDailyToday(client, U1_TOKEN)
            val taps = solveDailyTaps(today)
            submitDaily(client, U1_TOKEN, today.dateUtc, taps)
            submitDaily(client, U2_TOKEN, today.dateUtc, taps)

            val added =
                client
                    .post("/v1/friends") {
                        bearer(U1_TOKEN)
                        jsonBody()
                        setBody(AddFriendRequest(friendCode = p2.friendCode))
                    }.body<AddFriendResponse>()
            assertThat(added.added).isTrue()

            val friends = client.get("/v1/friends") { bearer(U1_TOKEN) }.body<FriendsListResponse>()
            assertThat(friends.friendCode).isEqualTo(p1.friendCode)
            assertThat(friends.friends).hasSize(1)
            assertThat(friends.friends.first().todayScore).isGreaterThan(0)

            val removed = client.delete("/v1/friends/${p2.userId}") { bearer(U1_TOKEN) }.body<RemoveFriendResponse>()
            assertThat(removed.removed).isTrue()

            // Two reports shadow-ban u2 -> hidden from global leaderboard
            listOf(U1_TOKEN, U3_TOKEN).forEach { reporterToken ->
                val rep =
                    client
                        .post("/v1/profile/report") {
                            bearer(reporterToken)
                            jsonBody()
                            setBody(ReportProfileRequest(p2.userId, "abusive name"))
                        }.body<AcceptedResponse>()
                assertThat(rep.accepted).isTrue()
            }

            val globalAfterShadowBan =
                client
                    .get("/v1/leaderboard/daily?scope=global") { bearer(U1_TOKEN) }
                    .body<DailyLeaderboardResponse>()
            assertThat(globalAfterShadowBan.entries.map { it.userId }).doesNotContain(p2.userId)

            val deleted = client.delete("/v1/profile") { bearer(U1_TOKEN) }.body<DeleteProfileResponse>()
            assertThat(deleted.deleted).isTrue()

            val globalAfterDelete =
                client
                    .get("/v1/leaderboard/daily?scope=global") { bearer(U3_TOKEN) }
                    .body<DailyLeaderboardResponse>()
            assertThat(globalAfterDelete.entries.map { it.userId }).doesNotContain(p1.userId)
        }
    }

    @Test
    fun `T1-F20-01 billing verify handles gated SKU forged pending conflict and voided refund`() {
        val verifier = StubPlayBillingVerifier()
        runContractTest(billingVerifier = verifier) { client, deps ->
            val gated =
                client.post("/v1/billing/verify") {
                    bearer(U1_TOKEN)
                    header(HEADER_INTEGRITY, VALID_INTEGRITY)
                    jsonBody()
                    setBody(BillingVerifyRequest("arrow_pass_v1_1_gated", "tok_valid_pass", VALID_INTEGRITY))
                }
            assertThat(gated.status).isEqualTo(HttpStatusCode.BadRequest)
            assertThat(gated.body<ErrorResponse>().error.code).isEqualTo("UNSUPPORTED_PRODUCT")

            val forged =
                client.post("/v1/billing/verify") {
                    bearer(U1_TOKEN)
                    header(HEADER_INTEGRITY, VALID_INTEGRITY)
                    jsonBody()
                    setBody(BillingVerifyRequest("remove_ads", "tok_forged_invalid", VALID_INTEGRITY))
                }
            assertThat(forged.status).isEqualTo(HttpStatusCode.Forbidden)
            assertThat(forged.body<ErrorResponse>().error.code).isEqualTo("BILLING_VERIFICATION_FAILED")

            val pending =
                client
                    .post("/v1/billing/verify") {
                        bearer(U1_TOKEN)
                        header(HEADER_INTEGRITY, VALID_INTEGRITY)
                        jsonBody()
                        setBody(BillingVerifyRequest("hint_pack_small", "tok_pending_upi_1", VALID_INTEGRITY))
                    }.body<BillingVerifyResponse>()
            assertThat(pending.verified).isFalse()
            assertThat(pending.state).isEqualTo("PENDING")

            val starter =
                client
                    .post("/v1/billing/verify") {
                        bearer(U1_TOKEN)
                        header(HEADER_INTEGRITY, VALID_INTEGRITY)
                        jsonBody()
                        setBody(BillingVerifyRequest("starter_pack", "tok_valid_starter_1", VALID_INTEGRITY))
                    }.body<BillingVerifyResponse>()
            assertThat(starter.verified).isTrue()
            assertThat(starter.state).isEqualTo("PURCHASED")
            assertThat(starter.grantedEntitlements).containsAtLeast("remove_ads", "starter_pack", "theme:midnight_neon")

            val conflict =
                client.post("/v1/billing/verify") {
                    bearer(U2_TOKEN)
                    header(HEADER_INTEGRITY, VALID_INTEGRITY)
                    jsonBody()
                    setBody(BillingVerifyRequest("starter_pack", "tok_valid_starter_1", VALID_INTEGRITY))
                }
            assertThat(conflict.status).isEqualTo(HttpStatusCode.Conflict)
            assertThat(conflict.body<ErrorResponse>().error.code).isEqualTo("PURCHASE_TOKEN_CONFLICT")

            verifier.setTokenState("tok_valid_starter_1", BillingVerificationResult.Voided)
            val voided =
                client
                    .post("/v1/billing/verify") {
                        bearer(U1_TOKEN)
                        header(HEADER_INTEGRITY, VALID_INTEGRITY)
                        jsonBody()
                        setBody(BillingVerifyRequest("starter_pack", "tok_valid_starter_1", VALID_INTEGRITY))
                    }.body<BillingVerifyResponse>()
            assertThat(voided.verified).isFalse()
            assertThat(voided.state).isEqualTo("VOIDED")
            assertThat(voided.grantedEntitlements).isEmpty()
            assertThat(deps.progressRepository.getProgress("u1").removeAds).isFalse()
        }
    }

    @Test
    fun `T1-F16-07 config endpoint exposes feature flags and rate limiter returns 429 with Retry-After`() {
        runContractTest(
            config =
                ServerConfig(
                    minSupportedVersion = 2,
                    adsKillSwitch = true,
                    submitPerUserPerMinuteLimit = 2,
                ),
        ) { client, _ ->
            val cfg = client.get("/v1/config").body<ConfigResponse>()
            assertThat(cfg.minSupportedVersion).isEqualTo(2)
            assertThat(cfg.featureFlags.adsKillSwitch).isTrue()
            assertThat(cfg.featureFlags.arrowPassEnabled).isFalse()

            repeat(2) { idx ->
                val ok =
                    client.post("/v1/billing/verify") {
                        bearer(U1_TOKEN)
                        header(HEADER_INTEGRITY, VALID_INTEGRITY)
                        jsonBody()
                        setBody(BillingVerifyRequest("hint_pack_small", "tok_valid_h_$idx", VALID_INTEGRITY))
                    }
                assertThat(ok.status).isEqualTo(HttpStatusCode.OK)
            }

            val limited =
                client.post("/v1/billing/verify") {
                    bearer(U1_TOKEN)
                    header(HEADER_INTEGRITY, VALID_INTEGRITY)
                    jsonBody()
                    setBody(BillingVerifyRequest("hint_pack_small", "tok_valid_h_overflow", VALID_INTEGRITY))
                }
            assertThat(limited.status).isEqualTo(HttpStatusCode.TooManyRequests)
            assertThat(limited.headers[HttpHeaders.RetryAfter]).isNotNull()
            assertThat(limited.body<ErrorResponse>().error.code).isEqualTo("RATE_LIMITED")
        }
    }

    private suspend fun updateProfile(
        client: HttpClient,
        token: String,
        name: String,
        avatarId: Int,
        country: String,
    ): ProfileUpdateResponse =
        client
            .post("/v1/profile") {
                bearer(token)
                jsonBody()
                setBody(ProfileUpdateRequest(name, avatarId, country))
            }.body()

    private suspend fun submitDaily(
        client: HttpClient,
        token: String,
        dateUtc: String,
        taps: List<com.arrowflow.server.domain.DailyTapDto>,
    ) {
        val resp =
            client.post("/v1/daily/submit") {
                bearer(token)
                header(HEADER_INTEGRITY, VALID_INTEGRITY)
                jsonBody()
                setBody(DailySubmitRequest(dateUtc, taps, VALID_INTEGRITY))
            }
        assertThat(resp.status).isEqualTo(HttpStatusCode.OK)
    }

    private companion object {
        private const val DEC_01_EPOCH_MS: Long = 1_796_083_200_000L
        private const val FAST_VALID_STEP_MS: Long = 180L
        private const val SLOW_VALID_STEP_MS: Long = 600L
        private const val THREE: Int = 3
        private const val COINS_50: Int = 50
        private const val NEGATIVE_COINS: Int = -999
        private const val U1_TOKEN: String = "bearer_valid_u1"
        private const val U2_TOKEN: String = "bearer_valid_u2"
        private const val U3_TOKEN: String = "bearer_valid_u3"
    }
}
