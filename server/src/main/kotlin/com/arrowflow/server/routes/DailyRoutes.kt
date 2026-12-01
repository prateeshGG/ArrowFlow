package com.arrowflow.server.routes

import com.arrowflow.server.ServerDependencies
import com.arrowflow.server.domain.DailySubmitRequest
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route

internal fun Route.registerDailyRoutes(deps: ServerDependencies) {
    route("/v1/daily") {
        get("/today") {
            RequestSecurityHelper.requireUser(call, deps)
            val response = deps.dailyChallengeService.getToday()
            call.respond(HttpStatusCode.OK, response)
        }

        post("/submit") {
            val user = RequestSecurityHelper.requireUser(call, deps, isSubmitOrBilling = true)
            val request = call.receive<DailySubmitRequest>()
            RequestSecurityHelper.requirePlayIntegrity(call, request.integrityToken, deps)
            val response = deps.dailyChallengeService.submit(user, request)
            call.respond(HttpStatusCode.OK, response)
        }
    }
}
