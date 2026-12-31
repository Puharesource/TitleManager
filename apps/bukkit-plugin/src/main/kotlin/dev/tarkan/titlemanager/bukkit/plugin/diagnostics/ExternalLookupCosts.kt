package dev.tarkan.titlemanager.bukkit.plugin.diagnostics

/** Keep only bounded provider names and counters, never player values or expansion parameters. */
internal class ExternalLookupCosts {
    enum class Outcome { SUCCESS, MISSING, UNRESOLVED, FAILED }

    private class Cost {
        var calls = 0L
        var nanos = 0L
        var max = 0L
        var missing = 0L
        var unresolved = 0L
        var failed = 0L
    }

    private val providers = mutableMapOf<String, Cost>()

    companion object {
        fun providerName(token: String) = when (token) {
            "%{balance}" -> "Vault balance"

            "%{group}" -> "Vault group"

            else -> "PlaceholderAPI " + token.substring(1, token.indexOf('_').coerceAtMost(41))
                .filter { it.isLetterOrDigit() || it == '-' || it == '.' }
        }
    }

    @Synchronized
    fun record(name: String, nanos: Long, outcome: Outcome) {
        val cost = providers[name] ?: providers.getOrPut(if (providers.size < 64) name else "Other") { Cost() }
        when (outcome) {
            Outcome.SUCCESS -> Unit
            Outcome.MISSING -> cost.missing++
            Outcome.UNRESOLVED -> cost.unresolved++
            Outcome.FAILED -> cost.failed++
        }
        cost.calls++
        cost.nanos += nanos
        cost.max = maxOf(cost.max, nanos)
    }

    @Synchronized
    fun slowest(): List<String> = providers.entries.sortedByDescending { it.value.max }.take(5).map { (name, cost) ->
        buildString {
            append("$name — ${cost.calls} calls, total ${cost.nanos / 1000} µs, max ${cost.max / 1000} µs")
            if (cost.missing > 0) append(", missing=${cost.missing}")
            if (cost.unresolved > 0) append(", unresolved=${cost.unresolved}")
            if (cost.failed > 0) append(", failed=${cost.failed}")
        }
    }
}
