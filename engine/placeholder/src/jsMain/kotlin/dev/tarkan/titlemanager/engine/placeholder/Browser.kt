@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.engine.placeholder

/** JavaScript functions and arrays adapt to the same evaluation as Kotlin and Java. */
@JsExport
@JsName("Placeholders")
class BrowserPlaceholders<C : Any> {
    @JsExport.Ignore
    val registry = Placeholders<C>()

    fun provider(name: String, provide: (C, String?) -> Any?) = apply {
        registry.provider(name, provide)
    }

    fun <T : Any> alias(name: String, expression: Placeholder<T>) = apply {
        registry.alias(name, expression)
    }

    fun evaluate(recipient: C, inputs: Array<Input> = emptyArray()): Evaluation = registry.evaluate(
        recipient,
        inputs.associate { it.name to it.value },
    )
}

@JsExport
external interface Input {
    val name: String
    val value: Any
}

@JsExport
fun <T : Any, R : Any> mapPlaceholder(expression: Placeholder<T>, transform: (T) -> R?): Placeholder<R> = expression.map(transform)

@JsExport
fun dependencies(frame: Evaluation): Array<Request> = frame.dependencies().toTypedArray()
