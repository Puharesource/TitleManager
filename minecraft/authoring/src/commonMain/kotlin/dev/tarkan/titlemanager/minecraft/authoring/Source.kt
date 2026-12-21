package dev.tarkan.titlemanager.minecraft.authoring

/** One-based coordinates when a reader can report them. */
class SourceLocation(val name: String, val path: String, val line: Int?, val column: Int?) {
    override fun toString(): String = buildString {
        append(name)
        line?.let { append(":$it") }
        column?.let { append(":$it") }
        if (path.isNotEmpty()) append(" $path")
    }
}

class SourceException(val diagnostic: Diagnostic, cause: Throwable?) : IllegalArgumentException("${diagnostic.location}: ${diagnostic.message}", cause) {
    val location get() = diagnostic.location
    val problem get() = diagnostic.message

    constructor(location: SourceLocation, problem: String, cause: Throwable?) :
        this(Diagnostic("source.invalid", Stage.STRUCTURAL, Severity.ERROR, location, location.path, problem, null), cause)
    constructor(location: SourceLocation, problem: String) : this(location, problem, null)
}

sealed class SourceValue(val location: SourceLocation) {
    class Scalar(location: SourceLocation, val value: String) : SourceValue(location)
    class Mapping(location: SourceLocation, val entries: Map<String, SourceValue>) : SourceValue(location)
    class Sequence(location: SourceLocation, val items: List<SourceValue>) : SourceValue(location)
    class Null(location: SourceLocation) : SourceValue(location)

    fun fail(problem: String): Nothing = throw SourceException(location, problem)
    fun fail(code: String, problem: String, correction: String?): Nothing = throw SourceException(Diagnostic(code, Stage.STRUCTURAL, Severity.ERROR, location, location.path, problem, correction), null)

    fun mapping() = (this as? Mapping)?.entries ?: fail("Expected a mapping")
    fun mapping(allowed: Set<String>) = mapping().also { fields ->
        for ((key, value) in fields) {
            if (key !in allowed) value.fail("Unknown setting '$key'")
        }
    }

    fun text() = (this as? Scalar)?.value ?: fail("Expected text")
    fun integer() = text().toIntOrNull() ?: fail("Expected an integer")
    fun long() = text().toLongOrNull() ?: fail("Expected an integer")
    fun boolean() = text().lowercase().toBooleanStrictOrNull() ?: fail("Expected true or false")
    fun sequence() = (this as? Sequence)?.items ?: fail("Expected a sequence")
}
