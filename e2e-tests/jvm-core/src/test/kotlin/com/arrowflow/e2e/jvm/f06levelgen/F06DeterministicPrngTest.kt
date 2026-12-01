package com.arrowflow.e2e.jvm.f06levelgen

import com.arrowflow.core.levelgen.Pcg32
import com.arrowflow.core.levelgen.SeedHasher
import com.arrowflow.core.levelgen.SplitMix64
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class F06DeterministicPrngTest {
    @Test
    fun `T1-F06-01 SplitMix64 and Pcg32 produce identical 1000-long streams per seed`() {
        val smA = SplitMix64(REPEAT_SEED)
        val smB = SplitMix64(REPEAT_SEED)
        val seqSmA = List(SAMPLE_SIZE_1K) { smA.nextLong() }
        val seqSmB = List(SAMPLE_SIZE_1K) { smB.nextLong() }
        assertThat(seqSmA).isEqualTo(seqSmB)

        val pcgA = Pcg32(REPEAT_SEED)
        val pcgB = Pcg32(REPEAT_SEED)
        val seqPcgA = List(SAMPLE_SIZE_1K) { pcgA.nextLong() }
        val seqPcgB = List(SAMPLE_SIZE_1K) { pcgB.nextLong() }
        assertThat(seqPcgA).isEqualTo(seqPcgB)
    }

    @Test
    fun `T1-F06-02 SeedHasher outputs remain stable and distinct across adjacent inputs`() {
        val c42A = SeedHasher.campaignSeed(FORTY_TWO, 1)
        val c42B = SeedHasher.campaignSeed(FORTY_TWO, 1)
        val c43 = SeedHasher.campaignSeed(FORTY_THREE, 1)
        assertThat(c42A).isEqualTo(c42B)
        assertThat(c42A).isNotEqualTo(c43)

        val a0 = SeedHasher.attemptSeed(c42A, 0, 1)
        val a1 = SeedHasher.attemptSeed(c42A, 1, 1)
        assertThat(a0).isNotEqualTo(a1)
    }

    @Test
    fun `T1-F06-03 bounded nextInt covers all buckets cleanly`() {
        val rng = SplitMix64(BOUND_TEST_SEED)
        val values = List(SAMPLE_SIZE_10K) { rng.nextInt(BOUND_17) }
        assertThat(values.min()).isAtLeast(0)
        assertThat(values.max()).isLessThan(BOUND_17)
        assertThat(values.toSet()).hasSize(BOUND_17)
    }

    @Test
    fun `T1-F06-04 unit nextDouble stays within 0 inclusive to 1 exclusive`() {
        val sm = SplitMix64(BOUND_TEST_SEED)
        val pcg = Pcg32(BOUND_TEST_SEED)
        repeat(SAMPLE_SIZE_10K) {
            val d1 = sm.nextDouble()
            val d2 = pcg.nextDouble()
            assertThat(d1).isAtLeast(0.0)
            assertThat(d1).isLessThan(1.0)
            assertThat(d2).isAtLeast(0.0)
            assertThat(d2).isLessThan(1.0)
        }
    }

    @Test
    fun `T1-F06-05 SplitMix64 Pcg32 and SeedHasher match pinned golden vectors`() {
        val sm = SplitMix64(GOLDEN_SEED_42)
        val smObserved = List(5) { sm.nextLong() }
        assertThat(smObserved).containsExactlyElementsIn(SPLITMIX_GOLDEN_42).inOrder()

        val pcg = Pcg32(GOLDEN_SEED_42, Pcg32.DEFAULT_STREAM)
        val pcgObserved = List(5) { pcg.nextLong() }
        assertThat(pcgObserved).containsExactlyElementsIn(PCG32_GOLDEN_42).inOrder()

        val camp42 = SeedHasher.campaignSeed(FORTY_TWO, 1)
        assertThat(camp42).isEqualTo(GOLDEN_CAMPAIGN_42)
        assertThat(SeedHasher.attemptSeed(camp42, 0, 1)).isEqualTo(GOLDEN_ATTEMPT_42_0)
        assertThat(SeedHasher.dailySeed("2026-12-01", "test-salt", 1)).isEqualTo(GOLDEN_DAILY_2026_12_01)
    }

    @Test
    fun `T2-F06-01 zero seed avoids degenerate constant output`() {
        val sm = SplitMix64(0L)
        val pcg = Pcg32(0L)
        val smDistinct = List(SAMPLE_SIZE_1K) { sm.nextLong() }.toSet().size
        val pcgDistinct = List(SAMPLE_SIZE_1K) { pcg.nextLong() }.toSet().size
        assertThat(smDistinct).isGreaterThan(MIN_DISTINCT_1K)
        assertThat(pcgDistinct).isGreaterThan(MIN_DISTINCT_1K)
    }

    @Test
    fun `T2-F06-02 extreme 64-bit seeds produce distinct deterministic streams`() {
        val minA = List(SAMPLE_SIZE_100) { SplitMix64(Long.MIN_VALUE).nextLong() }
        val minB = List(SAMPLE_SIZE_100) { SplitMix64(Long.MIN_VALUE).nextLong() }
        val maxA = List(SAMPLE_SIZE_100) { SplitMix64(Long.MAX_VALUE).nextLong() }
        assertThat(minA).isEqualTo(minB)
        assertThat(minA).isNotEqualTo(maxA)
    }

    @Test
    fun `T2-F06-03 non-positive nextInt bounds throw IllegalArgumentException`() {
        val sm = SplitMix64(1L)
        val pcg = Pcg32(1L)
        assertThrows<IllegalArgumentException> { sm.nextInt(0) }
        assertThrows<IllegalArgumentException> { sm.nextInt(-5) }
        assertThrows<IllegalArgumentException> { pcg.nextInt(0) }
        assertThrows<IllegalArgumentException> { pcg.nextInt(-5) }
    }

    @Test
    fun `T2-F06-04 nextInt with bound 1 always returns 0`() {
        val sm = SplitMix64(GOLDEN_SEED_42)
        val pcg = Pcg32(GOLDEN_SEED_42)
        repeat(SAMPLE_SIZE_100) {
            assertThat(sm.nextInt(1)).isEqualTo(0)
            assertThat(pcg.nextInt(1)).isEqualTo(0)
        }
    }

    @Test
    fun `T2-F06-05 adjacent string hashes exhibit strong bit avalanche`() {
        val h1 = SeedHasher.hashString("main:1:1")
        val h2 = SeedHasher.hashString("main:1:2")
        val h3 = SeedHasher.hashString("daily:1:1")
        assertThat(setOf(h1, h2, h3)).hasSize(3)
        assertThat(java.lang.Long.bitCount(h1 xor h2)).isAtLeast(MIN_AVALANCHE_BITS)
        assertThat(java.lang.Long.bitCount(h1 xor h3)).isAtLeast(MIN_AVALANCHE_BITS)
    }

    private companion object {
        private const val REPEAT_SEED = 123_456_789L
        private const val BOUND_TEST_SEED = 99L
        private const val GOLDEN_SEED_42 = 42L
        private const val FORTY_TWO = 42
        private const val FORTY_THREE = 43
        private const val BOUND_17 = 17
        private const val SAMPLE_SIZE_100 = 100
        private const val SAMPLE_SIZE_1K = 1_000
        private const val SAMPLE_SIZE_10K = 10_000
        private const val MIN_DISTINCT_1K = 990
        private const val MIN_AVALANCHE_BITS = 16
        private val SPLITMIX_GOLDEN_42 =
            listOf(
                -4767286540954276203L,
                2949826092126892291L,
                5139283748462763858L,
                6349198060258255764L,
                701532786141963250L,
            )
        private val PCG32_GOLDEN_42 =
            listOf(
                2116090088980746660L,
                -3148096678075672381L,
                5083981272912228628L,
                955885765760319911L,
                -2400595892227195801L,
            )
        private const val GOLDEN_CAMPAIGN_42 = -3675830795477611939L
        private const val GOLDEN_ATTEMPT_42_0 = 6253154124514731863L
        private const val GOLDEN_DAILY_2026_12_01 = -8722041454102285012L
    }
}
