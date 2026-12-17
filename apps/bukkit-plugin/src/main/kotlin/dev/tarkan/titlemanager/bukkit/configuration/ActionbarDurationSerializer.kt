package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.YamlInput
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

internal fun parseActionbarDuration(input: String): TitleManagerDuration =
    TitleManagerDuration.parse(input).also {
        require(it.quantity > 0) { "Use a positive lifetime such as 20t or 1s" }
    }

internal object ActionbarDurationSerializer : KSerializer<TitleManagerDuration> {
    override val descriptor = PrimitiveSerialDescriptor("TitleManagerDuration", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): TitleManagerDuration {
        val input = decoder.decodeString()
        return try {
            parseActionbarDuration(input)
        } catch (failure: IllegalArgumentException) {
            val setting = (decoder as? YamlInput)?.getCurrentPath()?.toHumanReadableString() ?: "duration"
            throw SerializationException("Invalid $setting '$input'. ${failure.message}", failure)
        }
    }

    override fun serialize(encoder: Encoder, value: TitleManagerDuration) {
        encoder.encodeString(value.configString())
    }
}

internal fun TitleManagerDuration.configString(): String = when (clock) {
    TitleManagerDuration.Clock.TICKS -> "${quantity}t"
    TitleManagerDuration.Clock.ELAPSED -> "${quantity}ms"
}
