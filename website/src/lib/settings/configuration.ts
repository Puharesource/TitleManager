import { example, type Settings } from "./shared"

const fallback = {
  font: "minecraft:default",
  text: "Survival",
  packId: "c2c8a448-228c-4716-a927-8c605dce84b0",
}
const fontFields = {
  font: "Use minecraft:default as the replacement font.",
  text: "Replace private glyphs with readable text. Leave this out to keep the original characters.",
  packId:
    "Use the lowercase UUID of the resource pack that supplies the font. Replace the sample UUID with your pack’s ID.",
}
const advanced: Settings = {
  guide: "configuration",
  descriptions: {
    usingConfig:
      "Set false for API-only mode. Automatic displays and schedules stop while plugins can still use the Bukkit API.",
    textFormat:
      "Choose the default text parser for all files. Use minimessage for tags, legacy for ampersand codes or mixed for both.",
    usingBungeeCord:
      "Enable proxy lookups for network player counts, including requests for a specific server.",
    checkForUpdates: "Allow TitleManager to check for plugin updates.",
    debug: "Log the runtime module and configuration mode at startup.",
    configVersion:
      "The migration tool carries this number over from config-version. Changing it does not select a plugin version.",
    databaseConnectionString:
      "Retained for compatibility with older files. TitleManager does not open a database connection with this field.",
    fontFallbacks:
      "Set a replacement for a custom font by its namespaced key. All uses of that font share the same fallback.",
    "fontFallbacks.*.font": fontFields.font,
    "fontFallbacks.*.text": fontFields.text,
    "fontFallbacks.*.packId": fontFields.packId,
  },
  examples: [
    example(
      "runtime",
      "Server defaults",
      "This server runs configured displays and reads MiniMessage tags. A display file can override the text format locally.",
      {
        usingConfig: true,
        textFormat: "minimessage",
        usingBungeeCord: false,
        checkForUpdates: false,
        debug: false,
      },
    ),
    example(
      "fonts",
      "Resource pack fallbacks",
      "When a player cannot use the custom logo font, show the word Survival in the default Minecraft font.",
      { fontFallbacks: { "hud:logo": fallback } },
    ),
    example(
      "migration",
      "Legacy fields",
      "These fields can appear in migrated files. Omit them when setting up a new server.",
      { configVersion: 0, databaseConnectionString: "" },
    ),
  ],
}
const placeholders: Settings = {
  guide: "placeholders",
  descriptions: {
    locale:
      "Select the language and separators for dates and numbers with a language tag such as en-US or da-DK.",
    numberFormat:
      "Control how the Vault balance appears in %{balance}. Named formats have their own patterns.",
    "numberFormat.enabled": "Set false to display the unformatted balance.",
    "numberFormat.format":
      "Use a decimal pattern for the balance. A zero requires a digit and a hash allows an optional digit.",
    dateFormat:
      "Set the Java date pattern for %{server-time}. HH uses the 24-hour clock, MM means month and mm means minutes.",
    aliases: "Give reusable text a name. Use the population alias as %{population} in any display.",
    formats:
      "Define a named number format and apply it with the format modifier, for example %{balance|format:coins}.",
    "formats.*.pattern":
      "Control grouping and decimal places. Use `#,##0.00` for thousands separators and exactly two decimals.",
    "formats.*.prefix": "Insert text before the formatted number, such as a currency symbol.",
    "formats.*.suffix":
      "Append a unit or label after the number. Include a leading space if needed.",
    refreshIntervalsMilliseconds:
      "Set a refresh interval per PlaceholderAPI token, %{balance} or %{group}. Use 100 to 86400000 milliseconds.",
  },
  examples: [
    example(
      "locale",
      "Dates and Vault balances",
      "With these settings a balance of 1250 displays as `1,250.00`. The server clock shows the abbreviated weekday and time, such as Fri 18:30.",
      {
        locale: "en-US",
        numberFormat: { enabled: true, format: "#,##0.00" },
        dateFormat: "EEE HH:mm",
      },
    ),
    example(
      "formats",
      "Aliases and number formats",
      "Use %{population} for a shared online count. With a Vault economy, %{balance|format:coins} shows a balance of 1250 as $1,250 coins.",
      {
        locale: "en-US",
        aliases: { population: "%{online}/%{max} online" },
        formats: { coins: { pattern: "#,##0", prefix: "$", suffix: " coins" } },
      },
    ),
    example(
      "refresh",
      "External refresh intervals",
      "Read the PlaceholderAPI Statistic expansion once per second and Vault balances every five seconds, even when the display updates more often.",
      {
        refreshIntervalsMilliseconds: { "%statistic_mob_kills%": 1000, "%{balance}": 5000 },
      },
    ),
  ],
}

