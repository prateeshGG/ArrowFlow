package com.arrowflow.core.levelgen

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class DeterministicRngAndHasherTest {
    @Test
    fun `SplitMix64 produces deterministic unbiased outputs across instances`() {
        val a = SplitMix64(SEED_A)
        val b = SplitMix64(SEED_A)
        val c = SplitMix64(SEED_B)

        val seqA = List(SAMPLE_COUNT) { a.nextLong() }
        val seqB = List(SAMPLE_COUNT) { b.nextLong() }
        val seqC = List(SAMPLE_COUNT) { c.nextLong() }

        assertThat(seqA).isEqualTo(seqB)
        assertThat(seqA).isNotEqualTo(seqC)

        repeat(SAMPLE_COUNT) {
            val v = a.nextInt(BOUND_SEVEN)
            assertThat(v).isAtLeast(0)
            assertThat(v).isLessThan(BOUND_SEVEN)
            val d = a.nextDouble()
            assertThat(d).isAtLeast(0.0)
            assertThat(d).isLessThan(1.0)
        }

        assertThrows(IllegalArgumentException::class.java) {
            a.nextInt(0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            a.nextInt(-1)
        }
    }

    @Test
    fun `Pcg32 produces deterministic outputs sensitive to seed and stream`() {
        val a = Pcg32(SEED_A, stream = STREAM_1)
        val b = Pcg32(SEED_A, stream = STREAM_1)
        val diffSeed = Pcg32(SEED_B, stream = STREAM_1)
        val diffStream = Pcg32(SEED_A, stream = STREAM_2)

        val seqA = List(SAMPLE_COUNT) { a.nextLong() }
        val seqB = List(SAMPLE_COUNT) { b.nextLong() }
        val seqSeed = List(SAMPLE_COUNT) { diffSeed.nextLong() }
        val seqStream = List(SAMPLE_COUNT) { diffStream.nextLong() }

        assertThat(seqA).isEqualTo(seqB)
        assertThat(seqA).isNotEqualTo(seqSeed)
        assertThat(seqA).isNotEqualTo(seqStream)

        repeat(SAMPLE_COUNT) {
            val v = a.nextInt(BOUND_THIRTEEN)
            assertThat(v).isAtLeast(0)
            assertThat(v).isLessThan(BOUND_THIRTEEN)
            val d = a.nextDouble()
            assertThat(d).isAtLeast(0.0)
            assertThat(d).isLessThan(1.0)
        }

        assertThrows(IllegalArgumentException::class.java) {
            a.nextInt(0)
        }
    }

    @Test
    fun `SeedHasher derives stable distinct campaign, attempt, and daily seeds`() {
        assertThat(SeedHasher.campaignSeed(1)).isEqualTo(SeedHasher.campaignSeed(1))
        assertThat(SeedHasher.campaignSeed(1)).isNotEqualTo(SeedHasher.campaignSeed(2))
        assertThat(SeedHasher.campaignSeed(1, generatorVersion = 1))
            .isNotEqualTo(SeedHasher.campaignSeed(1, generatorVersion = 2))

        val base = SeedHasher.campaignSeed(CAMPAIGN_TEN)
        assertThat(SeedHasher.attemptSeed(base, 0)).isEqualTo(SeedHasher.attemptSeed(base, 0))
        assertThat(SeedHasher.attemptSeed(base, 0)).isNotEqualTo(SeedHasher.attemptSeed(base, 1))

        val d1 = SeedHasher.dailySeed("2026-12-01", "salt-a")
        val d2 = SeedHasher.dailySeed("2026-12-01", "salt-a")
        val d3 = SeedHasher.dailySeed("2026-12-02", "salt-a")
        val d4 = SeedHasher.dailySeed("2026-12-01", "salt-b")
        assertThat(d1).isEqualTo(d2)
        assertThat(d1).isNotEqualTo(d3)
        assertThat(d1).isNotEqualTo(d4)

        assertThrows(IllegalArgumentException::class.java) {
            SeedHasher.campaignSeed(0)
        }
    }

    private companion object {
        const val SEED_A: Long = 123456789L
        const val SEED_B: Long = 987654321L
        const val STREAM_1: Long = 11L
        const val STREAM_2: Long = 22L
        const val SAMPLE_COUNT: Int = 64
        const val BOUND_SEVEN: Int = 7
        const val BOUND_THIRTEEN: Int = 13
        const val CAMPAIGN_TEN: Int = 10
    }
}
