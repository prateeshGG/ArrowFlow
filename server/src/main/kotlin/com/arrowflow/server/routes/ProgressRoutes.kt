package com.arrowflow.server.routes

import com.arrowflow.server.ServerDependencies
import com.arrowflow.server.domain.ProgressSyncRequest
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route

internal fun Route.registerProgressRoutes(deps: ServerDependencies) {
    route("/v1/progress") {
        get {
            val user = RequestSecurityHelper.requireUser(call, deps)
            val response = deps.progressService.getProgress(user)
            call.respond(HttpStatusCode.OK, response)
        }

        post("/sync") {
            val user = RequestSecurityHelper.requireUser(call, deps)
            val request = call.receive<ProgressSyncRequest>()
            val response = deps.progressService.syncProgress(user, request)
            call.respond(HttpStatusCode.OK, response)
        }
    }
}
