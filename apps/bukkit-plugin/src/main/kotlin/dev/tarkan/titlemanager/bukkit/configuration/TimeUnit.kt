package dev.tarkan.titlemanager.bukkit.configuration

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialInfo

/** Unit of a duration in a TitleManager configuration file. */
@OptIn(ExperimentalSerializationApi::class)
@SerialInfo
@Target(AnnotationTarget.PROPERTY)
internal annotation class TimeUnit(val name: String)
