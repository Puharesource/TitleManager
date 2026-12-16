# Choose gradient interpolation independently of color notation

Authors can mix hexadecimal and OKLCH stops in the same gradient. Inferring the interpolation color space from a stop would let a change in notation alter the colors between stops. Named gradients use their configured color space, and inline gradients keep RGB interpolation unless the author explicitly selects another color space.

## Consequences

An inline gradient with two `oklch(...)` stops still uses RGB interpolation by default. An author can also select OKLCH interpolation while keeping every stop in hexadecimal, as in `%{gradient:[#ff0000,#0000ff,oklch long,bold]Hello}`. The selectors `oklch` and `oklch long` are case-insensitive and can appear anywhere among the stops and formatting flags. Conflicting selectors are an error.

The plugin and documentation previews share the Kotlin Multiplatform color parser and interpolation rules. Keep the public hex parser strict so callers can still use it to validate hexadecimal input. The general parser accepts opaque, space-separated `oklch()` values with numeric or percentage lightness and chroma, and hue in degrees or CSS angle units. Follow [CSS Color 4](https://www.w3.org/TR/css-color-4/#specifying-oklab-oklch) for normalizing numeric values. Reject malformed or non-finite values, alpha, missing components, calculations and relative colors.

## Rendering

OKLCH gradients retain the original lightness, chroma and hue until each sample is ready for display. Converting stops to Minecraft RGB first would discard precision and could change the path between them. For a sample outside sRGB, reduce chroma while preserving lightness and hue, then apply the usual [server version fallback](0003-group-minecraft-versions-by-behavior.md).

Use the [shorter hue path](https://www.w3.org/TR/css-color-4/#hue-interpolation) for OKLCH and the longer path for OKLCH Long. Equal hues in the longer mode make a full turn. Apply this rule only when both stops have a meaningful hue. A fade to gray keeps the other stop's hue to avoid a rainbow as the color fades. Two neutral stops stay neutral.

Inline OKLCH gradients assign one color per Unicode code point and include both endpoints. A single code point takes the first color. Existing inline RGB gradients stop one step short of the end color. Keep that behavior so upgrading leaves existing text unchanged. Named animations retain their timing, sampling and looping behavior in every color space.

## Invalid input

Reject an invalid named gradient with its name and offending value. A failed reload keeps the running configuration. At runtime, a malformed color placeholder leaves the current style unchanged, and an invalid inline gradient preserves its text without adding colors or formatting. This keeps the rest of the HUD update visible. Warn once per distinct error and bound the number of remembered errors so repeated updates cannot grow the warning cache indefinitely.
