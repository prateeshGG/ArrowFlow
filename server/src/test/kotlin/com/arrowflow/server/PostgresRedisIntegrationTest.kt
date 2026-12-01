package com.arrowflow.server

import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.levelgen.GeneratorConfig
import com.arrowflow.core.levelgen.LevelGenerator
import com.arrowflow.core.levelgen.SeedHasher
import com.arrowflow.server.config.ServerConfig
import com.arrowflow.server.domain.AddFriendRequest
import com.arrowflow.server.domain.BillingVerifyRequest
import com.arrowflow.server.domain.BillingVerifyResponse
import com.arrowflow.server.domain.DailyChallengeService
import com.arrowflow.server.domain.DailyLeaderboardResponse
import com.arrowflow.server.domain.DailySubmitRequest
import com.arrowflow.server.domain.DailySubmitResponse
import com.arrowflow.server.domain.DailyTapDto
import com.arrowflow.server.domain.DeleteProfileResponse
import com.arrowflow.server.domain.InventoryDeltaDto
import com.arrowflow.server.domain.ProfileUpdateRequest
import com.arrowflow.server.domain.ProfileUpdateResponse
import com.arrowflow.server.domain.ProgressSyncRequest
import com.arrowflow.server.domain.ReadyResponse
import com.arrowflow.server.persistence.RedisLeaderboardCache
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
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.utility.DockerImageName

@Tag("testcontainers")
@Testcontainers
class PostgresRedisIntegrationTest {
    @Container
    private val postgres =
        PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"))
            .withDatabaseName("arrowflow")
            .withUsername("arrowflow")
            .withPassword("arrowflow_test")

    @Container
    private val redis =
        GenericContainer(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(REDIS_PORT)

    @Test
    fun `flyway migration, persistence, 35d redis TTL, FLUSHALL rebuild, and DELETE profile work end to end`() =
        testApplication {
            val clock = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L)
            val billingVerifier = StubPlayBillingVerifier()
            val deps =
                ServerDependencies.createPostgresRedis(
                    config = ServerConfig(dailySeedSalt = "test-salt"),
                    jdbcUrl = postgres.jdbcUrl,
                    dbUser = postgres.username,
                    dbPassword = postgres.password,
                    redisUrl = "redis://${redis.host}:${redis.getMappedPort(REDIS_PORT)}",
                    timeProvider = clock,
                    playBillingVerifier = billingVerifier,
                )

            try {
                application { arrowflowModule(deps, enableCallLogging = false) }
                val client =
                    createClient {
                        install(ContentNegotiation) {
                            json(
                                Json {
                                    encodeDefaults = true
                                    ignoreUnknownKeys = true
                                },
                            )
                        }
                    }

                verifyReadinessAndProfiles(client)
                verifyBillingAndSync(client, deps, billingVerifier)
                verifyDailyRedisTtlAndFlushallRebuild(client, deps, "2026-12-01")
                verifyDeleteProfileCascade(client, deps, "2026-12-01")
            } finally {
                deps.close()
            }
        }

    private suspend fun verifyReadinessAndProfiles(client: HttpClient) {
        val ready = client.get("/ready")
        assertThat(ready.status).isEqualTo(HttpStatusCode.OK)
        assertThat(ready.body<ReadyResponse>()).isEqualTo(ReadyResponse("ready", "up", "up"))

        client.post("/v1/profile") {
            header(HttpHeaders.Authorization, "Bearer bearer_valid_pg_u1")
            contentType(ContentType.Application.Json)
            setBody(ProfileUpdateRequest("PgOne", 1, "IN"))
        }
        val p2 =
            client
                .post("/v1/profile") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_pg_u2")
                    contentType(ContentType.Application.Json)
                    setBody(ProfileUpdateRequest("PgTwo", 2, "US"))
                }.body<ProfileUpdateResponse>()

