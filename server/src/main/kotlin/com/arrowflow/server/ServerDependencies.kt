package com.arrowflow.server

import com.arrowflow.core.common.moderation.DefaultProfanityFilter
import com.arrowflow.core.common.moderation.ProfanityFilter
import com.arrowflow.core.common.time.SystemTimeProvider
import com.arrowflow.core.common.time.TimeProvider
import com.arrowflow.server.config.ServerConfig
import com.arrowflow.server.config.VerificationMode
import com.arrowflow.server.domain.BillingService
import com.arrowflow.server.domain.ConfigService
import com.arrowflow.server.domain.DailyChallengeService
import com.arrowflow.server.domain.LeaderboardService
import com.arrowflow.server.domain.ProfileAndFriendsService
import com.arrowflow.server.domain.ProgressService
import com.arrowflow.server.persistence.BillingRepository
import com.arrowflow.server.persistence.DailyRepository
import com.arrowflow.server.persistence.FriendsRepository
import com.arrowflow.server.persistence.InMemoryBillingRepository
import com.arrowflow.server.persistence.InMemoryDailyRepository
import com.arrowflow.server.persistence.InMemoryDatabaseState
import com.arrowflow.server.persistence.InMemoryFriendsRepository
import com.arrowflow.server.persistence.InMemoryLeaderboardStore
import com.arrowflow.server.persistence.InMemoryProgressRepository
import com.arrowflow.server.persistence.InMemoryReportRepository
import com.arrowflow.server.persistence.InMemoryUserRepository
import com.arrowflow.server.persistence.LeaderboardStore
import com.arrowflow.server.persistence.PostgresBillingRepository
import com.arrowflow.server.persistence.PostgresDailyRepository
import com.arrowflow.server.persistence.PostgresDatabase
import com.arrowflow.server.persistence.PostgresFriendsRepository
import com.arrowflow.server.persistence.PostgresProgressRepository
import com.arrowflow.server.persistence.PostgresReportRepository
import com.arrowflow.server.persistence.PostgresUserRepository
import com.arrowflow.server.persistence.ProgressRepository
import com.arrowflow.server.persistence.RedisLeaderboardCache
import com.arrowflow.server.persistence.ReportRepository
import com.arrowflow.server.persistence.UserRepository
import com.arrowflow.server.security.AppCheckVerifier
import com.arrowflow.server.security.AuthVerifier
import com.arrowflow.server.security.DefaultAppCheckVerifier
import com.arrowflow.server.security.FirebaseAuthVerifier
import com.arrowflow.server.security.HttpPlayBillingVerifier
import com.arrowflow.server.security.HttpPlayIntegrityVerifier
import com.arrowflow.server.security.PlayBillingVerifier
import com.arrowflow.server.security.PlayIntegrityVerifier
import com.arrowflow.server.security.RateLimitConfig
import com.arrowflow.server.security.RateLimiter
import com.arrowflow.server.security.StubAuthVerifier
import com.arrowflow.server.security.StubPlayBillingVerifier
import com.arrowflow.server.security.StubPlayIntegrityVerifier
import com.google.auth.oauth2.GoogleCredentials
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.Closeable
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation as ClientContentNegotiation

