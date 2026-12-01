package com.arrowflow.server

import com.arrowflow.server.config.ServerConfig
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty

/** Entry point for the ArrowFlow Ktor backend server. */
public fun main() {
    val config = ServerConfig.fromEnv()
    val deps = ServerDependencies.createFromConfig(config)
    Runtime.getRuntime().addShutdownHook(
        Thread {
            deps.close()
        },
    )
    embeddedServer(Netty, port = config.port, host = config.host) {
        arrowflowModule(deps)
    }.start(wait = true)
}
