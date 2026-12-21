package dev.tarkan.titlemanager.parser

import dev.tarkan.titlemanager.engine.placeholder.AnimationCall
import dev.tarkan.titlemanager.engine.placeholder.Expression
import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.engine.placeholder.Variable

/** Keep existing Kotlin animation and plugin callers on the shared expression model. */
typealias IntermediaryLineNode = Expression
typealias IntermediaryVariablePlaceholderNode = Variable
typealias IntermediaryAnimationPlaceholderNode = AnimationCall
typealias IntermediaryTextNode = Literal
