package com.arrowflow.server.routes

import com.arrowflow.server.ServerDependencies
import com.arrowflow.server.domain.BillingVerifyRequest
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post

internal fun Route.registerBillingAndConfigRoutes(deps: ServerDependencies) {
    post("/v1/billing/verify") {
        val user = RequestSecurityHelper.requireUser(call, deps, isSubmitOrBilling = true)
        val request = call.receive<BillingVerifyRequest>()
        RequestSecurityHelper.requirePlayIntegrity(call, request.integrityToken, deps)
        val response = deps.billingService.verifyPurchase(user, request)
        call.respond(HttpStatusCode.OK, response)
    }

    get("/v1/config") {
        RequestSecurityHelper.enforceIpRateLimit(call, deps)
        call.respond(HttpStatusCode.OK, deps.configService.getConfig())
    }
}
