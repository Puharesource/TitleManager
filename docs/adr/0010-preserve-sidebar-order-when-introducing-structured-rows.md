# Preserve Sidebar order when introducing structured rows

Existing `content` blocks and the string-based API put the first line at the bottom of the Sidebar. Reversing them would flip existing designs. Structured `rows` and the structured API use top-to-bottom order so authors can read the layout as players see it.

## Consequences

Legacy layouts show scores by default and replace the whole Sidebar for a matching world. Structured layouts hide scores by default and inherit omitted settings from the main Sidebar. A world can replace the entire row list. Omitting world overrides applies the same structured layout everywhere.

Conversion is opt-in. Reverse the row sequence once, keeping blank and repeated rows, and preserve the effective score visibility and layout in each world. Keep the Sidebar score that orders each row independent of its displayed value so a changing balance or player count cannot move the row.
