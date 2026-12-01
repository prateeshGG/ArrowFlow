package com.arrowflow.server

import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.levelgen.GeneratorConfig
import com.arrowflow.core.levelgen.LevelGenerator
import com.arrowflow.core.levelgen.SeedHasher
import com.arrowflow.server.config.ServerConfig
import com.arrowflow.server.domain.AcceptedResponse
import com.arrowflow.server.domain.AddFriendRequest
import com.arrowflow.server.domain.AddFriendResponse
import com.arrowflow.server.domain.AllTimeLeaderboardResponse
import com.arrowflow.server.domain.BillingVerifyRequest
import com.arrowflow.server.domain.BillingVerifyResponse
import com.arrowflow.server.domain.ConfigResponse
import com.arrowflow.server.domain.DailyChallengeService
import com.arrowflow.server.domain.DailyLeaderboardResponse
import com.arrowflow.server.domain.DailySubmitRequest
import com.arrowflow.server.domain.DailyTapDto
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
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test

class LeaderboardProgressProfileBillingTest {
    private val testJson =
        Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        }

    private fun testConfig(
        perUserLimit: Int = 60,
        submitLimit: Int = 10,
        shadowBanThreshold: Int = 3,
    ): ServerConfig =
        ServerConfig(
            dailySeedSalt = "test-salt",
            reportShadowBanThreshold = shadowBanThreshold,
            perUserPerMinuteLimit = perUserLimit,
            submitPerUserPerMinuteLimit = submitLimit,
            perIpPerMinuteLimit = 500,
        )

    private fun ApplicationTestBuilder.jsonClient(): HttpClient =
        createClient { install(ContentNegotiation) { json(testJson) } }

    private fun tapsFor(
        dateUtc: String,
        intervalMs: Long = 200L,
    ): List<DailyTapDto> {
        val seed = SeedHasher.dailySeed(dateUtc, "test-salt", 1)
        val gen =
            LevelGenerator.generateFromSeed(
                seed,
                DailyChallengeService.bandFromDifficultyTag("MEDIUM"),
                "daily-$dateUtc",
                GeneratorConfig(generatorVersion = 1),
            )
        return gen.solutionOrder.mapIndexed { idx, id -> DailyTapDto(tMs = 400L + idx * intervalMs, arrowId = id) }
    }

    private suspend fun HttpClient.updateProfile(
        uid: String,
        name: String,
        avatarId: Int,
        country: String,
    ): ProfileUpdateResponse =
        post("/v1/profile") {
            header(HttpHeaders.Authorization, "Bearer bearer_valid_$uid")
            contentType(ContentType.Application.Json)
            setBody(ProfileUpdateRequest(name, avatarId, country))
        }.body()

    private suspend fun HttpClient.submitDaily(
        uid: String,
        dateUtc: String,
        taps: List<DailyTapDto>,
    ) {
        post("/v1/daily/submit") {
            header(HttpHeaders.Authorization, "Bearer bearer_valid_$uid")
            header("X-Play-Integrity-Token", "integrity_meets_device")
            contentType(ContentType.Application.Json)
            setBody(DailySubmitRequest(dateUtc, taps))
        }
    }

    @Test
    fun `leaderboards enforce tie breaking, country, friends, and around=me`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L)
            val deps = ServerDependencies.createInMemory(config = testConfig(), timeProvider = clock)
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            val p1 = client.updateProfile("u1", "  Aarav   99 ", 2, "in")
            assertThat(p1.displayName).isEqualTo("Aarav 99")
            assertThat(p1.country).isEqualTo("IN")
            val p2 = client.updateProfile("u2", "Diya", 3, "IN")
            client.updateProfile("u3", "Sam", 4, "US")

            val addFriend =
                client.post("/v1/friends") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_u1")
                    contentType(ContentType.Application.Json)
                    setBody(AddFriendRequest(friendCode = p2.friendCode))
                }
            assertThat(addFriend.status).isEqualTo(HttpStatusCode.OK)
            assertThat(addFriend.body<AddFriendResponse>().added).isTrue()

            val dupFriend =
                client.post("/v1/friends") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_u1")
                    contentType(ContentType.Application.Json)
                    setBody(AddFriendRequest(friendCode = p2.friendCode))
                }
            assertThat(dupFriend.status).isEqualTo(HttpStatusCode.Conflict)

            val fastTaps = tapsFor("2026-12-01", intervalMs = 200L)
            val slowTaps = tapsFor("2026-12-01", intervalMs = 5_000L)
            client.submitDaily("u1", "2026-12-01", fastTaps)
            clock.advanceBy(5_000L)
            client.submitDaily("u2", "2026-12-01", fastTaps)
            clock.advanceBy(5_000L)
            client.submitDaily("u3", "2026-12-01", slowTaps)

            val globalLb =
                client
                    .get("/v1/leaderboard/daily?date=2026-12-01&scope=global&limit=10") {
                        header(HttpHeaders.Authorization, "Bearer bearer_valid_u2")
                    }.body<DailyLeaderboardResponse>()
            assertThat(globalLb.entries.map { it.userId }).containsExactly("u1", "u2", "u3").inOrder()
            assertThat(globalLb.myEntry?.rank).isEqualTo(2)

            val aroundMe =
                client
                    .get("/v1/leaderboard/daily?date=2026-12-01&scope=global&limit=2&around=me") {
                        header(HttpHeaders.Authorization, "Bearer bearer_valid_u3")
                    }.body<DailyLeaderboardResponse>()
            assertThat(aroundMe.entries.map { it.userId }).containsExactly("u2", "u3").inOrder()
            assertThat(aroundMe.myEntry?.rank).isEqualTo(3)

            val countryLb =
                client
                    .get("/v1/leaderboard/daily?date=2026-12-01&scope=country") {
                        header(HttpHeaders.Authorization, "Bearer bearer_valid_u1")
                    }.body<DailyLeaderboardResponse>()
            assertThat(countryLb.entries.map { it.userId }).containsExactly("u1", "u2").inOrder()

            val friendsLb =
                client
                    .get("/v1/leaderboard/daily?date=2026-12-01&scope=friends") {
                        header(HttpHeaders.Authorization, "Bearer bearer_valid_u1")
                    }.body<DailyLeaderboardResponse>()
            assertThat(friendsLb.entries.map { it.userId }).containsExactly("u1", "u2").inOrder()
        }

    @Test
    fun `report shadow-ban, friend removal, and delete profile purge user cleanly`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L)
            val cfg = testConfig(shadowBanThreshold = 2)
            val deps = ServerDependencies.createInMemory(config = cfg, timeProvider = clock)
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            client.updateProfile("u1", "Aarav", 2, "IN")
            val p2 = client.updateProfile("u2", "Diya", 3, "IN")
            client.updateProfile("u3", "Sam", 4, "US")

            client.post("/v1/friends") {
                header(HttpHeaders.Authorization, "Bearer bearer_valid_u1")
                contentType(ContentType.Application.Json)
                setBody(AddFriendRequest(friendCode = p2.friendCode))
            }

            val fastTaps = tapsFor("2026-12-01", intervalMs = 200L)
            client.submitDaily("u1", "2026-12-01", fastTaps)
            client.submitDaily("u2", "2026-12-01", fastTaps)
            client.submitDaily("u3", "2026-12-01", fastTaps)

            val friendsList =
                client
                    .get("/v1/friends") { header(HttpHeaders.Authorization, "Bearer bearer_valid_u1") }
                    .body<FriendsListResponse>()
            assertThat(friendsList.friends.single().userId).isEqualTo("u2")
            assertThat(friendsList.friends.single().todayScore).isEqualTo(1150)

            val r1 =
                client.post("/v1/profile/report") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_u1")
                    contentType(ContentType.Application.Json)
                    setBody(ReportProfileRequest("u3", "offensive_name"))
                }
            assertThat(r1.status).isEqualTo(HttpStatusCode.OK)
            assertThat(r1.body<AcceptedResponse>().accepted).isTrue()

            client.post("/v1/profile/report") {
                header(HttpHeaders.Authorization, "Bearer bearer_valid_u2")
                contentType(ContentType.Application.Json)
                setBody(ReportProfileRequest("u3", "offensive_name"))
            }

            val postShadowGlobal =
                client
                    .get("/v1/leaderboard/daily?date=2026-12-01&scope=global") {
                        header(HttpHeaders.Authorization, "Bearer bearer_valid_u1")
                    }.body<DailyLeaderboardResponse>()
            assertThat(postShadowGlobal.entries.map { it.userId }).containsExactly("u1", "u2")

            val delFriend =
                client.delete("/v1/friends/u2") { header(HttpHeaders.Authorization, "Bearer bearer_valid_u1") }
            assertThat(delFriend.body<RemoveFriendResponse>().removed).isTrue()

            val delProfile =
                client.delete("/v1/profile") { header(HttpHeaders.Authorization, "Bearer bearer_valid_u1") }
            assertThat(delProfile.status).isEqualTo(HttpStatusCode.OK)
            assertThat(delProfile.body<DeleteProfileResponse>().deleted).isTrue()

            val afterDeleteLb =
                client
                    .get("/v1/leaderboard/daily?date=2026-12-01&scope=global") {
                        header(HttpHeaders.Authorization, "Bearer bearer_valid_u2")
                    }.body<DailyLeaderboardResponse>()
            assertThat(afterDeleteLb.entries.map { it.userId }).containsExactly("u2")
        }

    @Test
    fun `profanity filter blocks obfuscated names`() =
        testApplication {
            val deps = ServerDependencies.createInMemory(config = testConfig())
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            for (badName in listOf("f4ck", "f\u0430ck", "bhench0d", "\u200B\u034F")) {
                val resp =
                    client.post("/v1/profile") {
                        header(HttpHeaders.Authorization, "Bearer bearer_valid_puser")
                        contentType(ContentType.Application.Json)
                        setBody(ProfileUpdateRequest(badName, 1, "IN"))
                    }
                assertThat(resp.status).isEqualTo(HttpStatusCode.BadRequest)
                assertThat(resp.body<ErrorResponse>().error.code).isEqualTo("INVALID_DISPLAY_NAME")
            }
        }

    @Test
    fun `progress sync merges monotonically and applies inventory deltas idempotently`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L)
            val deps = ServerDependencies.createInMemory(config = testConfig(), timeProvider = clock)
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            val sync1 =
                client
                    .post("/v1/progress/sync") {
                        header(HttpHeaders.Authorization, "Bearer bearer_valid_puser")
                        contentType(ContentType.Application.Json)
                        setBody(
                            ProgressSyncRequest(
                                maxLevel = 12,
                                levelStars = mapOf(1 to 3, 2 to 2),
                                inventoryDeltas =
                                    listOf(
                                        InventoryDeltaDto("d1", "COINS", 50, "level_win", 100L),
                                        InventoryDeltaDto("d2", "THEME_UNLOCK", 1, "theme:sunset", 101L),
                                    ),
                            ),
                        )
                    }.body<ProgressSyncResponse>()
            assertThat(sync1.mergedMaxLevel).isEqualTo(12)
            assertThat(sync1.mergedLevelStars).containsExactly(1, 3, 2, 2)
            assertThat(sync1.inventory.coins).isEqualTo(50)
            assertThat(sync1.inventory.unlockedThemes).contains("sunset")

            val sync2 =
                client
                    .post("/v1/progress/sync") {
                        header(HttpHeaders.Authorization, "Bearer bearer_valid_puser")
                        contentType(ContentType.Application.Json)
                        setBody(
                            ProgressSyncRequest(
                                maxLevel = 8,
                                levelStars = mapOf(1 to 1, 2 to 3, 3 to 2),
                                inventoryDeltas =
                                    listOf(
                                        InventoryDeltaDto("d1", "COINS", 50, "level_win", 100L),
                                        InventoryDeltaDto("d3", "HINTS", 2, "rewarded", 102L),
                                    ),
                            ),
                        )
                    }.body<ProgressSyncResponse>()
            assertThat(sync2.mergedMaxLevel).isEqualTo(12)
            assertThat(sync2.mergedLevelStars).containsExactly(1, 3, 2, 3, 3, 2)
            assertThat(sync2.inventory.coins).isEqualTo(50)
            assertThat(sync2.inventory.hints).isEqualTo(5)

            val badDelta =
                client.post("/v1/progress/sync") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_puser")
                    contentType(ContentType.Application.Json)
                    setBody(
                        ProgressSyncRequest(
                            maxLevel = 12,
                            levelStars = emptyMap(),
                            inventoryDeltas = listOf(InventoryDeltaDto("d4", "COINS", -999, "spend", 103L)),
                        ),
                    )
                }
            assertThat(badDelta.status).isEqualTo(HttpStatusCode.BadRequest)

            val getProg =
                client
                    .get("/v1/progress") { header(HttpHeaders.Authorization, "Bearer bearer_valid_puser") }
                    .body<ProgressGetResponse>()
            assertThat(getProg.maxLevel).isEqualTo(12)

            val allTime =
                client
                    .get("/v1/leaderboard/alltime") { header(HttpHeaders.Authorization, "Bearer bearer_valid_puser") }
                    .body<AllTimeLeaderboardResponse>()
            assertThat(allTime.myEntry?.score).isEqualTo(8)
        }

    @Test
    fun `billing verify enforces gated SKUs, forged rejection, pending, idempotency, conflict, and refund`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L)
            val billingVerifier = StubPlayBillingVerifier()
            val deps =
                ServerDependencies.createInMemory(
                    config = testConfig(),
                    timeProvider = clock,
                    playBillingVerifier = billingVerifier,
                )
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            suspend fun postVerify(
                uid: String,
                productId: String,
                token: String,
            ) = client.post("/v1/billing/verify") {
                header(HttpHeaders.Authorization, "Bearer bearer_valid_$uid")
                header("X-Play-Integrity-Token", "integrity_meets_device")
                contentType(ContentType.Application.Json)
                setBody(BillingVerifyRequest(productId, token))
            }

            val gated = postVerify("buyer1", "arrow_pass_v1_1_gated", "tok_valid_pass")
            assertThat(gated.status).isEqualTo(HttpStatusCode.BadRequest)
            assertThat(gated.body<ErrorResponse>().error.code).isEqualTo("UNSUPPORTED_PRODUCT")

            val forged = postVerify("buyer1", "remove_ads", "tok_forged_invalid")
            assertThat(forged.status).isEqualTo(HttpStatusCode.Forbidden)

            val pending = postVerify("buyer1", "hint_pack_small", "tok_pending_upi_1").body<BillingVerifyResponse>()
            assertThat(pending.verified).isFalse()
            assertThat(pending.state).isEqualTo("PENDING")

            val starter = postVerify("buyer1", "starter_pack", "tok_valid_starter").body<BillingVerifyResponse>()
            assertThat(starter.verified).isTrue()
            assertThat(starter.grantedEntitlements).containsAtLeast("remove_ads", "starter_pack", "theme:midnight_neon")

            postVerify("buyer1", "starter_pack", "tok_valid_starter")
            val progIdempotent = deps.progressRepository.getProgress("buyer1")
            assertThat(progIdempotent.inventory.hints).isEqualTo(8)
            assertThat(progIdempotent.inventory.undos).isEqualTo(8)
            assertThat(progIdempotent.removeAds).isTrue()

            val conflict = postVerify("buyer2", "starter_pack", "tok_valid_starter")
            assertThat(conflict.status).isEqualTo(HttpStatusCode.Conflict)
            assertThat(conflict.body<ErrorResponse>().error.code).isEqualTo("PURCHASE_TOKEN_CONFLICT")

            billingVerifier.setTokenState("tok_valid_starter", BillingVerificationResult.Voided)
            val voided = postVerify("buyer1", "starter_pack", "tok_valid_starter").body<BillingVerifyResponse>()
            assertThat(voided.verified).isFalse()
            assertThat(voided.state).isEqualTo("VOIDED")

            val progVoided = deps.progressRepository.getProgress("buyer1")
            assertThat(progVoided.removeAds).isFalse()
            assertThat(progVoided.starterPackOwned).isFalse()
            assertThat(progVoided.inventory.unlockedThemes).doesNotContain("midnight_neon")
        }

    @Test
    fun `config endpoint and rate limiter return expected responses and 429 Retry-After`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L)
            val deps = ServerDependencies.createInMemory(config = testConfig(perUserLimit = 2), timeProvider = clock)
            application { arrowflowModule(deps, enableCallLogging = false) }
            val client = jsonClient()

            val cfg = client.get("/v1/config")
            assertThat(cfg.status).isEqualTo(HttpStatusCode.OK)
            val cfgBody = cfg.body<ConfigResponse>()
            assertThat(cfgBody.minSupportedVersion).isEqualTo(1)
            assertThat(cfgBody.featureFlags.arrowPassEnabled).isFalse()

            repeat(2) {
                val ok =
                    client.get("/v1/daily/today") {
                        header(HttpHeaders.Authorization, "Bearer bearer_valid_rluser")
                    }
                assertThat(ok.status).isEqualTo(HttpStatusCode.OK)
            }

            val limited =
                client.get("/v1/daily/today") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_rluser")
                }
            assertThat(limited.status).isEqualTo(HttpStatusCode.TooManyRequests)
            assertThat(limited.headers[HttpHeaders.RetryAfter]?.toIntOrNull()).isGreaterThan(0)
            assertThat(limited.body<ErrorResponse>().error.code).isEqualTo("RATE_LIMITED")

            clock.advanceBy(61_000L)
            val reset =
                client.get("/v1/daily/today") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_rluser")
                }
            assertThat(reset.status).isEqualTo(HttpStatusCode.OK)
        }
}
