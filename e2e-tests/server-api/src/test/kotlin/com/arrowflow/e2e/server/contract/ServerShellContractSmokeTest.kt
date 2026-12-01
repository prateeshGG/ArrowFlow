package com.arrowflow.e2e.server.contract

import com.arrowflow.core.common.deeplink.DeepLinkParser
import com.arrowflow.core.common.deeplink.DeepLinkRoute
import com.arrowflow.core.common.moderation.DefaultProfanityFilter
import com.arrowflow.core.engine.Arrow
import com.arrowflow.core.engine.Cell
import com.arrowflow.core.engine.Dir
import com.arrowflow.core.engine.EngineJson
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.LevelMeta
import com.arrowflow.core.engine.ReplayValidator
import com.arrowflow.core.engine.TapEvent
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test

@Tag("ktor-embedded")
class ServerShellContractSmokeTest {
    @Test
    fun `server classpath exposes core engine common and serialization cleanly`() {
        val serverClass = Class.forName("com.arrowflow.server.ServerMainKt")
        assertThat(serverClass).isNotNull()

        val level =
            Level(
                id = "smoke-1",
                seed = 1L,
                width = 4,
                height = 4,
                arrows =
                    listOf(
                        Arrow(id = 1, cells = listOf(Cell(0, 0), Cell(1, 0)), dir = Dir.RIGHT),
                    ),
                meta =
                    LevelMeta(
                        difficulty = 5f,
                        chainDepth = 1,
                        minFreeMoves = 1,
                        avgFreeMoves = 1f,
                        generatorVersion = 1,
                    ),
            )
        val encoded = EngineJson.encodeLevel(level)
        val decoded = EngineJson.decodeLevel(encoded)
        assertThat(decoded).isEqualTo(level)

        val replay = ReplayValidator.replay(level, listOf(TapEvent(tMs = 200L, arrowId = 1)))
        assertThat(replay.won).isTrue()
        assertThat(replay.mistakes).isEqualTo(0)

        assertThat(DefaultProfanityFilter().isValidDisplayName("ServerPlayer")).isTrue()
        assertThat(DeepLinkParser.parse("arrowflow://daily?date=2026-12-01"))
            .isEqualTo(DeepLinkRoute.DailyChallenge("2026-12-01"))
    }
}
