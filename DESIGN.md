---
name: TitleManager
description: A voxel sunrise frames what players see. Clean, quiet controls help administrators recreate it.
colors:
  blue: "#385de3"
  rose: "#ff859a"
  rose-highlight: "#ffb5c2"
  progress: "#ff4265"
  link: "#9abfff"
  bg: "#040613"
  panel: "#101630"
  ink: "#f7f8ff"
  dim: "#bfc8ec"
  edge: "#303859"
  white: "#fff"
  light-bg: "#f4f6ff"
  light-ink: "#10163b"
  light-dim: "#404d71"
  light-edge: "#c4cce1"
  light-link: "#204ac4"
  light-rose: "#b2234e"
  selection-ink: "#110d28"
  control-hover: "#374675"
  dialog-backdrop: "#01051ec9"
  scrollbar: "#556294"
typography:
  wordmark:
    fontSize: "1.55rem"
    fontWeight: 800
    letterSpacing: "-0.04em"
  wordmark-mobile:
    fontSize: "1.15rem"
    fontWeight: 800
  build-version:
    fontSize: "clamp(0.625rem, 0.54em, 0.75rem)"
    fontWeight: 650
  lead:
    fontSize: "clamp(1.1rem, 1.6vw, 1.35rem)"
    lineHeight: 1.6
  disclosure:
    fontSize: "1.2rem"
    fontWeight: 800
  compact-button:
    fontSize: "0.86rem"
    fontWeight: 800
  footer:
    fontSize: "0.9rem"
    lineHeight: 1.6
  inline-code:
    fontFamily: "JetBrains Mono, ui-monospace, monospace"
    fontSize: "0.9em"
  display:
    fontFamily: "Bricolage Grotesque, Manrope Variable, sans-serif"
    fontSize: "clamp(2.375rem, 5.5vw, 5.5rem)"
    fontWeight: 800
    lineHeight: 1.04
    letterSpacing: "-0.037em"
  documentation-directory:
    fontFamily: "Bricolage Grotesque, Manrope Variable, sans-serif"
    fontSize: "clamp(2.4rem, 5vw, 4.25rem)"
  documentation-audience:
    fontFamily: "Manrope Variable, sans-serif"
    fontSize: "clamp(1.6rem, 2.8vw, 2.25rem)"
  headline:
    fontFamily: "Manrope Variable, sans-serif"
    fontSize: "clamp(1.7rem, 3vw, 3rem)"
    lineHeight: 1.12
    letterSpacing: "-0.035em"
  title:
    fontFamily: "Manrope Variable, sans-serif"
    fontSize: "1.45rem"
    lineHeight: 1.12
    letterSpacing: "-0.035em"
  body:
    fontFamily: "Manrope Variable, sans-serif"
    fontSize: "1rem"
    fontWeight: 550
    lineHeight: 1.6
  label:
    fontFamily: "Manrope Variable, sans-serif"
    fontWeight: 800
    lineHeight: 1.35
    letterSpacing: "-0.02em"
  metadata:
    fontFamily: "Manrope Variable, sans-serif"
    fontSize: "0.78rem"
    fontWeight: 650
    lineHeight: 1.35
  navigation:
    fontFamily: "Manrope Variable, sans-serif"
    fontSize: "0.97rem"
    fontWeight: 700
  hud:
    fontFamily: "Minecraft, monospace"
    fontSize: "min(3.3cqw, 5.25cqh)"
    fontWeight: 400
    lineHeight: 1
  code:
    fontFamily: "JetBrains Mono, ui-monospace, monospace"
    fontWeight: 500
    fontSize: "0.95rem"
    lineHeight: 1.65
rounded:
  inline-code: "0.3em"
  select-item: "4px"
  slider-track: "5px"
  pill: "999px"
  control: "6px"
  panel: "10px"
  dialog: "14px"
  circle: "50%"
spacing:
  row: "1rem"
  field: "12px"
  section: "3rem"
components:
  button-primary:
    backgroundColor: "{colors.rose}"
    textColor: "{colors.light-ink}"
    typography: "{typography.label}"
    padding: "0.75em 1.15em"
  button-primary-hover:
    backgroundColor: "{colors.rose-highlight}"
  button-secondary:
    backgroundColor: "{colors.panel}"
    textColor: "{colors.ink}"
    typography: "{typography.label}"
    padding: "0.75em 1.15em"
  button-plain:
    textColor: "{colors.link}"
    padding: "0"
    typography: "{typography.label}"
  button-icon:
    padding: "9px"
    rounded: "{rounded.control}"
  field:
    backgroundColor: "{colors.panel}"
    textColor: "{colors.ink}"
    rounded: "{rounded.control}"
    padding: "{spacing.field}"
    width: "100%"
  navigation:
    textColor: "{colors.ink}"
    typography: "{typography.navigation}"
  story-playback:
    rounded: "{rounded.circle}"
    textColor: "{colors.white}"
    size: "54px"
  story-cue:
    padding: "19px 0 0"
  lesson:
    textColor: "{colors.link}"
    padding: "16px 0"
  code-block:
    typography: "{typography.code}"
    backgroundColor: "{colors.panel}"
    rounded: "{rounded.panel}"
    padding: "1.3rem"
---

# TitleManager design system

## Overview

**First light**

