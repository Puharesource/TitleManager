package dev.tarkan.titlemanager.minecraft.storage

import dev.tarkan.titlemanager.ExperimentalTitleManagerApi

/** A player's immutable preferences and Welcome history keyed by Welcome context. */
@ExperimentalTitleManagerApi
class PlayerData<P : Any, H : Any>(val preferences: P, val welcomes: Map<String, H>)

/**
 * Blocking storage adapter. Use stable player identities across connections.
 * [P] and [H] are immutable preference and selection snapshots chosen by the host.
 * [PlayerPersistence] serializes calls on a worker. Hosts sharing a store across workers
 * must also support concurrent access.
 */
@ExperimentalTitleManagerApi
interface PlayerStore<P : Any, H : Any> : AutoCloseable {
    /** Supply defaults and an empty history for a new player. */
    fun load(player: String): PlayerData<P, H>

    fun savePreferences(player: String, preferences: P)

    fun saveWelcome(player: String, context: String, history: H)
}