        client.post("/v1/friends") {
            header(HttpHeaders.Authorization, "Bearer bearer_valid_pg_u1")
            contentType(ContentType.Application.Json)
            setBody(AddFriendRequest(friendCode = p2.friendCode))
        }
    }

    private suspend fun verifyBillingAndSync(
        client: HttpClient,
        deps: ServerDependencies,
        billingVerifier: StubPlayBillingVerifier,
    ) {
        client.post("/v1/progress/sync") {
            header(HttpHeaders.Authorization, "Bearer bearer_valid_pg_u1")
            contentType(ContentType.Application.Json)
            setBody(
                ProgressSyncRequest(
                    maxLevel = 5,
                    levelStars = mapOf(1 to 3, 2 to 2),
                    inventoryDeltas = listOf(InventoryDeltaDto("pg-d1", "COINS", 100, "win", 100L)),
                ),
            )
        }
        val buy =
            client
                .post("/v1/billing/verify") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_pg_u1")
                    header("X-Play-Integrity-Token", "integrity_meets_device")
                    contentType(ContentType.Application.Json)
                    setBody(BillingVerifyRequest("remove_ads", "tok_valid_pg_rmads"))
                }.body<BillingVerifyResponse>()
        assertThat(buy.verified).isTrue()

        billingVerifier.setTokenState("tok_valid_pg_rmads", BillingVerificationResult.Voided)
        client.post("/v1/billing/verify") {
            header(HttpHeaders.Authorization, "Bearer bearer_valid_pg_u1")
            header("X-Play-Integrity-Token", "integrity_meets_device")
            contentType(ContentType.Application.Json)
            setBody(BillingVerifyRequest("remove_ads", "tok_valid_pg_rmads"))
        }
        assertThat(deps.progressRepository.getProgress("pg_u1").removeAds).isFalse()
    }

    private suspend fun verifyDailyRedisTtlAndFlushallRebuild(
        client: HttpClient,
        deps: ServerDependencies,
        dateUtc: String,
    ) {
        val seed = SeedHasher.dailySeed(dateUtc, "test-salt", 1)
        val gen =
            LevelGenerator.generateFromSeed(
                seed,
                DailyChallengeService.bandFromDifficultyTag("MEDIUM"),
                "daily-$dateUtc",
                GeneratorConfig(generatorVersion = 1),
            )
        val fastTaps = gen.solutionOrder.mapIndexed { idx, id -> DailyTapDto(400L + idx * 200L, id) }
        val slowTaps = gen.solutionOrder.mapIndexed { idx, id -> DailyTapDto(400L + idx * 5_000L, id) }

        val sub1 =
            client
                .post("/v1/daily/submit") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_pg_u1")
                    header("X-Play-Integrity-Token", "integrity_meets_device")
                    contentType(ContentType.Application.Json)
                    setBody(DailySubmitRequest(dateUtc, fastTaps))
                }.body<DailySubmitResponse>()
        assertThat(sub1.accepted).isTrue()

        client.post("/v1/daily/submit") {
            header(HttpHeaders.Authorization, "Bearer bearer_valid_pg_u2")
            header("X-Play-Integrity-Token", "integrity_meets_device")
            contentType(ContentType.Application.Json)
            setBody(DailySubmitRequest(dateUtc, slowTaps))
        }

        val cache = deps.leaderboardStore as RedisLeaderboardCache
        cache.jedisPool.resource.use { jedis ->
            val ttl = jedis.ttl(RedisLeaderboardCache.dailyKey(dateUtc))
            assertThat(ttl).isGreaterThan(MIN_EXPECTED_TTL_SEC)
            assertThat(ttl).isAtMost(RedisLeaderboardCache.DAILY_TTL_SECONDS)
            jedis.flushAll()
            assertThat(jedis.zcard(RedisLeaderboardCache.ALLTIME_KEY)).isEqualTo(0L)
        }

        deps.leaderboardService.rebuildFromPostgres()

        cache.jedisPool.resource.use { jedis ->
            assertThat(jedis.ttl(RedisLeaderboardCache.dailyKey(dateUtc))).isGreaterThan(MIN_EXPECTED_TTL_SEC)
            assertThat(jedis.zcard(RedisLeaderboardCache.ALLTIME_KEY)).isEqualTo(2L)
        }

        val rebuiltLb =
            client
                .get("/v1/leaderboard/daily?date=$dateUtc&scope=global") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_pg_u2")
                }.body<DailyLeaderboardResponse>()
        assertThat(rebuiltLb.entries.map { it.userId }).containsExactly("pg_u1", "pg_u2").inOrder()
    }

    private suspend fun verifyDeleteProfileCascade(
        client: HttpClient,
        deps: ServerDependencies,
        dateUtc: String,
    ) {
        val delResp = client.delete("/v1/profile") { header(HttpHeaders.Authorization, "Bearer bearer_valid_pg_u1") }
        assertThat(delResp.body<DeleteProfileResponse>().deleted).isTrue()
        assertThat(deps.userRepository.findById("pg_u1")).isNull()

        val afterDeleteLb =
            client
                .get("/v1/leaderboard/daily?date=$dateUtc&scope=global") {
                    header(HttpHeaders.Authorization, "Bearer bearer_valid_pg_u2")
                }.body<DailyLeaderboardResponse>()
        assertThat(afterDeleteLb.entries.map { it.userId }).containsExactly("pg_u2")
    }

    private companion object {
        private const val REDIS_PORT: Int = 6379
        private const val MIN_EXPECTED_TTL_SEC: Long = 2_900_000L
    }
}
