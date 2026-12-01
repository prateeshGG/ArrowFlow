package com.arrowflow.server.routes

import com.arrowflow.server.ServerDependencies
import com.arrowflow.server.domain.AddFriendRequest
import com.arrowflow.server.domain.ProfileUpdateRequest
import com.arrowflow.server.domain.ReportProfileRequest
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route

internal fun Route.registerProfileAndFriendsRoutes(deps: ServerDependencies) {
    route("/v1/profile") {
        post {
            val user = RequestSecurityHelper.requireUser(call, deps)
            val request = call.receive<ProfileUpdateRequest>()
            val response = deps.profileAndFriendsService.updateProfile(user, request)
            call.respond(HttpStatusCode.OK, response)
        }

        post("/report") {
            val user = RequestSecurityHelper.requireUser(call, deps)
            val request = call.receive<ReportProfileRequest>()
            val response = deps.profileAndFriendsService.reportProfile(user, request)
            call.respond(HttpStatusCode.OK, response)
        }

        delete {
            val user = RequestSecurityHelper.requireUser(call, deps)
            val response = deps.profileAndFriendsService.deleteProfile(user)
            call.respond(HttpStatusCode.OK, response)
        }
    }

    route("/v1/friends") {
        get {
            val user = RequestSecurityHelper.requireUser(call, deps)
            val response = deps.profileAndFriendsService.listFriends(user)
            call.respond(HttpStatusCode.OK, response)
        }

        post {
            val user = RequestSecurityHelper.requireUser(call, deps)
            val request = call.receive<AddFriendRequest>()
            val response = deps.profileAndFriendsService.addFriend(user, request)
            call.respond(HttpStatusCode.OK, response)
        }

        delete("/{friendId}") {
            val user = RequestSecurityHelper.requireUser(call, deps)
            val friendId = call.parameters["friendId"].orEmpty()
            val response = deps.profileAndFriendsService.removeFriend(user, friendId)
            call.respond(HttpStatusCode.OK, response)
        }
    }
}
