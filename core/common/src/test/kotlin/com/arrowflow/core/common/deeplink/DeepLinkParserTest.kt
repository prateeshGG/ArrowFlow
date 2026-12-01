package com.arrowflow.core.common.deeplink

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class DeepLinkParserTest {
    @Test
    fun `parses valid daily challenge URIs`() {
        assertThat(DeepLinkParser.parse("arrowflow://daily"))
            .isEqualTo(DeepLinkRoute.DailyChallenge(dateUtc = null))
        assertThat(DeepLinkParser.parse("arrowflow://daily?date=2026-12-01"))
            .isEqualTo(DeepLinkRoute.DailyChallenge(dateUtc = "2026-12-01"))
        assertThat(DeepLinkParser.parse("https://arrowflow.app/daily"))
            .isEqualTo(DeepLinkRoute.DailyChallenge(dateUtc = null))
        assertThat(DeepLinkParser.parse("https://arrowflow.app/daily?date=2026-12-01"))
            .isEqualTo(DeepLinkRoute.DailyChallenge(dateUtc = "2026-12-01"))
        assertThat(DeepLinkParser.parse("https://arrowflow.app/daily/2026-12-01"))
            .isEqualTo(DeepLinkRoute.DailyChallenge(dateUtc = "2026-12-01"))
    }

    @Test
    fun `parses valid friend invite URIs`() {
        assertThat(DeepLinkParser.parse("arrowflow://invite?code=AF_987XYZ"))
            .isEqualTo(DeepLinkRoute.FriendInvite(inviteCode = "AF_987XYZ"))
        assertThat(DeepLinkParser.parse("https://arrowflow.app/invite/TEAM-42"))
            .isEqualTo(DeepLinkRoute.FriendInvite(inviteCode = "TEAM-42"))
        assertThat(DeepLinkParser.parse("arrowflow://invite/ABC?code=ABC"))
            .isEqualTo(DeepLinkRoute.FriendInvite(inviteCode = "ABC"))
    }

    @Test
    fun `parses valid campaign level URIs`() {
        assertThat(DeepLinkParser.parse("arrowflow://level/15"))
            .isEqualTo(DeepLinkRoute.CampaignLevel(levelIndex = 15))
        assertThat(DeepLinkParser.parse("arrowflow://level?id=7"))
            .isEqualTo(DeepLinkRoute.CampaignLevel(levelIndex = 7))
        assertThat(DeepLinkParser.parse("https://arrowflow.app/level/100"))
            .isEqualTo(DeepLinkRoute.CampaignLevel(levelIndex = 100))
        assertThat(DeepLinkParser.parse("arrowflow://level/5?id=5"))
            .isEqualTo(DeepLinkRoute.CampaignLevel(levelIndex = 5))
    }

    @Test
    fun `rejects invalid, non-positive, conflicting, userinfo, and malformed URIs safely`() {
        val invalidUris =
            listOf(
                null,
                "",
                "   ",
                "not a valid uri :::",
                "http://arrowflow.app/daily",
                "https://evil.example.com/daily",
                "https://user@arrowflow.app/daily/2026-12-01",
                "https://user:pass@arrowflow.app/invite/TEAM-42",
                "arrowflow://user@daily",
                "arrowflow://unknown/1",
                "arrowflow://level/0",
                "arrowflow://level/-5",
                "arrowflow://level/+5",
                "arrowflow://level?id=+5",
                "arrowflow://level/5?id=99",
                "https://arrowflow.app/level/5?id=99",
                "arrowflow://level/abc",
                "arrowflow://invite?code=",
                "arrowflow://invite/ABC?code=XYZ",
                "https://arrowflow.app/invite/ABC?code=XYZ",
                "arrowflow://invite/ABC?code=",
                "arrowflow://invite/!@#",
                "arrowflow://daily/2026-03-01?date=2026-03-02",
                "https://arrowflow.app/daily?date=2026-02-30",
                "https://arrowflow.app/daily?date=bad",
                "https://arrowflow.app/daily?date=",
                "https://arrowflow.app/level/1/extra",
            )
        invalidUris.forEach { raw ->
            assertThat(DeepLinkParser.parse(raw)).isNull()
        }
    }
}
