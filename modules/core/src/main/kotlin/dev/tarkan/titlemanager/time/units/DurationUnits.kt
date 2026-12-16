package dev.tarkan.titlemanager.time.units

import dev.tarkan.titlemanager.time.TitleManagerDuration

val Int.ticks get() = toLong().ticks
val Long.ticks get() = TitleManagerDuration.ticks(this)

val Int.milliseconds get() = toLong().milliseconds
val Long.milliseconds get() = TitleManagerDuration.milliseconds(this)

val Int.seconds get() = toLong().seconds
val Long.seconds get() = TitleManagerDuration.seconds(this)

val Int.minutes get() = toLong().minutes
val Long.minutes get() = TitleManagerDuration.minutes(this)

val Int.hours get() = toLong().hours
val Long.hours get() = TitleManagerDuration.hours(this)

val Int.days get() = toLong().days
val Long.days get() = TitleManagerDuration.days(this)

val Int.weeks get() = toLong().weeks
val Long.weeks get() = TitleManagerDuration.weeks(this)
