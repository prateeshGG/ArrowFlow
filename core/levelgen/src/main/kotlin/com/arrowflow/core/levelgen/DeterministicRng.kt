package com.arrowflow.core.levelgen

/**
 * Deterministic pseudo-random number generator contract used by `core/levelgen`.
 *
 * Implementations must produce bit-identical sequences across JVM/Android runtimes for
 * the same initial seed and must never delegate to `java.util.Random` or `kotlin.random.Random`.
 */
public interface DeterministicRng {
    /** Returns the next pseudo-random 64-bit integer. */
    public fun nextLong(): Long

    /**
     * Returns an unbiased pseudo-random integer in `0 until bound`.
     *
     * @param bound Exclusive upper bound (`> 0`).
     */
    public fun nextInt(bound: Int): Int

    /** Returns a uniform pseudo-random double in `[0.0, 1.0)`. */
    public fun nextDouble(): Double
}

/**
 * Uniformly samples an integer in `[minInclusive, maxInclusive]` from this [DeterministicRng].
 */
public fun DeterministicRng.nextIntRange(
    minInclusive: Int,
    maxInclusive: Int,
): Int {
    require(minInclusive <= maxInclusive) {
        "Invalid range [$minInclusive, $maxInclusive]"
    }
    if (minInclusive == maxInclusive) {
        return minInclusive
    }
    return minInclusive + nextInt(maxInclusive - minInclusive + 1)
}

/**
 * Fast 64-bit SplitMix64 deterministic PRNG.
 *
 * @param seed Initial 64-bit state seed.
 */
public class SplitMix64(
    seed: Long,
) : DeterministicRng {
    private var state: Long = seed

    override fun nextLong(): Long {
        state += GOLDEN_GAMMA
        return mix64(state)
    }

    override fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be > 0, was $bound" }
        val boundLong = bound.toLong()
        val threshold = Long.MAX_VALUE - (Long.MAX_VALUE % boundLong)
        while (true) {
            val bits = nextLong() ushr 1
            if (bits < threshold) {
                return (bits % boundLong).toInt()
            }
        }
    }

    override fun nextDouble(): Double {
        val mantissa = nextLong() ushr DOUBLE_SHIFT
        return mantissa.toDouble() / DOUBLE_SCALE
    }

    public companion object {
        private const val GOLDEN_GAMMA: Long = -0x61c8864680b583ebL
        private const val MIX_SHIFT_1: Int = 30
        private const val MIX_SHIFT_2: Int = 27
        private const val MIX_SHIFT_3: Int = 31
        private const val MIX_MULT_1: Long = -0x40a7b892e31b1a47L
        private const val MIX_MULT_2: Long = -0x6b2fb644ecceee15L
        private const val DOUBLE_SHIFT: Int = 11
        private const val DOUBLE_SCALE: Double = 9007199254740992.0

        /** Applies the SplitMix64 bijective 64-bit mixing finalizer to [input]. */
        public fun mix64(input: Long): Long {
            var z = input
            z = (z xor (z ushr MIX_SHIFT_1)) * MIX_MULT_1
            z = (z xor (z ushr MIX_SHIFT_2)) * MIX_MULT_2
            return z xor (z ushr MIX_SHIFT_3)
        }
    }
}

/**
 * PCG32 (XSH-RR 64/32) deterministic PRNG.
 *
 * @param seed Initial 64-bit seed.
 * @param stream Stream selector (converted to an odd increment).
 */
