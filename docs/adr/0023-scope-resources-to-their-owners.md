# Scope resources to their owners

Configuration, integrations and player connections have different lifetimes. Bind the API to the caller when it acquires the service so the runtime can release the caller's work automatically. Give non-Bukkit hosts the same ability to define an owner's lifetime.

## Display ownership

Within one runtime, coordinate competing requests for the same display. Default to replacement where requests compete for a single slot. If a combat warning replaces a quest message, the quest's expiry or the quest plugin's removal must leave the warning intact. Preserve display-specific rules such as the return of a Background Actionbar. This leaves room for optional priority and restoration policies.

On plugin disable, release its registrations, scheduled work and owned sessions. On player disconnect, release that connection's state without ending shared work for other players. Follow the [Display session rules](0009-suppress-redundant-packets-within-a-display-session.md) when a delayed operation or closure arrives after replacement.

## Reload

Replace affected configuration-owned resources on a successful reload. Invalidate affected delivery state independently of the lifetime of the underlying request. Changing a Welcome must leave an unrelated tournament Countdown created by a plugin running on its original timeline. Keep the last working configuration active when a replacement fails wherever recovery is possible.

## Shutdown

Cancel work started by the runtime and close resources it created. Leave host-supplied resources open. Two previews can borrow one scheduler and closing either preview must leave the other running. Repeated closure is safe, and failed startup releases everything the attempt acquired.
