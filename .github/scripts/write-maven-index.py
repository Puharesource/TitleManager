#!/usr/bin/env python3
from __future__ import annotations

from pathlib import Path

root = Path("build/maven-repository")
root.mkdir(parents=True, exist_ok=True)
(root / "index.html").write_text(
    """<!doctype html>
<html lang=\"en\">
<head>
  <meta charset=\"utf-8\">
  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">
  <title>TitleManager Maven Repository</title>
  <style>body{font-family:system-ui,sans-serif;max-width:860px;margin:3rem auto;padding:0 1rem;line-height:1.55}code,pre{background:#f4f4f5;border-radius:.35rem}code{padding:.1rem .25rem}pre{padding:1rem;overflow:auto}</style>
</head>
<body>
  <h1>TitleManager Maven Repository</h1>
  <p>Add this repository to consume the public TitleManager API artifacts:</p>
  <pre><code>repositories {
    maven("https://repo.tarkan.dev")
}</code></pre>
  <pre><code>dependencies {
    compileOnly("dev.tarkan.titlemanager:bukkit-api:3.0.0-SNAPSHOT")
}</code></pre>
  <p>Use <code>engine</code> for the standalone presentation engine or <code>engine-color</code> for gradients. Import <code>titlemanager-bom</code> to align versions. Use <code>bukkit-api</code> for installed plugins. It includes <code>titlemanager-core</code> transitively. Legacy artifacts, if migrated into this repository, remain available under their original Maven paths.</p>
</body>
</html>
""",
    encoding="utf-8",
)
