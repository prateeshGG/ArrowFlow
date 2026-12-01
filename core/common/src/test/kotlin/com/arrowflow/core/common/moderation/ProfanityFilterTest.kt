package com.arrowflow.core.common.moderation

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class ProfanityFilterTest {
    private val filter: ProfanityFilter = DefaultProfanityFilter()

    @Test
    fun `accepts clean English and Devanagari display names within 2 to 20 chars`() {
        assertThat(filter.validateDisplayName("  Aarav   99 "))
            .isEqualTo(DisplayNameValidation.Valid("Aarav 99"))
        assertThat(filter.validateDisplayName("ClassyPlayer"))
            .isEqualTo(DisplayNameValidation.Valid("ClassyPlayer"))
        assertThat(filter.validateDisplayName("Cassidy_01"))
            .isEqualTo(DisplayNameValidation.Valid("Cassidy_01"))
        assertThat(filter.validateDisplayName("आरव"))
            .isEqualTo(DisplayNameValidation.Valid("आरव"))
        assertThat(filter.isValidDisplayName("ab")).isTrue()
        assertThat(filter.isValidDisplayName("12345678901234567890")).isTrue()
    }

    @Test
    fun `rejects empty, too short, too long, and invalid character names`() {
        assertThat(filter.validateDisplayName("   "))
            .isEqualTo(DisplayNameValidation.Invalid(DisplayNameError.EMPTY))
        assertThat(filter.validateDisplayName("\u200B\u034F\u202E"))
            .isEqualTo(DisplayNameValidation.Invalid(DisplayNameError.EMPTY))
        assertThat(filter.validateDisplayName("A"))
            .isEqualTo(DisplayNameValidation.Invalid(DisplayNameError.TOO_SHORT))
        assertThat(filter.validateDisplayName("A\u034F"))
            .isEqualTo(DisplayNameValidation.Invalid(DisplayNameError.TOO_SHORT))
        assertThat(filter.validateDisplayName("A\u0301\u0327"))
            .isEqualTo(DisplayNameValidation.Invalid(DisplayNameError.TOO_SHORT))
        assertThat(filter.validateDisplayName("A\u200B\u202E"))
            .isEqualTo(DisplayNameValidation.Invalid(DisplayNameError.TOO_SHORT))
        assertThat(filter.validateDisplayName("  Aa\u034Frav  "))
            .isEqualTo(DisplayNameValidation.Valid("Aarav"))
        assertThat(filter.validateDisplayName("A".repeat(21)))
            .isEqualTo(DisplayNameValidation.Invalid(DisplayNameError.TOO_LONG))
        assertThat(filter.validateDisplayName("Player<script>"))
            .isEqualTo(DisplayNameValidation.Invalid(DisplayNameError.INVALID_CHARACTERS))
    }

    @Test
    fun `detects obfuscated leetspeak, homoglyphs, zero-width, repeated-char, and Hindi transliterated profanity`() {
        val obfuscatedSamples =
            listOf(
                "f4ck",
                "f\u200Bu\u200Cc\u200Dk",
                "f\u0430ck",
                "f\u0443ck",
                "F\u0410CK",
                "sh\u0456t",
                "\u0430ss",
                "b\u0456t\u0441h",
                "f\u03C5ck",
                "\u03B1ss",
                "fuuuuck",
                "b1tch",
                "sh!t",
                "m@darch0d",
                "chut1ya",
                "bhench0d",
                "f u c k",
            )
        obfuscatedSamples.forEach { sample ->
            assertThat(filter.containsProfanity(sample)).isTrue()
            assertThat(filter.validateDisplayName(sample))
                .isEqualTo(DisplayNameValidation.Invalid(DisplayNameError.PROFANE))
        }
    }

    @Test
    fun `sanitize masks profane words while preserving clean text and strips invisible-only blanks`() {
        val sanitized = filter.sanitize("Hello f4ck world")
        assertThat(sanitized).isEqualTo("Hello **** world")
        assertThat(filter.containsProfanity(sanitized)).isFalse()

        val invisibleOnly = filter.sanitize("   \u200B\u200D   ")
        assertThat(invisibleOnly).isEmpty()
        assertThat(invisibleOnly.isBlank()).isTrue()
    }
}
