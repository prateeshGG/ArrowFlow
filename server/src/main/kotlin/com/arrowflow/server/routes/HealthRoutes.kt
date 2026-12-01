package com.arrowflow.server.routes

import com.arrowflow.server.ServerDependencies
import com.arrowflow.server.domain.HealthResponse
import com.arrowflow.server.domain.ReadyResponse
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

internal fun Route.registerHealthRoutes(deps: ServerDependencies) {
    get("/health") {
        call.respond(
            HttpStatusCode.OK,
            HealthResponse(
                status = "ok",
                service = "arrowflow-server",
                serverTimeMs = deps.timeProvider.nowEpochMs(),
            ),
        )
    }

    get("/ready") {
        val pgUp = deps.postgresHealthCheck()
        val redisUp = deps.leaderboardStore.isHealthy()
        val allUp = pgUp && redisUp
        val status = if (allUp) HttpStatusCode.OK else HttpStatusCode.ServiceUnavailable
        call.respond(
            status,
            ReadyResponse(
                status = if (allUp) "ready" else "not_ready",
                postgres = if (pgUp) "up" else "down",
                redis = if (redisUp) "up" else "down",
            ),
        )
    }
}
