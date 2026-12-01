package com.arrowflow.server.routes

import com.arrowflow.server.ServerDependencies
import com.arrowflow.server.domain.ApiException
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route

internal fun Route.registerLeaderboardRoutes(deps: ServerDependencies) {
    route("/v1/leaderboard") {
        get("/daily") {
            val user = RequestSecurityHelper.requireUser(call, deps)
            val rawDate = call.request.queryParameters["date"]
            val rawScope = call.request.queryParameters["scope"]
            val rawLimit = parseOptionalIntParam(call.request.queryParameters["limit"], "limit")
            val rawAround = call.request.queryParameters["around"]
            val response = deps.leaderboardService.getDaily(user, rawDate, rawScope, rawLimit, rawAround)
            call.respond(HttpStatusCode.OK, response)
        }

        get("/alltime") {
            val user = RequestSecurityHelper.requireUser(call, deps)
            val rawScope = call.request.queryParameters["scope"]
            val rawLimit = parseOptionalIntParam(call.request.queryParameters["limit"], "limit")
            val rawAround = call.request.queryParameters["around"]
            val response = deps.leaderboardService.getAllTime(user, rawScope, rawLimit, rawAround)
            call.respond(HttpStatusCode.OK, response)
        }
    }
}

private fun parseOptionalIntParam(
    raw: String?,
    field: String,
): Int? {
    if (raw.isNullOrBlank()) return null
    return raw.toIntOrNull()
        ?: throw ApiException(HttpStatusCode.BadRequest, "INVALID_REQUEST", "$field must be an integer", field)
}
