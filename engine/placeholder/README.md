# Typed Placeholders

Use `dev.tarkan.titlemanager:engine-placeholder` from Gradle or `engine-placeholder-jvm` from Maven. The library brings [Rich text](../text/README.md) and Kotlin platform libraries. Build both distributions with `./gradlew syncPublicMavenRepository :engine:placeholder:jsNodeProductionLibraryDistribution`. Use the version in `titleManagerCoreVersion` from `build/maven-repository` alongside Maven Central.

## Evaluate a balance

Configure a registry per host, then use it read-only. Reuse the expressions across frames and recipients. The host chooses the execution thread, supplies the recipient and owns lookups.

```kotlin
import dev.tarkan.titlemanager.engine.placeholder.*

data class Account(val cents: Long)

val registry = Placeholders<Account>()
    .provider("bank:balance") { account, wallet -> if (wallet == "main") account.cents else null }
    .alias("coins", placeholder("bank:balance", "main"))
val cents = placeholder("coins").map { it as? Long }
val label = cents.map { (it + 50L) / 100L }.map { "$" + it }.orElse("Unavailable")

val frame = registry.evaluate(Account(125075L), mapOf("name" to "<red>%{coins}"))
check(frame.display(label)?.plainText() == "$1251")
check(frame.value(cents.map { it * 2 }) == 250150L)
check(frame.display(placeholder("name"))?.text == "<red>%{coins}")
```

A named lookup starts as `Placeholder<Any>`. Narrow the value once with `map` and the following steps receive that type. Keep money in the host's numeric type. The example rounds nonnegative cents for the label only. The [Java example](../../scripts/contracts/consumer/placeholder/src/jvmMain/java/JavaBalance.java) uses `BigDecimal` and the [Kotlin example](../../scripts/contracts/consumer/placeholder/src/commonMain/kotlin/PlaceholderDemo.kt) uses an application-defined account and an instant.

- An alias can refer to an expression or a fixed `constant(value)`. Aliases take precedence over direct inputs, then providers. Only providers receive the argument. Configure each name once per category.
- A missing name, an alias cycle or a null provider or transformation result yields null. Further operations skip that value until `orElse` supplies a fallback. False, zero and empty strings remain available. Exceptions propagate to the host.
- `display` passes through explicit Rich text and makes every other available value a literal span. It never interprets text as another expression or as formatting. Supply immutable values and pure transformations.

## Browser

Install `engine/placeholder/build/dist/js/productionLibrary` as a local package. Use the Rich text exports from this package so the JS constructors match. The [ES module example](../../scripts/contracts/placeholder.mjs) exercises the generated entry point.

```ts
import { Placeholders, mapPlaceholder, placeholder } from "@titlemanager/placeholder"

const registry = new Placeholders<{ cents: number }>()
  .provider("bank:balance", (account, wallet) => wallet === "main" ? account.cents : null)
const frame = registry.evaluate({ cents: 125075 }, [{ name: "name", value: "<red>" }])
const label = mapPlaceholder(placeholder("bank:balance", "main"), cents => "$" + Math.round(cents / 100))
console.log(frame.display(label)?.plainText())
```

## Parsing and change notifications

[Expression parsers](https://github.com/Puharesource/TitleManager/issues/780) pass a resolved identifier and an opaque argument to `placeholder(name, argument)`. Null, empty and leading-colon arguments are distinct. Select the grammar and resolve shorthand before lookup, following [ADR 0019](../../docs/adr/0019-scope-extensions-to-an-engine.md). The registry never splits or normalizes a name.

For [reactive playback](https://github.com/Puharesource/TitleManager/issues/782), create one evaluation per recipient and independently refreshed piece of content. Evaluate all its expressions, retain the `dependencies()` snapshot with the recipient's scope, then discard the evaluation. The snapshot includes exact name and argument pairs for aliases, direct inputs, providers and missing requests. A host can subscribe to relevant changes and evaluate again when needed. It controls freshness and releases subscriptions with the display.

Evaluation performs no background work. It copies the direct input map and retains one result per distinct request for that evaluation, including missing results. [Common tests](src/commonTest/kotlin/dev/tarkan/titlemanager/engine/placeholder/PlaceholderTest.kt) assert one lookup for calculation and display. Run `./gradlew :engine:placeholder:allTests` and the [external contract checks](../../docs/contracts.md).
