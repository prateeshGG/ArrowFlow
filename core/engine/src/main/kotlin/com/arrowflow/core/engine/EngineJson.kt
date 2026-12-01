package com.arrowflow.core.engine

import kotlinx.serialization.json.Json

/**
 * Shared JSON serializer configuration and encode/decode helpers for `core/engine` models.
 */
public object EngineJson {
    /** Canonical [Json] instance used across client, server, and CLI tooling. */
    public val json: Json =
        Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        }

    /** Encodes a [Level] to a JSON string. */
    public fun encodeLevel(level: Level): String = json.encodeToString(level)

    /** Decodes a [Level] from a JSON string. */
    public fun decodeLevel(raw: String): Level = json.decodeFromString(raw)

    /** Encodes a [GameSnapshot] to a JSON string. */
    public fun encodeSnapshot(snapshot: GameSnapshot): String = json.encodeToString(snapshot)

    /** Decodes a [GameSnapshot] from a JSON string. */
    public fun decodeSnapshot(raw: String): GameSnapshot = json.decodeFromString(raw)

    /** Encodes a list of [TapEvent]s to a JSON string. */
    public fun encodeTapEvents(events: List<TapEvent>): String = json.encodeToString(events)

    /** Decodes a list of [TapEvent]s from a JSON string. */
    public fun decodeTapEvents(raw: String): List<TapEvent> = json.decodeFromString(raw)

    /** Encodes a [ReplayResult] to a JSON string. */
    public fun encodeReplayResult(result: ReplayResult): String = json.encodeToString(result)

    /** Decodes a [ReplayResult] from a JSON string. */
    public fun decodeReplayResult(raw: String): ReplayResult = json.decodeFromString(raw)
}
