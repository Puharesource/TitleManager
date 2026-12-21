@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.engine.text

/** Preserve the host's immutable icon value alongside its optional fallback. */
@JsExport
class InlineIcon<T>(val value: T, override val fallback: String? = null) : InlineElement

@JsExport
fun runs(content: RichText): Array<RichText> = content.runs().toTypedArray()

@JsExport
fun graphemes(content: RichText): Array<RichText> = content.graphemes().toTypedArray()

@JsExport
fun styleGraphemes(content: RichText, transform: (Int, RichStyle) -> RichStyle): RichText = content.styleGraphemes(transform)
