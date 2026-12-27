# Animate structured rich text

Formatting codes and inline images make string offsets unreliable when revealing or truncating visible content. Parse formatted input into structured Rich text before transforming or animating it. Allow callers to supply plain strings or construct Rich text directly.

An animation preserves styles and treats each Inline element as a unit. A typewriter effect reveals a Minecraft Player head in one step, just as it would reveal another game's custom icon. Applications can introduce new Inline elements without changing the animation.

Keep [MiniMessage and legacy formatting](0012-use-minimessage-for-rich-text.md), Minecraft font identifiers, texture atlases and Player head semantics in the Minecraft libraries. A renderer translates the result to its target representation and applies the appropriate fallback when a feature is unavailable.

## Formatting across targets

Define the supported Minecraft formatting language independently of the parser. Use Adventure as the reference for supported MiniMessage behaviour, including TitleManager's tag rules. Run the same authored examples on every supported Minecraft target and compare the resulting text, styles and Inline elements before rendering. Include nested tags, resets, escaping and invalid input so a parser change cannot silently reinterpret an existing design.

The same input and capabilities must produce equivalent results. A missing font can change how a renderer draws a span without changing how the parser understood it.
