package com.arrowflow.core.common.moderation

import java.text.Normalizer
import java.util.Locale
import javax.inject.Inject

/**
 * Reason why a candidate leaderboard display name was rejected.
 */
public enum class DisplayNameError {
    EMPTY,
    TOO_SHORT,
    TOO_LONG,
    INVALID_CHARACTERS,
    PROFANE,
}

/**
 * Outcome of validating a player display name.
 */
public sealed interface DisplayNameValidation {
    public data class Valid(
        public val normalized: String,
    ) : DisplayNameValidation

    public data class Invalid(
        public val reason: DisplayNameError,
    ) : DisplayNameValidation
}

/**
 * Validates and sanitizes user-generated leaderboard display names and text inputs.
 */
public interface ProfanityFilter {
    public fun containsProfanity(input: String): Boolean

    public fun sanitize(input: String): String

    public fun validateDisplayName(rawName: String): DisplayNameValidation

    public fun isValidDisplayName(rawName: String): Boolean =
        validateDisplayName(rawName) is DisplayNameValidation.Valid
}

/**
 * Rule-based EN + transliterated HI profanity filter with Unicode NFKC normalization,
 * zero-width stripping, leetspeak folding, and repeated-character collapse.
 */
public class DefaultProfanityFilter
    @Inject
    constructor() : ProfanityFilter {
        override fun containsProfanity(input: String): Boolean {
            val folded = normalizeForModeration(input)
            if (folded.isEmpty()) {
                return false
            }

            val tokens = NON_ALPHANUM_REGEX.split(folded).filter { it.isNotEmpty() }
            val tokenMatched =
                tokens.any { token ->
                    val collapsedDouble = REPEAT_THREE_PLUS_REGEX.replace(token, "$1$1")
                    val collapsedSingle = REPEAT_TWO_PLUS_REGEX.replace(token, "$1")
                    matchesAnyBlockedTerm(token) ||
                        matchesAnyBlockedTerm(collapsedDouble) ||
                        matchesAnyBlockedTerm(collapsedSingle)
                }
            if (tokenMatched) {
                return true
            }

            val joined = NON_ALPHANUM_REGEX.replace(folded, "")
            val joinedCollapsedDouble = REPEAT_THREE_PLUS_REGEX.replace(joined, "$1$1")
            val joinedCollapsedSingle = REPEAT_TWO_PLUS_REGEX.replace(joined, "$1")
            return SUBSTRING_BLOCKLIST.any { term ->
                joined.contains(term) ||
                    joinedCollapsedDouble.contains(term) ||
                    joinedCollapsedSingle.contains(term)
            } ||
                WORD_BLOCKLIST.any { term ->
                    joined == term ||
                        joinedCollapsedDouble == term ||
                        joinedCollapsedSingle == term
                }
        }

        override fun sanitize(input: String): String {
            val stripped = INVISIBLE_FORMAT_REGEX.replace(input, "")
            if (stripped.isBlank()) {
                return ""
            }
            val words = WHITESPACE_REGEX.split(stripped.trim())
            val sanitizedWords =
                words.map { word ->
                    if (containsProfanity(word)) {
                        "*".repeat(word.length.coerceAtLeast(MIN_MASK_LENGTH))
                    } else {
                        word
                    }
                }
            val result = sanitizedWords.joinToString(" ")
            return if (containsProfanity(result)) {
                "*".repeat(MIN_MASK_LENGTH)
            } else {
                result
            }
        }

        override fun validateDisplayName(rawName: String): DisplayNameValidation {
            val cleaned = stripInvisibleAndNormalizeWhitespace(rawName)
            val visibleBaseCount = VISIBLE_BASE_CHAR_REGEX.findAll(cleaned).count()
            val error =
                when {
                    cleaned.isEmpty() -> DisplayNameError.EMPTY
                    cleaned.length < MIN_DISPLAY_NAME_LENGTH -> DisplayNameError.TOO_SHORT
                    cleaned.length > MAX_DISPLAY_NAME_LENGTH -> DisplayNameError.TOO_LONG
                    containsProfanity(cleaned) -> DisplayNameError.PROFANE
                    !ALLOWED_DISPLAY_NAME_REGEX.matches(cleaned) -> DisplayNameError.INVALID_CHARACTERS
                    visibleBaseCount < MIN_DISPLAY_NAME_LENGTH -> DisplayNameError.TOO_SHORT
                    else -> null
                }
            return if (error != null) {
                DisplayNameValidation.Invalid(error)
            } else {
                DisplayNameValidation.Valid(cleaned)
            }
        }

        private fun stripInvisibleAndNormalizeWhitespace(raw: String): String {
            val nfkc = Normalizer.normalize(raw, Normalizer.Form.NFKC)
            val withoutInvisible = INVISIBLE_FORMAT_REGEX.replace(nfkc, "")
            return WHITESPACE_REGEX.replace(withoutInvisible.trim(), " ")
        }

        private fun normalizeForModeration(input: String): String {
            val nfkc = Normalizer.normalize(input, Normalizer.Form.NFKC)
            val withoutInvisible = INVISIBLE_FORMAT_REGEX.replace(nfkc, "")
            val nfd = Normalizer.normalize(withoutInvisible, Normalizer.Form.NFD)
            val withoutDiacritics = COMBINING_MARKS_REGEX.replace(nfd, "")
            val lower = withoutDiacritics.lowercase(Locale.ROOT)
            return buildString(lower.length) {
                for (ch in lower) {
                    val folded = HOMOGLYPH_MAP[ch] ?: ch
                    append(LEETSPEAK_MAP[folded] ?: folded)
                }
            }
        }

        private fun matchesAnyBlockedTerm(candidate: String): Boolean {
            if (candidate in WORD_BLOCKLIST) {
                return true
            }
            return SUBSTRING_BLOCKLIST.any { candidate.contains(it) }
        }

        public companion object {
            public const val MIN_DISPLAY_NAME_LENGTH: Int = 2
            public const val MAX_DISPLAY_NAME_LENGTH: Int = 20
            private const val MIN_MASK_LENGTH: Int = 3

            private val INVISIBLE_FORMAT_REGEX =
                Regex("""[\u034F\u061C\u180E\u200B-\u200F\u202A-\u202E\u2060\u2066-\u2069\uFEFF\u00AD]""")
            private val COMBINING_MARKS_REGEX = Regex("""\p{Mn}+""")
            private val VISIBLE_BASE_CHAR_REGEX = Regex("""[\p{L}\p{N}]""")
            private val WHITESPACE_REGEX = Regex("""\s+""")
            private val NON_ALPHANUM_REGEX = Regex("""[^a-z0-9]+""")
            private val REPEAT_THREE_PLUS_REGEX = Regex("""(.)\1{2,}""")
            private val REPEAT_TWO_PLUS_REGEX = Regex("""(.)\1+""")
            private val ALLOWED_DISPLAY_NAME_REGEX = Regex("""^[\p{L}\p{M}\p{N} _.-]+$""")

            private val HOMOGLYPH_MAP: Map<Char, Char> =
                mapOf(
                    // Cyrillic confusables (lowercase)
                    '\u0430' to 'a',
                    '\u0432' to 'b',
                    '\u0441' to 'c',
                    '\u0435' to 'e',
                    '\u0454' to 'e',
                    '\u0451' to 'e',
                    '\u043D' to 'h',
                    '\u0456' to 'i',
                    '\u0457' to 'i',
                    '\u0458' to 'j',
                    '\u043A' to 'k',
                    '\u043C' to 'm',
                    '\u043E' to 'o',
                    '\u0440' to 'p',
                    '\u0455' to 's',
                    '\u0442' to 't',
                    '\u0443' to 'y',
                    '\u0445' to 'x',
                    '\u04C0' to 'i',
                    '\u04CF' to 'l',
                    // Greek confusables (lowercase)
                    '\u03B1' to 'a',
                    '\u03B2' to 'b',
                    '\u03B5' to 'e',
                    '\u03B6' to 'z',
                    '\u03B7' to 'n',
                    '\u03B9' to 'i',
                    '\u03BA' to 'k',
                    '\u03BC' to 'm',
                    '\u03BD' to 'v',
                    '\u03BF' to 'o',
                    '\u03C1' to 'p',
                    '\u03C2' to 'c',
                    '\u03C4' to 't',
                    '\u03C5' to 'u',
                    '\u03C7' to 'x',
                )

            private val LEETSPEAK_MAP: Map<Char, Char> =
                mapOf(
                    '0' to 'o',
                    '1' to 'i',
                    '!' to 'i',
                    '|' to 'i',
                    '3' to 'e',
                    '4' to 'a',
                    '@' to 'a',
                    '5' to 's',
                    '$' to 's',
                    '7' to 't',
                    '+' to 't',
                    '8' to 'b',
                    '9' to 'g',
                )

            private val WORD_BLOCKLIST: Set<String> =
                setOf(
                    "ass",
                    "cum",
                    "dick",
                    "cock",
                    "fag",
                    "tit",
                    "slut",
                    "whore",
                    "porn",
                    "nazi",
                    "rape",
                    "randi",
                    "gandu",
                    "lauda",
                    "lund",
                    "chut",
                    "tatti",
                    "kamina",
                    "harami",
                    "saala",
                )

            private val SUBSTRING_BLOCKLIST: Set<String> =
                setOf(
                    "fuck",
                    "fack",
                    "fuk",
                    "fyck",
                    "shit",
                    "bitch",
                    "cunt",
                    "nigger",
                    "nigga",
                    "asshole",
                    "motherfucker",
                    "bastard",
                    "madarchod",
                    "behenchod",
                    "bhenchod",
                    "bhosdike",
                    "bhosdi",
                    "chutiya",
                    "chutya",
                    "haramzada",
                    "kuttiya",
                )
        }
    }
