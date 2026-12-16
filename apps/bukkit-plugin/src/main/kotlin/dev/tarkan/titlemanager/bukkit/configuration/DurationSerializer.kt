package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.YamlInput
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

internal object DurationSerializer : KSerializer<TitleManagerDuration> {
    override val descriptor = PrimitiveSerialDescriptor("TitleManagerDuration", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): TitleManagerDuration {
        val input = decoder.decodeString()
        return try {
            TitleManagerDuration.parse(input)
        } catch (failure: IllegalArgumentException) {
            val setting = (decoder as? YamlInput)?.getCurrentPath()?.toHumanReadableString() ?: "duration"
            throw SerializationException("Invalid $setting '$input'. ${failure.message}", failure)
        }
    }

    override fun serialize(encoder: Encoder, value: TitleManagerDuration) {
        val unit = when (value.clock) {
            TitleManagerDuration.Clock.TICKS -> "t"
            TitleManagerDuration.Clock.ELAPSED -> "ms"
        }
        encoder.encodeString("${value.quantity}$unit")
    }
}
