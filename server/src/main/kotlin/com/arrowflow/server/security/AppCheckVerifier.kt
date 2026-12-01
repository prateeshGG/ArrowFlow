package com.arrowflow.server.security

public interface AppCheckVerifier {
    public suspend fun verify(token: String?): Boolean
}

/**
 * Configurable Firebase App Check verifier hook.
 *
 * When [enforced] is `false`, missing tokens are allowed while explicit invalid test tokens are
 * still rejected. When [enforced] is `true`, a non-blank verified token is mandatory.
 */
public class DefaultAppCheckVerifier(
    private val enforced: Boolean,
    private val validator: suspend (String) -> Boolean = { token ->
        token.isNotBlank() && token != INVALID_TEST_TOKEN
    },
) : AppCheckVerifier {
    override suspend fun verify(token: String?): Boolean {
        val trimmed = token?.trim()
        if (trimmed.isNullOrEmpty()) {
            return !enforced
        }
        return validator(trimmed)
    }

    public companion object {
        public const val INVALID_TEST_TOKEN: String = "appcheck_invalid"
    }
}