The first thing a player sees is their server name suspended above a valley at dawn. The landscape works like a theater backdrop. The square sun and its reflection draw the eye toward the center, while darker trees on both banks frame the message.

As daylight moves across the valley, the player sees a different effect at each stop. The same blue, rose and white carry over into the controls. On guides and settings pages, a steady text column and fine rules give the reader room to work.

**Key characteristics**

- A luminous horizon between stepped silhouettes.
- Three distinct voices for page headings, instructions and game messages.
- Visible playback controls and direct access to every moment.

## Colors

### Primary

Rose keys carry the main action in both themes. A pale highlight catches the top edge and a deep red base gives the face room to press down. The label stays dark on hover and focus. On light pages the base also outlines the face.

### Secondary

Rose marks selected controls, focus, the current navigation link and inline link hover. A deeper red draws the played portion of the timeline. Blue links stay underlined in running text. Cobalt marks checked boxes and highlighted menu options.

### Neutral

Midnight surrounds slightly lighter panels. Headings take the brightest ink, while body copy uses a softer blue white. The light theme switches to white panels on a pale blue page and darkens the ink, rules, links and rose.

**The Horizon Rule.** Keep the valley dark at its edges in both themes so white game messages and playback controls remain visible.

## Typography

**The Player Rule.** Use Minecraft only for text a player would see in the game. Keep the controls around the preview in Manrope.

- **Display** uses Bricolage Grotesque ExtraBold in sentence case with tight tracking. The short heading beneath the story takes a blue through white to rose gradient in dark mode and solid ink in light mode.
- **Headlines and titles** use balanced Manrope lines for questions, sections and settings. The smaller title shares the headline tracking.
- **Body and labels** use Manrope Variable. Limit paragraphs and list items to 68ch. Increase weight for labels and use tabular numbers in controls.
- **Documentation sidebar** groups links under muted uppercase labels aligned with the section icons. Indent links and keep their text in sentence case.
- **Version pills** pair a feature name with its first supported release. Use compact metadata text and tabular numbers. When a reader selects a Minecraft version, pair color with a check mark or a short explanation of the limitation.
- **Game messages** use the HUD viewer’s Minecraft regular and bold fonts. The homepage opens with TitleManager above the greeting. Use the fictional name TM Example Server in server examples and lessons. Other previews size their type to the available space.
- **Code** uses JetBrains Mono without ligatures. Preserve indentation and scroll highlighted blocks horizontally. Set inline code at 0.9em on a subtle tinted background that follows wrapped lines.

## Layout

The landscape spans the viewport. Align navigation, playback, text and footer to a centered column at 91% width, capped at 1460px. Inner pages narrow to 1220px. Give paired sections equal columns and a fluid gap from 1.25rem to 5rem. A section starts with 4rem of space before its rule and 3rem after.

At 1180px the navigation folds into a menu and Configure with AI appears beside the story action. At 800px paired sections stack and section spacing contracts to 2.5rem before the rule and 2.2rem after. At 650px the story controls span 96% of the viewport. At 430px the brand and header controls tighten again. At 365px Download uses its icon alone so GitHub and the menu stay visible.

## Elevation & Depth

Distant structures fade into the sky. Dark banks and reflections sit in front of them. A translucent wash behind the header and a soft shadow behind the game text keep both readable as daylight changes. Elsewhere, panel color and single-pixel rules separate content. Search dims the page behind its dialog.

## Shapes

Square cuts define the landscape and the showcase artwork. Buttons echo them with two 3px steps at each corner. Fields keep small rounded corners. Code blocks and the compact menu share a larger radius, with the largest corners on the search dialog. The circular playback control and white scrubber thumb stand apart from the straight track.

## Components

- **Navigation** keeps the original logo, search, theme switch and Download in view. The open menu lays links out vertically on a panel. A 3px rose outline with a 4px offset marks keyboard focus. Search results move the outline inside the row.
- **Actions** pair a rose key with a quieter text link. Primary keys have a 4px base. Secondary keys use the panel color and a 2px base. Pressing a key leaves 1px of the base visible and keeps the hit area and focus outline fixed. Skip the 80ms transition for reduced motion. Icon buttons have a clear background at rest. Disabled keys use muted text and stay still.
- **Fields and code** sit on the panel color. Labels sit above full-width fields with a 0.4rem gap. Code blocks scroll after 30rem. Search caps its results at 55vh.
- **Story** pairs a play or pause control with five equal segments. Each segment has a labeled button below a 3px rail. The active label turns white. Scrubbing pauses playback. The introduction and primary action below the scene stay fixed.
- **Features** lives at /#features. Five scenes pair an in-game preview with a small interaction. The Sidebar switches between full layouts. Alternate landscape sides on wide screens. At 900px and below, put the preview above its controls.
- **Lesson links** align an arrow opposite the lesson name. Showcase links use illustrated panels at least 165px wide in a horizontally scrolling strip.

## Do's and Don'ts

### Do

- **Do** keep all five moments directly selectable, including on phones.
- **Do** start with a visible, paused example when reduced motion is enabled.
- **Do** keep a single 1px rule between adjacent lesson rows.

### Don't

- **Don't** use the pixel face for instructions, navigation or configuration values.
- **Don't** recolor or stretch the TitleManager logo when switching themes.
- **Don't** hide the current effect behind an automatic transition while someone focuses its Playground link.
