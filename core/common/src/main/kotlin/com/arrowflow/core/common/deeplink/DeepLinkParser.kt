package com.arrowflow.core.common.deeplink

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.Locale

/**
 * Validated deep-link destinations supported by ArrowFlow.
 */
public sealed interface DeepLinkRoute {
    public data class DailyChallenge(
        public val dateUtc: String? = null,
    ) : DeepLinkRoute

    public data class FriendInvite(
        public val inviteCode: String,
    ) : DeepLinkRoute

    public data class CampaignLevel(
        public val levelIndex: Int,
    ) : DeepLinkRoute
}

/**
 * Pure-JVM deep-link parser supporting `arrowflow://` custom scheme and
 * `https://arrowflow.app/` App Links while rejecting invalid or malformed inputs.
 */
public object DeepLinkParser {
    private const val CUSTOM_SCHEME = "arrowflow"
    private const val WEB_SCHEME = "https"
    private const val WEB_HOST = "arrowflow.app"

    private val DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")
    private val INVITE_CODE_REGEX = Regex("""^[A-Za-z0-9_-]{3,32}$""")
    private val DIGITS_ONLY_REGEX = Regex("""^\d+$""")

    public fun parse(rawUri: String?): DeepLinkRoute? {
        val trimmed = rawUri?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return null
        }

        val uri = runCatching { URI.create(trimmed) }.getOrNull() ?: return null
        if (uri.userInfo != null || uri.rawUserInfo != null) {
            return null
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()

        val (routeName, tailSegments) = extractRouteParts(scheme, host, uri) ?: return null
        val queryParams = parseQueryParams(uri.rawQuery)

        return when (routeName) {
            "daily" -> parseDaily(tailSegments, queryParams)
            "invite" -> parseInvite(tailSegments, queryParams)
            "level" -> parseLevel(tailSegments, queryParams)
            else -> null
        }
    }

    private fun extractRouteParts(
        scheme: String,
        host: String,
        uri: URI,
    ): Pair<String, List<String>>? {
        val pathSegments =
            uri.path
                .orEmpty()
                .split('/')
                .filter { it.isNotEmpty() }

        return when {
            scheme == CUSTOM_SCHEME && host.isNotEmpty() -> {
                host to pathSegments
            }
            scheme == WEB_SCHEME && host == WEB_HOST && pathSegments.isNotEmpty() -> {
                pathSegments.first().lowercase(Locale.ROOT) to pathSegments.drop(1)
            }
            else -> null
        }
    }

    private fun parseDaily(
        tailSegments: List<String>,
        queryParams: Map<String, String>,
    ): DeepLinkRoute.DailyChallenge? {
        if (tailSegments.size > 1) {
            return null
        }
        val segmentDate = tailSegments.firstOrNull()
        val queryDate = queryParams["date"]
        val hasInvalidConflict = segmentDate != null && queryDate != null && segmentDate != queryDate
        val rawDate = segmentDate ?: queryDate
        if (hasInvalidConflict) {
            return null
        }
        if (rawDate == null && queryParams.containsKey("date")) {
            return null
        }
        if (rawDate != null && !isValidIsoDate(rawDate)) {
            return null
        }
        return DeepLinkRoute.DailyChallenge(dateUtc = rawDate)
    }

    private fun parseInvite(
        tailSegments: List<String>,
        queryParams: Map<String, String>,
    ): DeepLinkRoute.FriendInvite? {
        if (tailSegments.size > 1) {
            return null
        }
        val segmentCode = tailSegments.firstOrNull()
        val queryCode = queryParams["code"]
        if (segmentCode != null && queryCode != null && segmentCode != queryCode) {
            return null
        }
        val code = segmentCode ?: queryCode ?: return null
        return if (INVITE_CODE_REGEX.matches(code)) {
            DeepLinkRoute.FriendInvite(inviteCode = code)
        } else {
            null
        }
    }

    private fun parseLevel(
        tailSegments: List<String>,
        queryParams: Map<String, String>,
    ): DeepLinkRoute.CampaignLevel? {
        if (tailSegments.size > 1) {
            return null
        }
        val segmentId = tailSegments.firstOrNull()
        val queryId = queryParams["id"]
        if (segmentId != null && queryId != null && segmentId != queryId) {
            return null
        }
        val rawId = segmentId ?: queryId ?: return null
        if (!DIGITS_ONLY_REGEX.matches(rawId)) {
            return null
        }
        val parsed = rawId.toIntOrNull() ?: return null
        return if (parsed > 0) {
            DeepLinkRoute.CampaignLevel(levelIndex = parsed)
        } else {
            null
        }
    }

    private fun isValidIsoDate(rawDate: String): Boolean {
        if (!DATE_REGEX.matches(rawDate)) {
            return false
        }
        return runCatching { LocalDate.parse(rawDate) }.isSuccess
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) {
            return emptyMap()
        }
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) {
                continue
            }
            val separatorIndex = pair.indexOf('=')
            val rawKey = if (separatorIndex >= 0) pair.substring(0, separatorIndex) else pair
            val rawVal = if (separatorIndex >= 0) pair.substring(separatorIndex + 1) else ""
            val key = decodeUtf8(rawKey)
            val value = decodeUtf8(rawVal)
            if (key.isNotEmpty()) {
                result[key] = value
            }
        }
        return result
    }

    private fun decodeUtf8(value: String): String =
        runCatching {
            URLDecoder.decode(value, StandardCharsets.UTF_8.name())
        }.getOrDefault(value)
}
