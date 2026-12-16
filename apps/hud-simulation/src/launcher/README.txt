TitleManager HUD Viewer

Extract this entire ZIP into a writable folder. Use Java 25 and an internet
connection for the first start. The included wrapper fetches Gradle, Spigot
and Paper dependencies and prepares the simulation before any import.

Open Viewer.bat on Windows or Viewer.command on macOS. On Linux, or from
a terminal on macOS, run sh Viewer.command from this folder. To reuse
cached dependencies without networking, run sh Viewer.command --offline
or Viewer.bat --offline after the first successful launch.

Keep the terminal open. Open the printed http://127.0.0.1 address if a
browser does not open automatically. Press Ctrl+C to stop the Viewer.

Choose Import ZIP. Include redacted TitleManager 3.x YAML files at the ZIP
root and text animations in animations/. Changes replace whole files in
a supplied baseline. Only the local Viewer receives these files, and it
runs the plugin with temporary copies. Close the tab to discard the design.

https://titlemanager.tarkan.dev/web-viewer#preview-your-own-package
