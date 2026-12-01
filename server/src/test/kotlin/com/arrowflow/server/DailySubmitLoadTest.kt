package com.arrowflow.server

import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.levelgen.GeneratorConfig
import com.arrowflow.core.levelgen.LevelGenerator
import com.arrowflow.core.levelgen.SeedHasher
import com.arrowflow.server.config.ServerConfig
import com.arrowflow.server.domain.DailyChallengeService
import com.arrowflow.server.domain.DailySubmitRequest
import com.arrowflow.server.domain.DailyTapDto
import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.engine.cio.endpoint
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import java.util.concurrent.atomic.AtomicInteger

class DailySubmitLoadTest {
    @Test
    fun `embedded Netty server sustains at least 500 valid daily submissions per second with zero 5xx`() =
        runBlocking {
            val dateUtc = "2026-12-01"
            val taps = buildSolutionTaps(dateUtc)
            val deps =
                ServerDependencies.createInMemory(
                    config =
                        ServerConfig(
                            dailySeedSalt = "test-salt",
                            perUserPerMinuteLimit = 10_000,
                            submitPerUserPerMinuteLimit = 10_000,
                            perIpPerMinuteLimit = 100_000,
                        ),
                    timeProvider = FakeTimeProvider(initialEpochMs = 1_796_083_200_000L),
                )
            val server =
                embeddedServer(Netty, port = 0, host = "127.0.0.1") {
                    arrowflowModule(deps, enableCallLogging = false)
                }.start(wait = false)
            val client = createLoadClient()

            try {
                val connectors = server.engine.resolvedConnectors()
                val port = connectors.first().port
                val submitUrl = "http://127.0.0.1:$port/v1/daily/submit"

                runConcurrentBatch(client, submitUrl, dateUtc, taps, "warmup", WARMUP_REQUESTS, WARMUP_CONCURRENCY)
                val startNs = System.nanoTime()
                val (serverErrors, nonOkErrors) =
                    runConcurrentBatch(client, submitUrl, dateUtc, taps, "load", TOTAL_REQUESTS, LOAD_CONCURRENCY)
                val elapsedSec = (System.nanoTime() - startNs) / NANOS_PER_SECOND
                val throughput = TOTAL_REQUESTS / elapsedSec
                println(
                    "DailySubmitLoadTest: $TOTAL_REQUESTS requests in " +
                        "${"%.3f".format(elapsedSec)}s = ${"%.1f".format(throughput)} sub/s",
                )

                assertThat(serverErrors).isEqualTo(0)
                assertThat(nonOkErrors).isEqualTo(0)
                assertThat(throughput).isAtLeast(MIN_REQUIRED_THROUGHPUT)
            } finally {
                client.close()
                server.stop(STOP_GRACE_MS, STOP_TIMEOUT_MS)
                deps.close()
            }
        }

    private fun buildSolutionTaps(dateUtc: String): List<DailyTapDto> {
        val seed = SeedHasher.dailySeed(dateUtc, "test-salt", 1)
        val gen =
            LevelGenerator.generateFromSeed(
                seed,
                DailyChallengeService.bandFromDifficultyTag("MEDIUM"),
                "daily-$dateUtc",
                GeneratorConfig(generatorVersion = 1),
            )
        return gen.solutionOrder.mapIndexed { idx, arrowId -> DailyTapDto(tMs = 400L + idx * 200L, arrowId = arrowId) }
    }

    private fun createLoadClient(): HttpClient =
        HttpClient(CIO) {
            engine {
                maxConnectionsCount = MAX_CONNECTIONS
                endpoint {
                    maxConnectionsPerRoute = MAX_CONNECTIONS_PER_ROUTE
                    keepAliveTime = KEEP_ALIVE_MS
                }
            }
            install(ContentNegotiation) {
                json(
                    Json {
                        encodeDefaults = true
                        ignoreUnknownKeys = true
                    },
                )
            }
        }

    private suspend fun runConcurrentBatch(
        client: HttpClient,
        submitUrl: String,
        dateUtc: String,
        taps: List<DailyTapDto>,
        prefix: String,
        count: Int,
        concurrency: Int,
    ): Pair<Int, Int> =
        kotlinx.coroutines.coroutineScope {
            val serverErrors = AtomicInteger(0)
            val nonOkErrors = AtomicInteger(0)
            val semaphore = Semaphore(concurrency)
            (0 until count)
                .map { i ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            val resp =
                                client.post(submitUrl) {
                                    header(HttpHeaders.Authorization, "Bearer bearer_valid_${prefix}_$i")
                                    header("X-Play-Integrity-Token", "integrity_meets_device")
                                    contentType(ContentType.Application.Json)
                                    setBody(DailySubmitRequest(dateUtc, taps))
                                }
                            if (resp.status.value >= HTTP_5XX) {
                                serverErrors.incrementAndGet()
                            } else if (resp.status != HttpStatusCode.OK) {
                                nonOkErrors.incrementAndGet()
                            }
                        }
                    }
                }.awaitAll()
            serverErrors.get() to nonOkErrors.get()
        }

    private companion object {
        private const val WARMUP_REQUESTS: Int = 100
        private const val WARMUP_CONCURRENCY: Int = 32
        private const val TOTAL_REQUESTS: Int = 2_500
        private const val LOAD_CONCURRENCY: Int = 64
        private const val MAX_CONNECTIONS: Int = 256
        private const val MAX_CONNECTIONS_PER_ROUTE: Int = 128
        private const val KEEP_ALIVE_MS: Long = 10_000L
        private const val STOP_GRACE_MS: Long = 250L
        private const val STOP_TIMEOUT_MS: Long = 500L
        private const val HTTP_5XX: Int = 500
        private const val NANOS_PER_SECOND: Double = 1_000_000_000.0
        private const val MIN_REQUIRED_THROUGHPUT: Double = 500.0
    }
}
