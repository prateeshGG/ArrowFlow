package com.arrowflow.server.config

/**
 * Runtime verification mode for external Google/Firebase integrations.
 */
public enum class VerificationMode {
    FIREBASE_PROD,
    STUB,
}

/**
 * Immutable server configuration loaded from environment variables or test overrides.
 */
public data class ServerConfig(
    public val host: String = DEFAULT_HOST,
    public val port: Int = DEFAULT_PORT,
    public val databaseUrl: String? = null,
    public val databaseUser: String? = null,
    public val databasePassword: String? = null,
    public val redisUrl: String? = null,
    public val dailySeedSalt: String = DEV_FALLBACK_SALT,
    public val generatorVersion: Int = DEFAULT_GENERATOR_VERSION,
    public val authMode: VerificationMode = VerificationMode.STUB,
    public val integrityMode: VerificationMode = VerificationMode.STUB,
    public val billingMode: VerificationMode = VerificationMode.STUB,
    public val appCheckEnforced: Boolean = false,
    public val androidPackageName: String = DEFAULT_PACKAGE_NAME,
    public val firebaseProjectId: String? = null,
    public val minSupportedVersion: Int = 1,
    public val maintenanceMode: Boolean = false,
    public val adsKillSwitch: Boolean = false,
    public val iapKillSwitch: Boolean = false,
    public val leaderboardKillSwitch: Boolean = false,
    public val arrowPassEnabled: Boolean = false,
    public val reportShadowBanThreshold: Int = DEFAULT_SHADOW_BAN_THRESHOLD,
    public val perUserPerMinuteLimit: Int = DEFAULT_USER_RATE_LIMIT,
    public val submitPerUserPerMinuteLimit: Int = DEFAULT_SUBMIT_RATE_LIMIT,
    public val perIpPerMinuteLimit: Int = DEFAULT_IP_RATE_LIMIT,
    public val trustProxyHeaders: Boolean = false,
    public val trustedProxyHops: Int = DEFAULT_TRUSTED_PROXY_HOPS,
) {
    public companion object {
        public const val DEFAULT_HOST: String = "0.0.0.0"
        public const val DEFAULT_PORT: Int = 8080
        public const val DEFAULT_GENERATOR_VERSION: Int = 1
        public const val DEFAULT_PACKAGE_NAME: String = "com.arrowflow.app"
        public const val DEFAULT_SHADOW_BAN_THRESHOLD: Int = 3
        public const val DEFAULT_USER_RATE_LIMIT: Int = 60
        public const val DEFAULT_SUBMIT_RATE_LIMIT: Int = 10
        public const val DEFAULT_IP_RATE_LIMIT: Int = 120
        public const val DEFAULT_TRUSTED_PROXY_HOPS: Int = 1
        public const val DEV_FALLBACK_SALT: String = "arrowflow-dev-salt"

        public fun fromEnv(env: Map<String, String> = System.getenv()): ServerConfig {
            val isCloudRun = !env["K_SERVICE"].isNullOrBlank()
            val defaultMode = if (isCloudRun) VerificationMode.FIREBASE_PROD else VerificationMode.STUB
            val authMode = parseMode(env["ARROWFLOW_AUTH_MODE"], defaultMode)
            val integrityMode = parseMode(env["ARROWFLOW_INTEGRITY_MODE"], authMode)
            val billingMode = parseMode(env["ARROWFLOW_BILLING_MODE"], authMode)
            val dailySalt =
                resolveDailySalt(
                    rawSalt = env["ARROWFLOW_DAILY_SALT"],
                    authMode = authMode,
                    integrityMode = integrityMode,
                    billingMode = billingMode,
                    isCloudRun = isCloudRun,
                )

            return ServerConfig(
                host = env.nonBlankOr("HOST", DEFAULT_HOST),
                port = env["PORT"]?.toIntOrNull() ?: DEFAULT_PORT,
                databaseUrl = env.nonBlankOrNull("DATABASE_URL"),
                databaseUser = env.nonBlankOrNull("DATABASE_USER"),
                databasePassword = env.nonBlankOrNull("DATABASE_PASSWORD"),
                redisUrl = env.nonBlankOrNull("REDIS_URL"),
                dailySeedSalt = dailySalt,
                generatorVersion = env.intOr("ARROWFLOW_GENERATOR_VERSION", DEFAULT_GENERATOR_VERSION),
                authMode = authMode,
                integrityMode = integrityMode,
                billingMode = billingMode,
                appCheckEnforced = env.boolOr("ARROWFLOW_APPCHECK_ENFORCE", false),
                androidPackageName = env.nonBlankOr("ARROWFLOW_PACKAGE_NAME", DEFAULT_PACKAGE_NAME),
                firebaseProjectId = env.nonBlankOrNull("FIREBASE_PROJECT_ID"),
                minSupportedVersion = env.intOr("ARROWFLOW_MIN_SUPPORTED_VERSION", 1),
                maintenanceMode = env.boolOr("ARROWFLOW_MAINTENANCE_MODE", false),
                adsKillSwitch = env.boolOr("ARROWFLOW_ADS_KILL_SWITCH", false),
                iapKillSwitch = env.boolOr("ARROWFLOW_IAP_KILL_SWITCH", false),
                leaderboardKillSwitch = env.boolOr("ARROWFLOW_LEADERBOARD_KILL_SWITCH", false),
                arrowPassEnabled = env.boolOr("ARROWFLOW_ARROW_PASS_ENABLED", false),
                reportShadowBanThreshold =
                    env.intOr("ARROWFLOW_REPORT_SHADOW_BAN_THRESHOLD", DEFAULT_SHADOW_BAN_THRESHOLD),
                perUserPerMinuteLimit = env.intOr("ARROWFLOW_RATE_USER_PER_MIN", DEFAULT_USER_RATE_LIMIT),
                submitPerUserPerMinuteLimit = env.intOr("ARROWFLOW_RATE_SUBMIT_PER_MIN", DEFAULT_SUBMIT_RATE_LIMIT),
                perIpPerMinuteLimit = env.intOr("ARROWFLOW_RATE_IP_PER_MIN", DEFAULT_IP_RATE_LIMIT),
                trustProxyHeaders = env.boolOr("ARROWFLOW_TRUST_PROXY", isCloudRun),
                trustedProxyHops =
                    env.intOr("ARROWFLOW_TRUSTED_PROXY_HOPS", DEFAULT_TRUSTED_PROXY_HOPS).coerceAtLeast(1),
            )
        }

        private fun resolveDailySalt(
            rawSalt: String?,
            authMode: VerificationMode,
            integrityMode: VerificationMode,
            billingMode: VerificationMode,
            isCloudRun: Boolean,
        ): String {
            val trimmed = rawSalt?.trim().orEmpty()
            if (trimmed.isNotEmpty()) {
                return trimmed
            }
            val anyProdMode =
                authMode == VerificationMode.FIREBASE_PROD ||
                    integrityMode == VerificationMode.FIREBASE_PROD ||
                    billingMode == VerificationMode.FIREBASE_PROD ||
                    isCloudRun
            check(!anyProdMode) {
                "ARROWFLOW_DAILY_SALT must be configured in production mode"
            }
            return DEV_FALLBACK_SALT
        }

        private fun parseMode(
            raw: String?,
            fallback: VerificationMode,
        ): VerificationMode =
            when (raw?.lowercase()) {
                "prod", "firebase", "google" -> VerificationMode.FIREBASE_PROD
                "stub" -> VerificationMode.STUB
                else -> fallback
            }

        private fun Map<String, String>.nonBlankOrNull(key: String): String? =
            this[key]?.trim()?.takeIf { it.isNotEmpty() }

        private fun Map<String, String>.nonBlankOr(
            key: String,
            fallback: String,
        ): String = nonBlankOrNull(key) ?: fallback

        private fun Map<String, String>.intOr(
            key: String,
            fallback: Int,
        ): Int = this[key]?.toIntOrNull() ?: fallback

        private fun Map<String, String>.boolOr(
            key: String,
            fallback: Boolean,
        ): Boolean = this[key]?.toBooleanStrictOrNull() ?: fallback
    }
}
