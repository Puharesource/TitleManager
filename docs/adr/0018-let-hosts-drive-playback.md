# Let hosts drive playback

A server can slow down, a browser can skip frames and an editor can seek backwards. Let the host supply time and control execution so it can evaluate an animation at a chosen point without starting threads, scheduling jobs or sleeping. Offer automatic playback as an optional convenience over the same evaluation rules.

Minecraft supplies its own tick conventions and preserves the [clock of each duration](0011-preserve-the-clock-of-shared-durations.md). At ten ticks per second a twenty-tick Countdown lasts two seconds. An existing animation authored with a one-second elapsed duration still takes one second.

For live delivery, [skip obsolete frames](0007-avoid-unnecessary-hud-work-before-adding-parallelism.md) while preserving commands, Announcements, explicit requests and required display transitions. Evaluating a frame in an editor must be possible without sending a message to a player.

## Share preparation and isolate playback

Keep a reusable Definition immutable. Prepare it automatically for ordinary calls and allow explicit compilation for repeated use. Share compatible compiled work while keeping each Instance's start time, inputs and lifetime separate. Closing Alice's Sidebar leaves Bob's use of the same Definition intact.

Support both explicit evaluation with supplied inputs and reactive playback. In reactive playback the engine tracks which inputs each part uses. The host controls lookups, thread access and change notifications. A balance change only invalidates content that depends on that balance. After initial delivery, unchanged static content requires no recurring work.
