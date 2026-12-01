package com.arrowflow.e2e.server.contract

import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.levelgen.GeneratorConfig
import com.arrowflow.core.levelgen.LevelGenerator
import com.arrowflow.server.ServerDependencies
import com.arrowflow.server.arrowflowModule
import com.arrowflow.server.config.ServerConfig
import com.arrowflow.server.domain.DailyChallengeService
import com.arrowflow.server.domain.DailyTapDto
import com.arrowflow.server.domain.DailyTodayResponse
import com.arrowflow.server.security.StubPlayBillingVerifier
import com.arrowflow.server.security.StubPlayIntegrityVerifier
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.File

internal object ContractTestSupport {
    private const val DEFAULT_STEP_MS: Long = 200L
    const val HEADER_INTEGRITY: String = "X-Play-Integrity-Token"
    const val VALID_INTEGRITY: String = StubPlayIntegrityVerifier.TOKEN_PASS_DEVICE
    const val TAMPERED_INTEGRITY: String = StubPlayIntegrityVerifier.TOKEN_FAIL
    val json: Json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    fun fixturesDir(): File {
        val raw = System.getProperty("arrowflow.fixturesDir") ?: "e2e-tests/fixtures"
        return File(raw)
    }

    fun loadJsonFixture(relPath: String): JsonObject =
        json.parseToJsonElement(File(fixturesDir(), relPath).readText(Charsets.UTF_8)).jsonObject

    fun runContractTest(
        config: ServerConfig = ServerConfig(dailySeedSalt = "test-salt"),
        timeProvider: FakeTimeProvider = FakeTimeProvider(),
        billingVerifier: StubPlayBillingVerifier = StubPlayBillingVerifier(),
        block: suspend ApplicationTestBuilder.(HttpClient, ServerDependencies) -> Unit,
    ) {
        val deps =
            ServerDependencies.createInMemory(
                config = config,
                timeProvider = timeProvider,
                playBillingVerifier = billingVerifier,
            )
        testApplication {
            application {
                arrowflowModule(deps = deps, enableCallLogging = false)
            }
            val client =
                createClient {
                    install(ContentNegotiation) {
                        json(json)
                    }
                }
            block(client, deps)
        }
    }

    suspend fun fetchDailyToday(
        client: HttpClient,
        token: String = "bearer_valid_user_test_1",
    ): DailyTodayResponse =
        client
            .get("/v1/daily/today") {
                bearer(token)
            }.body()

    fun solveDailyTaps(
        today: DailyTodayResponse,
        stepMs: Long = DEFAULT_STEP_MS,
    ): List<DailyTapDto> {
        val band = DailyChallengeService.bandFromDifficultyTag(today.difficultyTag)
        val generated =
            LevelGenerator.generateFromSeed(
                seed = today.seed,
                band = band,
                id = "daily-${today.dateUtc}",
                config = GeneratorConfig(generatorVersion = today.generatorVersion),
            )
        return generated.solutionOrder.mapIndexed { idx, arrowId ->
            DailyTapDto(
                tMs = stepMs * (idx + 1).toLong(),
                arrowId = arrowId,
            )
        }
    }

    fun HttpRequestBuilder.bearer(token: String) {
        header(HttpHeaders.Authorization, "Bearer $token")
    }

    fun HttpRequestBuilder.jsonBody() {
        contentType(ContentType.Application.Json)
    }
}
