package com.arrowflow.server.persistence

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway
import java.io.Closeable
import java.sql.Connection
import java.sql.SQLException

/**
 * Manages the HikariCP PostgreSQL connection pool and Flyway schema migrations.
 */
public class PostgresDatabase(
    jdbcUrl: String,
    username: String?,
    password: String?,
    maxPoolSize: Int = DEFAULT_MAX_POOL_SIZE,
) : Closeable {
    public val dataSource: HikariDataSource

    init {
        val hikari =
            HikariConfig().apply {
                this.jdbcUrl = jdbcUrl
                if (!username.isNullOrBlank()) {
                    this.username = username
                }
                if (!password.isNullOrBlank()) {
                    this.password = password
                }
                this.maximumPoolSize = maxPoolSize
                this.minimumIdle = DEFAULT_MIN_IDLE
                this.connectionTimeout = DEFAULT_CONN_TIMEOUT_MS
                this.poolName = "arrowflow-pg-pool"
            }
        this.dataSource = HikariDataSource(hikari)
    }

    public fun migrate() {
        Flyway
            .configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration")
            .load()
            .migrate()
    }

    public fun isHealthy(): Boolean =
        try {
            dataSource.connection.use { conn ->
                conn.prepareStatement("SELECT 1").use { stmt ->
                    stmt.executeQuery().use { rs -> rs.next() }
                }
            }
        } catch (_: SQLException) {
            false
        }

    internal inline fun <T> withConnection(block: (Connection) -> T): T = dataSource.connection.use(block)

    internal inline fun <T> inTransaction(block: (Connection) -> T): T =
        dataSource.connection.use { conn ->
            val prevAutoCommit = conn.autoCommit
            conn.autoCommit = false
            var committed = false
            try {
                val result = block(conn)
                conn.commit()
                committed = true
                result
            } finally {
                if (!committed) {
                    runCatching { conn.rollback() }
                }
                runCatching { conn.autoCommit = prevAutoCommit }
            }
        }

    override fun close() {
        dataSource.close()
    }

    public companion object {
        public const val DEFAULT_MAX_POOL_SIZE: Int = 20
        private const val DEFAULT_MIN_IDLE: Int = 2
        private const val DEFAULT_CONN_TIMEOUT_MS: Long = 5_000L
    }
}
