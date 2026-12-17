# Use MiniMessage for rich text

TitleManager uses Adventure MiniMessage for modern rich text so authors can reuse familiar Minecraft formatting. XML would require a separate grammar and escaping rules, while editors would still need help recognizing markup inside YAML values. Keep editor highlighting separate from the choice of message syntax.

## Consequences

Use paired, properly nested tags in examples and generated configurations wherever a tag has a body. Accept valid MiniMessage shorthand and resets. Strict mode would exclude resets, so use authoring warnings for likely mistakes without rejecting valid shorthand.

Existing installations keep legacy formatting. New installations use MiniMessage, and mixed mode supports incremental migration. A feature can override the global choice.
