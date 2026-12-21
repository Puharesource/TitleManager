# Minecraft expressions

Add `dev.tarkan.titlemanager:minecraft-expressions` to a Kotlin Multiplatform project or `minecraft-expressions-jvm` to a Java project. It depends on [Placeholder](../../engine/placeholder/README.md) and Text. Parse once during preparation, before selecting a recipient or consulting a registry. Reuse the resulting expressions for validation, playback or a preview.

## Choose a grammar

Existing files, plugin inputs and Core parsing entry points default to `MinecraftGrammar.LEGACY`. Opt in explicitly to `MinecraftGrammar.QUALIFIED` for one source. Installing a provider cannot change the choice. When a file references another file, choose the grammar of each source independently. Neither the plugin release nor legacy `configVersion` enables qualification.

| Source | Legacy identifier and argument | Qualified identifier and argument |
| --- | --- | --- |
| `${fx:wave}` | `fx`, `wave` | `fx`, `wave` |
| `${fx::wave}` | `fx`, `:wave` | `fx:wave`, absent |
| `${fx::wave:Hi}` | `fx`, `:wave:Hi` | `fx:wave`, `Hi` |
| `%{bank::coins:}` | `bank`, `:coins:` | `bank:coins`, empty string |
| `%{bank::coins::main}` | `bank`, `:coins::main` | `bank:coins`, `:main` |
| `%{builtin:name}` | `builtin:name`, absent | `builtin:name`, absent |

A single colon still starts an argument after the name. The reserved `builtin:` prefix on Placeholders remains part of the name. Use `parseVariables` in computed aliases to leave animation syntax literal. An effect such as `${fx::wave:Hi %{name}}` receives `Hi %{name}` intact. Only an effect that supports nested Placeholders should parse that argument again, using the same grammar. Escape a closing brace in an argument with `\}`.

## Compile or evaluate

```kotlin
import dev.tarkan.titlemanager.engine.placeholder.*
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar

val grammar = MinecraftGrammar.QUALIFIED
val request = grammar.parse("%{bank::coins:main}").single() as Variable
check(request == Variable("bank:coins", "main"))
val coins = placeholder(request.id, request.data).map { it as Int }
val registry = Placeholders<Int>().provider("bank:coins") { count, pocket ->
    if (pocket == "main") count else null
}
check(registry.evaluate(42).value(coins) == 42)
```

[The external consumer](../../scripts/contracts/consumer/expressions/src/commonMain/kotlin/ExpressionsDemo.kt) compares another `ExpressionParser`, the Minecraft grammar and direct construction. They share a single lookup per evaluation. Other applications can depend on `engine-placeholder` alone to implement the same contract. Hosts may define their own expression types. Core accepts only the three shared types and rejects unsupported expressions during compilation.

- For [animation extensions](https://github.com/Puharesource/TitleManager/issues/781), register a qualified identifier such as `fx:wave`. Use `AnimationCall.id` and the nullable `data` directly. Keep aliases and built-in shorthand distinct from the extension's short name. Never retry a missing qualified name as an unqualified call with different data.
- For [Minecraft playback](https://github.com/Puharesource/TitleManager/issues/784), pass a list of expressions and a Timing to Core's `AnimationParser.compile`. In standalone animation text, `IntermediaryParser(grammar = MinecraftGrammar.QUALIFIED).parseText(source)` keeps the choice across timed and inherited lines. JavaScript callers can use `TitleManagerCoreApi.getInstance().parseQualifiedAnimationText(source, 1)` to inspect nodes. Existing `parseAnimationText` and timeline helpers retain legacy syntax.
- For [Diagnostics](https://github.com/Puharesource/TitleManager/issues/803), keep the source and line context alongside expressions. A successful parse does not establish provider availability. The Minecraft parser preserves pipe suffixes for the plugin's transformation compiler. For example, `%{bank::coins|round:2}` produces `Variable("bank:coins|round", "2")`. Check exact pipe-containing aliases first, as the plugin does. Split transformation steps and escaped pipes only in the transformation compiler. The simple typed lookup above assumes a plain request.

Earlier Kotlin callers can still import the `Intermediary*Node` aliases in Core. Java callers using those pre-release types should switch to `Expression`, `Literal`, `AnimationCall` and `Variable` in `dev.tarkan.titlemanager.engine.placeholder` and recompile.

Run `./gradlew :minecraft:expressions:allTests :modules:core:allTests` and the [published contract checks](../../docs/contracts.md).
