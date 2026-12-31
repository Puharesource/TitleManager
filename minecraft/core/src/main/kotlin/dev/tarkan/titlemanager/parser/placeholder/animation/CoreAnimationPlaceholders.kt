package dev.tarkan.titlemanager.parser.placeholder.animation

import dev.tarkan.titlemanager.animation.CountdownAnimation
import dev.tarkan.titlemanager.animation.MarqueeAnimation
import dev.tarkan.titlemanager.animation.Motion
import dev.tarkan.titlemanager.animation.MotionAnimation
import dev.tarkan.titlemanager.animation.MotionSpec
import dev.tarkan.titlemanager.animation.ShineAnimation
import dev.tarkan.titlemanager.animation.TextDeleteAnimation
import dev.tarkan.titlemanager.animation.TextWriteAnimation
import dev.tarkan.titlemanager.parser.animation.serialization.IntAnimationDataSerializer
import dev.tarkan.titlemanager.parser.animation.serialization.StringAnimationDataSerializer

fun <TContext> AnimationPlaceholderRegistry.Builder<TContext>.addCoreAnimationPlaceholders() = addCoreAnimationPlaceholders { it }

fun <TContext> AnimationPlaceholderRegistry.Builder<TContext>.addCoreAnimationPlaceholders(shineColor: (String) -> String) = addCoreAnimationPlaceholders(shineColor, emptySet())

fun <TContext> AnimationPlaceholderRegistry.Builder<TContext>.addCoreAnimationPlaceholders(
    shineColor: (String) -> String,
    excluded: Set<String>,
): AnimationPlaceholderRegistry.Builder<TContext> {
    if ("countdown" !in excluded) {
        addSimple("countdown", dataSerializer = IntAnimationDataSerializer) { n ->
            CountdownAnimation(n ?: 0)
        }
    }

    if ("text_write" !in excluded) {
        addSimple("text_write", dataSerializer = StringAnimationDataSerializer) {
            TextWriteAnimation(it ?: "")
        }
    }

    if ("text_delete" !in excluded) {
        addSimple("text_delete", dataSerializer = StringAnimationDataSerializer) {
            TextDeleteAnimation(it ?: "")
        }
    }

    if ("marquee" !in excluded) {
        addSimple("marquee", dataSerializer = MarqueeAnimation.DataSerializer) { data ->
            val dataOrDefault = data ?: MarqueeAnimation.Data()

            MarqueeAnimation(dataOrDefault.text, dataOrDefault.timing, dataOrDefault.width)
        }
    }

    if ("shine" !in excluded) {
        addSimple("shine", dataSerializer = ShineAnimation.DataSerializer) { data ->
            val dataOrDefault = data ?: ShineAnimation.Data()

            ShineAnimation(
                dataOrDefault.text,
                shineColor(dataOrDefault.primaryColor),
                shineColor(dataOrDefault.secondaryColor),
                dataOrDefault.intermediaryTiming,
                dataOrDefault.startTiming,
                dataOrDefault.endTiming,
            )
        }
    }

    return addMotionPlaceholders(excluded)
}

fun <TContext> AnimationPlaceholderRegistry.Builder<TContext>.addMotionPlaceholders(
    excluded: Set<String> = emptySet(),
): AnimationPlaceholderRegistry.Builder<TContext> {
    for (motion in Motion.entries) {
        if (motion.id in excluded) continue
        addSimple(motion.id, dataSerializer = StringAnimationDataSerializer) {
            MotionAnimation(MotionSpec(motion.id, it ?: motion.example))
        }
    }

    return this
}