public class ServerDependencies(
    public val config: ServerConfig,
    public val timeProvider: TimeProvider,
    public val authVerifier: AuthVerifier,
    public val playIntegrityVerifier: PlayIntegrityVerifier,
    public val playBillingVerifier: PlayBillingVerifier,
    public val appCheckVerifier: AppCheckVerifier,
    public val rateLimiter: RateLimiter,
    public val userRepository: UserRepository,
    public val dailyRepository: DailyRepository,
    public val progressRepository: ProgressRepository,
    public val billingRepository: BillingRepository,
    public val friendsRepository: FriendsRepository,
    public val reportRepository: ReportRepository,
    public val leaderboardStore: LeaderboardStore,
    public val profanityFilter: ProfanityFilter,
    public val postgresHealthCheck: () -> Boolean,
    private val closeables: List<Closeable> = emptyList(),
) : Closeable {
    public val dailyChallengeService: DailyChallengeService =
        DailyChallengeService(config, timeProvider, dailyRepository, leaderboardStore)

    public val leaderboardService: LeaderboardService =
        LeaderboardService(
            config = config,
            timeProvider = timeProvider,
            leaderboardStore = leaderboardStore,
            friendsRepository = friendsRepository,
            dailyRepository = dailyRepository,
            progressRepository = progressRepository,
        )

    public val progressService: ProgressService =
        ProgressService(timeProvider, progressRepository, leaderboardStore)

    public val profileAndFriendsService: ProfileAndFriendsService =
        ProfileAndFriendsService(
            config = config,
            timeProvider = timeProvider,
            profanityFilter = profanityFilter,
            userRepository = userRepository,
            friendsRepository = friendsRepository,
            reportRepository = reportRepository,
            leaderboardStore = leaderboardStore,
        )

    public val billingService: BillingService =
        BillingService(config, timeProvider, playBillingVerifier, billingRepository)

    public val configService: ConfigService = ConfigService(config)

    override fun close() {
        closeables.forEach { closeable ->
            runCatching { closeable.close() }
        }
    }

    public companion object {
        private val serverJson =
            Json {
                encodeDefaults = true
                ignoreUnknownKeys = true
                explicitNulls = true
            }

        public fun createInMemory(
            config: ServerConfig = ServerConfig(),
            timeProvider: TimeProvider = SystemTimeProvider(),
            authVerifier: AuthVerifier = StubAuthVerifier(),
            playIntegrityVerifier: PlayIntegrityVerifier = StubPlayIntegrityVerifier(),
            playBillingVerifier: PlayBillingVerifier = StubPlayBillingVerifier(),
            appCheckVerifier: AppCheckVerifier = DefaultAppCheckVerifier(config.appCheckEnforced),
        ): ServerDependencies {
            val state = InMemoryDatabaseState()
            val userRepo = InMemoryUserRepository(state)
            val dailyRepo = InMemoryDailyRepository(state)
            val progressRepo = InMemoryProgressRepository(state)
            val billingRepo = InMemoryBillingRepository(state)
            val friendsRepo = InMemoryFriendsRepository(state)
            val reportRepo = InMemoryReportRepository(state)
            val leaderboardStore = InMemoryLeaderboardStore(dailyRepo, progressRepo, userRepo)
            return ServerDependencies(
                config = config,
                timeProvider = timeProvider,
                authVerifier = authVerifier,
                playIntegrityVerifier = playIntegrityVerifier,
                playBillingVerifier = playBillingVerifier,
                appCheckVerifier = appCheckVerifier,
                rateLimiter = RateLimiter(timeProvider, rateConfigFrom(config)),
                userRepository = userRepo,
                dailyRepository = dailyRepo,
                progressRepository = progressRepo,
                billingRepository = billingRepo,
                friendsRepository = friendsRepo,
                reportRepository = reportRepo,
                leaderboardStore = leaderboardStore,
                profanityFilter = DefaultProfanityFilter(),
                postgresHealthCheck = { true },
            )
        }

        public fun createPostgresRedis(
            config: ServerConfig,
            jdbcUrl: String,
            dbUser: String?,
            dbPassword: String?,
            redisUrl: String,
            timeProvider: TimeProvider = SystemTimeProvider(),
            authVerifier: AuthVerifier = StubAuthVerifier(),
            playIntegrityVerifier: PlayIntegrityVerifier = StubPlayIntegrityVerifier(),
            playBillingVerifier: PlayBillingVerifier = StubPlayBillingVerifier(),
            appCheckVerifier: AppCheckVerifier = DefaultAppCheckVerifier(config.appCheckEnforced),
            extraCloseables: List<Closeable> = emptyList(),
        ): ServerDependencies {
            val db = PostgresDatabase(jdbcUrl, dbUser, dbPassword)
            db.migrate()
            val userRepo = PostgresUserRepository(db)
            val dailyRepo = PostgresDailyRepository(db)
            val progressRepo = PostgresProgressRepository(db)
            val billingRepo = PostgresBillingRepository(db)
            val friendsRepo = PostgresFriendsRepository(db)
            val reportRepo = PostgresReportRepository(db)
            val redisStore = RedisLeaderboardCache(redisUrl, userRepo, dailyRepo, progressRepo, serverJson)
            return ServerDependencies(
                config = config,
                timeProvider = timeProvider,
                authVerifier = authVerifier,
                playIntegrityVerifier = playIntegrityVerifier,
                playBillingVerifier = playBillingVerifier,
                appCheckVerifier = appCheckVerifier,
                rateLimiter = RateLimiter(timeProvider, rateConfigFrom(config)),
                userRepository = userRepo,
                dailyRepository = dailyRepo,
                progressRepository = progressRepo,
                billingRepository = billingRepo,
                friendsRepository = friendsRepo,
                reportRepository = reportRepo,
                leaderboardStore = redisStore,
                profanityFilter = DefaultProfanityFilter(),
                postgresHealthCheck = { db.isHealthy() },
                closeables = listOf(redisStore, db) + extraCloseables,
            )
        }

        public fun createFromConfig(
            config: ServerConfig,
            timeProvider: TimeProvider = SystemTimeProvider(),
        ): ServerDependencies {
            val closeables = ArrayList<Closeable>()
            val needsHttpClient =
                config.integrityMode == VerificationMode.FIREBASE_PROD ||
                    config.billingMode == VerificationMode.FIREBASE_PROD
            val httpClient =
                if (needsHttpClient) {
                    HttpClient(CIO) {
                        install(ClientContentNegotiation) {
                            json(serverJson)
                        }
                    }.also { closeables.add(it) }
                } else {
                    null
                }

            val authVerifier =
                if (config.authMode == VerificationMode.FIREBASE_PROD) {
                    FirebaseAuthVerifier(initFirebaseAuth(config.firebaseProjectId))
                } else {
                    StubAuthVerifier()
                }
            val integrityVerifier =
                if (config.integrityMode == VerificationMode.FIREBASE_PROD && httpClient != null) {
                    HttpPlayIntegrityVerifier(
                        httpClient = httpClient,
                        defaultPackageName = config.androidPackageName,
                        accessTokenProvider = googleScopeTokenProvider("https://www.googleapis.com/auth/playintegrity"),
                    )
                } else {
                    StubPlayIntegrityVerifier()
                }
            val billingVerifier =
                if (config.billingMode == VerificationMode.FIREBASE_PROD && httpClient != null) {
                    HttpPlayBillingVerifier(
                        httpClient = httpClient,
                        packageName = config.androidPackageName,
                        accessTokenProvider =
                            googleScopeTokenProvider("https://www.googleapis.com/auth/androidpublisher"),
                    )
                } else {
                    StubPlayBillingVerifier()
                }
            val appCheckVerifier = DefaultAppCheckVerifier(enforced = config.appCheckEnforced)

            val dbUrl = config.databaseUrl
            val redisUrl = config.redisUrl
            return if (!dbUrl.isNullOrBlank() && !redisUrl.isNullOrBlank()) {
                createPostgresRedis(
                    config = config,
                    jdbcUrl = dbUrl,
                    dbUser = config.databaseUser,
                    dbPassword = config.databasePassword,
                    redisUrl = redisUrl,
                    timeProvider = timeProvider,
                    authVerifier = authVerifier,
                    playIntegrityVerifier = integrityVerifier,
                    playBillingVerifier = billingVerifier,
                    appCheckVerifier = appCheckVerifier,
                    extraCloseables = closeables,
                )
            } else {
                createInMemory(
                    config = config,
                    timeProvider = timeProvider,
                    authVerifier = authVerifier,
                    playIntegrityVerifier = integrityVerifier,
                    playBillingVerifier = billingVerifier,
                    appCheckVerifier = appCheckVerifier,
                )
            }
        }

        private fun rateConfigFrom(config: ServerConfig): RateLimitConfig =
            RateLimitConfig(
                perUserPerMinute = config.perUserPerMinuteLimit,
                submitPerUserPerMinute = config.submitPerUserPerMinuteLimit,
                perIpPerMinute = config.perIpPerMinuteLimit,
            )

        private fun initFirebaseAuth(projectId: String?): FirebaseAuth {
            if (FirebaseApp.getApps().isEmpty()) {
                val options =
                    FirebaseOptions
                        .builder()
                        .setCredentials(GoogleCredentials.getApplicationDefault())
                        .apply {
                            if (!projectId.isNullOrBlank()) {
                                setProjectId(projectId)
                            }
                        }.build()
                FirebaseApp.initializeApp(options)
            }
            return FirebaseAuth.getInstance()
        }

        private fun googleScopeTokenProvider(scope: String): suspend () -> String? =
            {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val creds = GoogleCredentials.getApplicationDefault().createScoped(listOf(scope))
                        creds.refreshIfExpired()
                        creds.accessToken?.tokenValue
                    }.getOrNull()
                }
            }
    }
}
