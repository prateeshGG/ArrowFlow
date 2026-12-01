package com.arrowflow.server.security

import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

public sealed interface IntegrityResult {
    public data class Pass(
        public val verdict: String,
    ) : IntegrityResult

    public data class Fail(
        public val reason: String,
    ) : IntegrityResult
}

public interface PlayIntegrityVerifier {
    public suspend fun verify(
        token: String,
        expectedPackage: String? = null,
    ): IntegrityResult
}

@Serializable
private data class DecodeIntegrityRequest(
    @SerialName("integrity_token")
    val integrityToken: String,
)

/**
 * Production Google Play Integrity API verifier (`playintegrity.googleapis.com/v1`).
 */
public class HttpPlayIntegrityVerifier(
    private val httpClient: HttpClient,
    private val defaultPackageName: String,
    private val accessTokenProvider: suspend () -> String?,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : PlayIntegrityVerifier {
    override suspend fun verify(
        token: String,
        expectedPackage: String?,
    ): IntegrityResult {
        if (token.isBlank()) {
            return IntegrityResult.Fail("MISSING_INTEGRITY_TOKEN")
        }
        val accessToken = accessTokenProvider() ?: return IntegrityResult.Fail("MISSING_SERVICE_CREDENTIALS")
        val pkg = expectedPackage ?: defaultPackageName
        val url = "https://playintegrity.googleapis.com/v1/$pkg:decodeIntegrityToken"
        val response =
            runCatching {
                httpClient.post(url) {
                    bearerAuth(accessToken)
                    contentType(ContentType.Application.Json)
                    setBody(DecodeIntegrityRequest(token))
                }
            }.getOrElse { ex ->
                return IntegrityResult.Fail("INTEGRITY_API_ERROR:${ex.message}")
            }

        if (!response.status.isSuccess()) {
            return IntegrityResult.Fail("INTEGRITY_HTTP_${response.status.value}")
        }
        val body = response.bodyAsText()
        return parseVerdict(body, pkg)
    }

    private fun parseVerdict(
        body: String,
        expectedPackage: String,
    ): IntegrityResult {
        val root =
            runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                ?: return IntegrityResult.Fail("MALFORMED_INTEGRITY_RESPONSE")
        val payload = root["tokenPayloadExternal"]?.jsonObject ?: return IntegrityResult.Fail("MISSING_PAYLOAD")
        val requestPkg =
            payload["requestDetails"]
                ?.jsonObject
                ?.get("requestPackageName")
                ?.jsonPrimitive
                ?.content
        if (requestPkg != null && requestPkg != expectedPackage) {
            return IntegrityResult.Fail("PACKAGE_MISMATCH")
        }
        val verdicts =
            payload["deviceIntegrity"]
                ?.jsonObject
                ?.get("deviceRecognitionVerdict")
                ?.jsonArray
                ?.map { it.jsonPrimitive.content }
                .orEmpty()
        val matched = verdicts.firstOrNull { it in ACCEPTED_VERDICTS }
        return if (matched != null) {
            IntegrityResult.Pass(matched)
        } else {
            IntegrityResult.Fail("DEVICE_INTEGRITY_NOT_MET")
        }
    }

    private companion object {
        private val ACCEPTED_VERDICTS =
            setOf("MEETS_DEVICE_INTEGRITY", "MEETS_STRONG_INTEGRITY", "MEETS_BASIC_INTEGRITY")
    }
}

/**
 * Deterministic stub [PlayIntegrityVerifier] matching `FIX-DAILY-AUTH-INTEGRITY.json`.
 */
public class StubPlayIntegrityVerifier : PlayIntegrityVerifier {
    override suspend fun verify(
        token: String,
        expectedPackage: String?,
    ): IntegrityResult {
        val trimmed = token.trim()
        return when {
            trimmed == TOKEN_PASS_DEVICE || trimmed == TOKEN_PASS_STRONG ->
                IntegrityResult.Pass("MEETS_DEVICE_INTEGRITY")
            trimmed.isEmpty() -> IntegrityResult.Fail("MISSING_INTEGRITY_TOKEN")
            else -> IntegrityResult.Fail("FAILED")
        }
    }

    public companion object {
        public const val TOKEN_PASS_DEVICE: String = "integrity_meets_device"
        public const val TOKEN_PASS_STRONG: String = "integrity_meets_strong"
        public const val TOKEN_FAIL: String = "integrity_tampered"
    }
}