export const configuration: Record<string, Settings> = {
  "config.yml": {
    guide: "configuration",
    descriptions: {
      schemaVersion: "Use 1. Without this marker, config.yml is a 2.x migration source.",
      configVersion: "Legacy release metadata. Keep it separate from schemaVersion.",
      mode: "Use standard for automatic displays or api-only for requests from commands and plugins.",
      general: "Configure logging and update checks.",
      "general.debug": advanced.descriptions.debug,
      "general.checkForUpdates": advanced.descriptions.checkForUpdates,
      "general.updateTrack":
        "Choose the least stable releases to include. Use stable, beta, alpha or snapshot.",
      formatting: "Choose the defaults for text, dates and numbers.",
      "formatting.textFormat": advanced.descriptions.textFormat,
      "formatting.locale": placeholders.descriptions.locale,
      "formatting.dateFormat": placeholders.descriptions.dateFormat,
      "formatting.numberFormat": placeholders.descriptions.numberFormat,
      "formatting.numberFormat.enabled": placeholders.descriptions["numberFormat.enabled"],
      "formatting.numberFormat.format": placeholders.descriptions["numberFormat.format"],
      "formatting.fontFallbacks": advanced.descriptions.fontFallbacks,
      "formatting.fontFallbacks.*.font": fontFields.font,
      "formatting.fontFallbacks.*.text": fontFields.text,
      "formatting.fontFallbacks.*.packId": fontFields.packId,
      integrations: "Choose which optional integrations to enable.",
      "integrations.bungeeCord": advanced.descriptions.usingBungeeCord,
    },
    examples: [
      example(
        "runtime",
        "Global settings",
        "Use MiniMessage, a 24-hour clock and US number separators. Update checks and proxy support are off.",
        {
          schemaVersion: 1,
          mode: "standard",
          general: { debug: false, checkForUpdates: false, updateTrack: "stable" },
          formatting: {
            textFormat: "minimessage",
            locale: "en-US",
            dateFormat: "HH:mm",
            numberFormat: { enabled: true, format: "#,###.##" },
          },
          integrations: { bungeeCord: false },
        },
      ),
      example(
        "fallbacks",
        "Upgraded settings",
        "An upgraded file can retain its release metadata and provide a fallback for a custom font.",
        {
          schemaVersion: 1,
          configVersion: 7,
          formatting: { fontFallbacks: { "hud:logo": fallback } },
        },
      ),
    ],
  },
  "placeholders.yml": {
    guide: "placeholders",
    descriptions: placeholders.descriptions,
    examples: [
      example(
        "formats",
        "Reusable aliases and formats",
        "Use %{population} in a display or apply the coins format with %{balance|format:coins}.",
        {
          aliases: { population: "%{online}/%{max} online" },
          formats: { coins: { pattern: "#,##0", prefix: "$", suffix: " coins" } },
          refreshIntervalsMilliseconds: { "%{balance}": 5000 },
        },
      ),
    ],
  },
  "advanced.yml": advanced,
  "placeholder.yml": placeholders,
  "gradients.yml": {
    guide: "animations",
    descriptions: {
      gradients: "Name each palette so multiple animations can use it.",
      "gradients.*.colorSpace":
        "Choose how colors blend. HSL follows the hue wheel and OKLCH uses perceptual lightness. Append Long to take the longer hue path.",
      "gradients.*.precision":
        "Set a positive number of color samples for cycle and gradient. The cgradient animation uses the text length plus one.",
      "gradients.*.colors":
        "List at least two colors in order. Quote hex values so YAML keeps the leading hash.",
    },
    examples: [
      example(
        "palette",
        "Named gradients",
        "Edit glacier under gradients in gradients.yml to change the colors in the default Player list.",
        {
          gradients: {
            glacier: {
              colorSpace: "OKLCH",
              precision: 100,
              colors: ["#ff6a90", "#ffc46b", "#fff2bd"],
            },
          },
        },
      ),
    ],
  },
  "integrations.yml": {
    guide: "configuration",
    descriptions: {
      combatLogX:
        "Set false to mark the CombatLogX hook inactive. Enabling the check does not currently suppress the Sidebar during combat.",
    },
    examples: [
      example(
        "combat",
        "CombatLogX diagnostics",
        "Run `/tm diagnostics` to see whether TitleManager detects CombatLogX. With this setting the report marks the hook as disabled.",
        { combatLogX: false },
      ),
    ],
  },
  "icons.yml": {
    guide: "formatting",
    descriptions: {
      icons: "Name each sprite or player head so you can insert it in several messages.",
      "icons.*.sprite":
        "Use a sprite identifier for an item, block or particle. Choose either sprite or head per icon.",
      "icons.*.atlas": "Select the texture atlas for a sprite. The heart comes from particles.",
      "icons.*.head":
        "Use a player name, UUID or texture key. The name placeholder shows each viewer their own head.",
      "icons.*.fallback":
        "Use text when the icon cannot render. An empty string hides just the icon.",
    },
    examples: [
      example(
        "icons",
        "Named icons",
        "Add these entries to icons.yml. Use <icon:heart> %{health} or <icon:portrait> %{name} in a MiniMessage or mixed display.",
        {
          icons: {
            heart: { sprite: "heart", atlas: "particles", fallback: "Health" },
            portrait: { head: "%{name}", fallback: "" },
          },
        },
      ),
    ],
  },
  "styles.yml": {
    guide: "formatting",
    descriptions: {
      styles: "Give each group of text decorations its own name.",
      "styles.*.color": "Use a named color or a quoted hex color.",
      "styles.*.bold": "Render thicker letters.",
      "styles.*.italic": "Slant the text. Set false to remove inherited italics.",
      "styles.*.underlined": "Draw a line beneath the text.",
      "styles.*.strikethrough": "Draw a line through the text.",
      "styles.*.obfuscated": "Replace letters with changing random glyphs.",
      "styles.*.shadow": "Set false for no shadow or supply a color and opacity.",
      "styles.*.shadow.color": "Use a named color or hex value for the shadow.",
      "styles.*.shadow.opacity": "Choose a value from 0 for transparent to 1 for opaque.",
      "styles.*.font": "Use a namespaced font key from a resource pack.",
      "styles.*.fallback":
        "Give a custom font a fallback. Match any existing rule in advanced.yml for this font.",
      "styles.*.fallback.font": fontFields.font,
      "styles.*.fallback.text": fontFields.text,
      "styles.*.fallback.packId": fontFields.packId,
    },
    examples: [
      example(
        "decoration",
        "Named text styles",
        "Add these entries to styles.yml. Wrap text in <style:heading>Survival</style> to reuse this formatting in MiniMessage or mixed mode.",
        {
          styles: {
            heading: { color: "gold", bold: true, italic: false, underlined: true },
            sold: { strikethrough: true },
            secret: { obfuscated: true },
          },
        },
      ),
      example(
        "shadows",
        "Text shadows",
        "Apply <style:warning>Raid</style> to draw a dark red shadow behind the message.",
        {
          styles: { warning: { color: "red", shadow: { color: "#660000", opacity: 0.8 } } },
        },
      ),
      example(
        "font",
        "Custom fonts",
        "Use <style:logo>Survival</style> to apply the resource pack’s font. The fallback covers every use of hud:logo.",
        {
          styles: { logo: { font: "hud:logo", fallback } },
        },
      ),
    ],
  },
}