public class Pcg32(
    seed: Long,
    stream: Long = DEFAULT_STREAM,
) : DeterministicRng {
    private val increment: Long = (stream shl 1) or 1L
    private var state: Long = 0L

    init {
        nextInt32()
        state += seed
        nextInt32()
    }

    /** Generates the next 32-bit unsigned value as a signed [Int]. */
    public fun nextInt32(): Int {
        val oldState = state
        state = oldState * MULTIPLIER + increment
        val xorShifted = (((oldState ushr XSH_SHIFT) xor oldState) ushr RR_OUTPUT_SHIFT).toInt()
        val rot = (oldState ushr ROT_SHIFT).toInt()
        return (xorShifted ushr rot) or (xorShifted shl ((-rot) and ROT_MASK))
    }

    override fun nextLong(): Long {
        val high = nextInt32().toLong() shl INT_BITS
        val low = nextInt32().toLong() and UINT32_MASK
        return high or low
    }

    override fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be > 0, was $bound" }
        val boundUnsigned = bound.toLong()
        val threshold = (UINT32_SPACE - boundUnsigned) % boundUnsigned
        while (true) {
            val r = nextInt32().toLong() and UINT32_MASK
            if (r >= threshold) {
                return (r % boundUnsigned).toInt()
            }
        }
    }

    override fun nextDouble(): Double {
        val mantissa = nextLong() ushr DOUBLE_SHIFT
        return mantissa.toDouble() / DOUBLE_SCALE
    }

    public companion object {
        /** Default PCG32 stream selector. */
        public const val DEFAULT_STREAM: Long = 0x14057B7EF767814FL
        private const val MULTIPLIER: Long = 6364136223846793005L
        private const val XSH_SHIFT: Int = 18
        private const val RR_OUTPUT_SHIFT: Int = 27
        private const val ROT_SHIFT: Int = 59
        private const val ROT_MASK: Int = 31
        private const val INT_BITS: Int = 32
        private const val UINT32_MASK: Long = 0xFFFFFFFFL
        private const val UINT32_SPACE: Long = 0x1_0000_0000L
        private const val DOUBLE_SHIFT: Int = 11
        private const val DOUBLE_SCALE: Double = 9007199254740992.0
    }
}

/**
 * Pure-Kotlin deterministic UTF-8 seed derivation helper.
 *
 * Avoids `String.hashCode()` and standard library random sources so campaign, attempt,
 * and daily seeds are portable and bit-identical across platforms.
 */
public object SeedHasher {
    private const val FNV_OFFSET_BASIS: Long = -0x340d631b7bdddcdbL
    private const val FNV_PRIME: Long = 0x100000001B3L
    private const val BYTE_MASK: Long = 0xFFL
    private const val VERSION_SHIFT: Int = 32

    /** Computes a deterministic 64-bit hash from raw [bytes]. */
    public fun hashBytes(bytes: ByteArray): Long {
        var hash = FNV_OFFSET_BASIS
        for (b in bytes) {
            hash = hash xor (b.toLong() and BYTE_MASK)
            hash *= FNV_PRIME
        }
        return SplitMix64.mix64(hash)
    }

    /** Computes a deterministic 64-bit hash from UTF-8 [text]. */
    public fun hashString(text: String): Long = hashBytes(text.encodeToByteArray())

    /** Derives the primary campaign seed for 1-based [levelIndex] and [generatorVersion]. */
    public fun campaignSeed(
        levelIndex: Int,
        generatorVersion: Int = 1,
    ): Long {
        require(levelIndex >= 1) { "levelIndex must be >= 1, was $levelIndex" }
        return hashString("main:$generatorVersion:$levelIndex")
    }

    /** Derives a retry-attempt seed from [baseSeed], [attempt], and [generatorVersion]. */
    public fun attemptSeed(
        baseSeed: Long,
        attempt: Int,
        generatorVersion: Int = 1,
    ): Long {
        val mixedAttempt = SplitMix64.mix64(attempt.toLong())
        val mixedVersion = SplitMix64.mix64(generatorVersion.toLong() shl VERSION_SHIFT)
        return SplitMix64.mix64(baseSeed xor mixedAttempt xor mixedVersion)
    }

    /** Derives a deterministic daily challenge seed for UTC date string `yyyy-MM-dd`. */
    public fun dailySeed(
        dateUtc: String,
        secretSalt: String,
        generatorVersion: Int = 1,
    ): Long = hashString("daily:$generatorVersion:$dateUtc:$secretSalt")
}
