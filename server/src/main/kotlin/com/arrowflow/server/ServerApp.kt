package com.arrowflow.server

import com.arrowflow.server.domain.ApiException
import com.arrowflow.server.domain.ErrorDetail
import com.arrowflow.server.domain.ErrorResponse
import com.arrowflow.server.routes.registerBillingAndConfigRoutes
import com.arrowflow.server.routes.registerDailyRoutes
import com.arrowflow.server.routes.registerHealthRoutes
import com.arrowflow.server.routes.registerLeaderboardRoutes
import com.arrowflow.server.routes.registerProfileAndFriendsRoutes
import com.arrowflow.server.routes.registerProgressRoutes
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.ContentTransformationException
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.routing
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import org.slf4j.event.Level

public fun Application.arrowflowModule(
    deps: ServerDependencies,
    enableCallLogging: Boolean = true,
) {
    val log = LoggerFactory.getLogger("ArrowFlowServer")
    if (enableCallLogging) {
        install(CallLogging) {
            level = Level.INFO
        }
    }
    install(ContentNegotiation) {
        json(
            Json {
                encodeDefaults = true
                ignoreUnknownKeys = true
                explicitNulls = true
            },
        )
    }
    install(StatusPages) {
        exception<ApiException> { call, cause ->
            cause.retryAfterSeconds?.let { retrySec ->
                call.response.header(HttpHeaders.RetryAfter, retrySec.toString())
            }
            call.respond(
                cause.status,
                ErrorResponse(
                    ErrorDetail(
                        code = cause.code,
                        message = cause.message,
                        field = cause.field,
                        retryAfterSeconds = cause.retryAfterSeconds,
                    ),
                ),
            )
        }
        exception<BadRequestException> { call, cause ->
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(ErrorDetail("INVALID_REQUEST", cause.message ?: "Malformed request")),
            )
        }
        exception<ContentTransformationException> { call, cause ->
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(ErrorDetail("INVALID_REQUEST", cause.message ?: "Invalid request body")),
            )
        }
        exception<SerializationException> { call, cause ->
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(ErrorDetail("INVALID_REQUEST", cause.message ?: "Malformed JSON payload")),
            )
        }
        exception<IllegalArgumentException> { call, cause ->
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(ErrorDetail("INVALID_REQUEST", cause.message ?: "Invalid argument")),
            )
        }
        exception<Throwable> { call, cause ->
            log.error("Unhandled exception during request", cause)
            call.respond(
                HttpStatusCode.InternalServerError,
                ErrorResponse(ErrorDetail("INTERNAL_ERROR", "Internal server error")),
            )
        }
    }

    routing {
        registerHealthRoutes(deps)
        registerDailyRoutes(deps)
        registerLeaderboardRoutes(deps)
        registerProgressRoutes(deps)
        registerProfileAndFriendsRoutes(deps)
        registerBillingAndConfigRoutes(deps)
    }
}
