# Verify packet generation independently of TitleManager

The simulated server and client must be usable without TitleManager so that plugin behavior cannot define its own expected results. Reuse the target server's API conversion code, packet classes and serializers in memory wherever practical. When the simulator has to reproduce a conversion, verify it against independently obtained reference packets.

## Consequences

Keep stable reference packets for each distinct behavior so routine checks can run offline. Verify the simulator separately before using it to diagnose plugin failures. When TitleManager disagrees with verified behavior, capture the discrepancy in a failing regression test before fixing the plugin.

Test automatic runtime selection separately from forced adapter execution. The viewer also allows forcing a compatible adapter so that a developer can inspect a path the server would normally skip.
