package com.arrowflow.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.arrowflow.core.common.coroutines.TestDispatcherProvider
import com.arrowflow.core.common.moderation.DefaultProfanityFilter
import com.arrowflow.core.common.result.AppError
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.common.time.FakeTimeProvider
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.local.db.ProgressEntity
import com.arrowflow.core.data.local.security.LocalSecurityMetadataStore
import com.arrowflow.core.data.local.settings.UserSettingsRepository
import com.arrowflow.core.data.remote.AcceptedResponseDto
import com.arrowflow.core.data.remote.AddFriendResponseDto
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.remote.DeleteProfileResponseDto
import com.arrowflow.core.data.remote.FriendSummaryDto
import com.arrowflow.core.data.remote.FriendsListResponseDto
import com.arrowflow.core.data.remote.ProfileUpdateResponseDto
import com.arrowflow.core.data.remote.RemoveFriendResponseDto
import com.arrowflow.core.data.repository.LeaderboardAndSocialRepository
import com.arrowflow.core.data.repository.ProfileRepository
import com.arrowflow.core.data.security.FakeAuthTokenProvider
import com.arrowflow.core.data.security.FakeIntegrityTokenProvider
import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfileAndSocialRepositoryTest {
    private lateinit var database: ArrowFlowDatabase
    private lateinit var settingsRepo: UserSettingsRepository
    private lateinit var securityStore: LocalSecurityMetadataStore
    private lateinit var profileRepo: ProfileRepository
    private lateinit var socialRepo: LeaderboardAndSocialRepository
    private val dispatchers = TestDispatcherProvider()
    private val timeProvider = FakeTimeProvider()
    private val json = ArrowFlowApiClient.DEFAULT_JSON
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, ArrowFlowDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        settingsRepo = UserSettingsRepository(context, dispatchers)
        securityStore = LocalSecurityMetadataStore(context, dispatchers, timeProvider)

        val engine =
            MockEngine { req ->
                when (req.url.encodedPath) {
                    "/v1/profile" ->
                        if (req.method == HttpMethod.Delete) {
                            respond(json.encodeToString(DeleteProfileResponseDto(true)), HttpStatusCode.OK, jsonHeaders)
                        } else {
                            respond(
                                json.encodeToString(ProfileUpdateResponseDto("u1", "ArrowAce", 3, "IN", "AF_999")),
                                HttpStatusCode.OK,
                                jsonHeaders,
                            )
                        }
                    "/v1/profile/report" ->
                        respond(json.encodeToString(AcceptedResponseDto(true)), HttpStatusCode.OK, jsonHeaders)
                    "/v1/friends" ->
                        if (req.method == HttpMethod.Get) {
                            respond(
                                json.encodeToString(
                                    FriendsListResponseDto(
                                        "AF_999",
                                        "https://arrowflow.app/invite/AF_999",
                                        listOf(FriendSummaryDto("u2", "FriendOne", 1, "IN", 880, 12)),
                                    ),
                                ),
                                HttpStatusCode.OK,
                                jsonHeaders,
                            )
                        } else {
                            respond(
                                json.encodeToString(
                                    AddFriendResponseDto(true, FriendSummaryDto("u3", "FriendTwo", 2, "US", 910, 20)),
                                ),
                                HttpStatusCode.OK,
                                jsonHeaders,
                            )
                        }
                    "/v1/friends/u2" ->
                        respond(json.encodeToString(RemoveFriendResponseDto(true)), HttpStatusCode.OK, jsonHeaders)
                    else -> error("Unexpected route ${req.url.encodedPath}")
                }
            }
        val httpClient = HttpClient(engine) { install(ContentNegotiation) { json(json) } }
        val apiClient =
            ArrowFlowApiClient(
                httpClient = httpClient,
                baseUrl = "https://mock.arrowflow.test",
                authTokenProvider = FakeAuthTokenProvider(),
                integrityTokenProvider = FakeIntegrityTokenProvider(),
                dispatchers = dispatchers,
                json = json,
            )
        profileRepo =
            ProfileRepository(
                database = database,
                socialDao = database.socialAndPurchaseDao(),
                apiClient = apiClient,
                profanityFilter = DefaultProfanityFilter(),
                userSettingsRepository = settingsRepo,
                securityMetadataStore = securityStore,
                dispatchers = dispatchers,
                timeProvider = timeProvider,
            )
        socialRepo =
            LeaderboardAndSocialRepository(
                socialDao = database.socialAndPurchaseDao(),
                apiClient = apiClient,
                dispatchers = dispatchers,
                timeProvider = timeProvider,
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun profanityCheckBlocksInvalidNamesAndAccountDeletionWipesLocalState() =
        runTest(dispatchers.testDispatcher) {
            val blocked = profileRepo.updateProfile("b@d_shit_name", 1, "in") as AppResult.Error
            assertThat(blocked.error).isInstanceOf(AppError.Validation::class.java)

            val saved = profileRepo.updateProfile("ArrowAce", 3, "in") as AppResult.Success
            assertThat(saved.value.country).isEqualTo("IN")
            assertThat(database.socialAndPurchaseDao().getProfile()?.displayName).isEqualTo("ArrowAce")

            database.progressDao().upsert(ProgressEntity(levelIndex = 1, bestStars = 3))
            settingsRepo.setLanguage("hi")

            val deleted = profileRepo.deleteAccount() as AppResult.Success
            assertThat(deleted.value.deleted).isTrue()
            assertThat(database.progressDao().getAll()).isEmpty()
            assertThat(database.socialAndPurchaseDao().getProfile()).isNull()
            assertThat(settingsRepo.settings.first().language).isEmpty()
        }

    @Test
    fun friendsRefreshAddAndRemoveSyncCache() =
        runTest(dispatchers.testDispatcher) {
            socialRepo.refreshFriends()
            assertThat(socialRepo.observeFriends().first().map { it.userId }).containsExactly("u2")

            socialRepo.addFriendByCode("AF_FRIEND2")
            assertThat(socialRepo.observeFriends().first().map { it.userId }).containsExactly("u3", "u2")

            socialRepo.removeFriend("u2")
            assertThat(socialRepo.observeFriends().first().map { it.userId }).containsExactly("u3")
        }
}
