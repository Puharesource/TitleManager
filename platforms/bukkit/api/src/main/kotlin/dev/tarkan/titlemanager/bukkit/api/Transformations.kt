package dev.tarkan.titlemanager.bukkit.api

import java.util.function.BiFunction
import java.util.function.Consumer

/** Register transformations for an enabled plugin. For startup configuration use [TitleManagerServices.transformations] during onLoad. */
class Transformations internal constructor(private val manager: TitleManager) {
    /** Same validation and callback contract as [PlaceholderTransformationRegistry.register]. */
    fun register(
        name: String,
        validate: Consumer<List<String>>,
        transform: BiFunction<String, List<String>, String>,
    ): AutoCloseable {
        manager.checkActive()
        val registry = TitleManagerServices.transformations(manager.owner)
        return manager.scope.own(registry.register(manager.owner, name, validate, transform))
    }
}
