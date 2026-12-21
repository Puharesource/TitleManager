# Scope extensions to an engine

An editor can preview two configurations with different providers for the same Placeholder. Give each engine its own registrations and environment so the previews can run together. A server plugin may expose one shared engine to its consumers.

## Names and ownership

Use namespaced identifiers for extensions. For example, `titlemanager:wave` and `myplugin:wave` can coexist. Allow shorthand for built-ins and preserve the meaning of existing aliases and designs when registrations change. Track the owner of each registration so disabling a plugin removes its contributions from that engine.

## Qualified references in Minecraft expressions

The existing grammar reads `${myplugin:wave}` as animation `myplugin` with argument `wave`. Installing an extension must never change that interpretation. Parse the reference before consulting the registry.

Use `::` for explicit qualification in the new grammar. Keep the single colon for arguments and for the internal identifier.

| Expression | Identifier | Argument |
| --- | --- | --- |
| `${myplugin::wave}` | `myplugin:wave` | None |
| `${myplugin::wave:Hello}` | `myplugin:wave` | `Hello` |
| `%{economy::balance}` | `economy:balance` | None |

Enable qualification only through a [format version](0026-version-configuration-independently-of-releases.md) or an explicit grammar choice. This also applies to standalone animation text. In the existing grammar `${myplugin::wave}` still passes `:wave` to `myplugin`, even when the qualified effect is installed.

## Placeholder values

Direct inputs and registered providers supply typed values. Keep a balance numeric through calculations and format it when needed for display. Other values include booleans, plain and Rich text, durations, dates, times and application-specific types.

Treat ordinary text values as literal by default. A player name that looks like markup or another Placeholder must remain a name. Callers can supply structured Rich text explicitly.
