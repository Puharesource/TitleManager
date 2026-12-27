@file:JvmName("Expressions")
@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.engine.placeholder

import dev.tarkan.titlemanager.engine.text.RichText
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.jvm.JvmName
import kotlin.jvm.JvmOverloads

/** Return null when the transformed value is unavailable. */
fun interface Transformation<T : Any, R : Any> {
    fun apply(value: T): R?
}

/** An immutable expression reusable across recipients and evaluations. */
@JsExport
class Placeholder<T : Any> internal constructor(
    internal val request: Request?,
    internal val transform: (Any?) -> T?,
) {
    /** Replace a missing value at this point in the pipeline. */
    fun orElse(fallback: T): Placeholder<T> = Placeholder(request) { transform(it) ?: fallback }

    /** Apply one operation to an available value. Missing values skip this step. */
    @JsExport.Ignore
    fun <R : Any> map(transform: Transformation<T, R>): Placeholder<R> = Placeholder(request) { raw ->
        this.transform(raw)?.let(transform::apply)
    }
}

/** The name and argument have already been parsed. Neither is interpreted as markup. */
@JsExport
@JvmOverloads
fun placeholder(name: String, argument: String? = null): Placeholder<Any> = Placeholder(Request(name, argument)) { it }

@JsExport
fun <T : Any> constant(value: T): Placeholder<T> = Placeholder(null) { value }

/** One exact dependency. A null argument differs from an empty argument. */
@JsExport
data class Request(val name: String, val argument: String?) {
    @JsExport.Ignore
    constructor(name: String) : this(name, null)
}

/** Runs on the caller's thread. Return null for unavailable data. */
fun interface Provider<C : Any> {
    fun provide(recipient: C, argument: String?): Any?
}

/** Control execution of a provider after resolving aliases. Missing requests have no provider. */
fun interface Lookup<C : Any> {
    fun resolve(request: Request, provider: Provider<C>?): Any?
}

/**
 * Configure one registry per host, then share it read-only. Complete registration before evaluating.
 * Aliases take precedence over direct inputs, which in turn take precedence over providers.
 */
class Placeholders<C : Any> {
    private val providers = mutableMapOf<String, Provider<C>>()
    private val aliases = mutableMapOf<String, Placeholder<*>>()

    fun provider(name: String, provider: Provider<C>) = apply {
        require(name !in providers) { "A provider named '$name' is already registered." }
        providers[name] = provider
    }

    fun alias(name: String, expression: Placeholder<*>) = apply {
        require(name !in aliases) { "An alias named '$name' is already registered." }
        aliases[name] = expression
    }

    /** Start a fresh evaluation for one recipient. Input values are borrowed, the map is copied. */
    @JvmOverloads
    fun evaluate(recipient: C, inputs: Map<String, Any> = emptyMap()): Evaluation {
        val direct = inputs.toMap()
        return Evaluation(aliases) {
            direct[it.name] ?: providers[it.name]?.provide(recipient, it.argument)
        }
    }

    /** Supply per-request execution or caching while retaining normal expression and alias semantics. */
    fun evaluateWith(lookup: Lookup<C>): Evaluation = Evaluation(aliases) {
        lookup.resolve(it, providers[it.name])
    }
}

/**
 * One synchronous evaluation. Discard after use. Resolved requests (including missing values)
 * are shared across expressions within this evaluation only. Never share across threads.
 */
@JsExport
class Evaluation internal constructor(
    private val aliases: Map<String, Placeholder<*>>,
    private val provide: (Request) -> Any?,
) {
    private val results = mutableMapOf<Request, Any?>()

    fun <T : Any> value(expression: Placeholder<T>): T? = expression.transform(resolve(expression.request))

    /** Only explicit Rich text carries styles. All other values become literal spans. */
    fun <T : Any> display(expression: Placeholder<T>): RichText? = value(expression)?.let {
        it as? RichText ?: RichText(it.toString())
    }

    /** Snapshot of all requests in this evaluation, including aliases and missing values. */
    @JsExport.Ignore
    fun dependencies(): Set<Request> = results.keys.toSet()

    private fun resolve(request: Request?): Any? {
        var current = request ?: return null
        if (current in results) return results[current]
        if (current.name !in aliases) return lookup(current)

        val path = mutableMapOf<Request, Placeholder<*>>()
        while (current !in results) {
            val alias = aliases[current.name] ?: return applyAliases(path, lookup(current))
            if (path.put(current, alias) != null) {
                // Only members of the cycle are missing. Outer aliases may still supply a fallback.
                for (key in path.keys.dropWhile { it != current }) {
                    path.remove(key)
                    results[key] = null
                }
                return applyAliases(path, null)
            }
            current = alias.request ?: return applyAliases(path, null)
        }
        return applyAliases(path, results[current])
    }

    private fun applyAliases(path: Map<Request, Placeholder<*>>, raw: Any?): Any? {
        var value = raw
        for ((key, alias) in path.entries.toList().asReversed()) {
            value = alias.transform(value)
            results[key] = value
        }
        return value
    }

    private fun lookup(request: Request): Any? = provide(request).also { results[request] = it }
}
