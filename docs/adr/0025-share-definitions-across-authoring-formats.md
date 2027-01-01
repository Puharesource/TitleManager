# Share definitions across authoring formats

A Sidebar built in code and the same Sidebar loaded from a file should behave identically. Decode each format into a model that preserves what the author supplied, then resolve references and defaults into the same immutable Definitions the public API constructs. Keep [compilation and playback](0018-let-hosts-drive-playback.md) independent of the file representation.

## Authoring

Support YAML and programmatic Definitions in 3.0.0. Defer the separate JSON configuration adapter until a consumer needs it. The pre-release adapter demonstrated equivalent Sidebar behaviour, but supporting another authoring format adds a parser, validation cases and published APIs to maintain. Keep JSON output for Diagnostics, schemas and automation. The presentation engine requires no configuration parser.

Preserve the difference between an omitted setting and an explicit default until inheritance is resolved, as in [world-specific Sidebar rows](0010-preserve-sidebar-order-when-introducing-structured-rows.md).

Separate animation and expression syntax from evaluation. Supply the existing Minecraft syntax as a first-party implementation. Applications can use another parser or construct expressions directly. Two parsers can represent the same lookup even when one reads `%{name}` and the other reads `{{ name }}`.

Allow registered extensions to contribute a namespaced configuration section, validation rules and a schema. Keep known settings strict. Preserve and diagnose an unrecognized extension section without executing it or silently dropping it when saving.

## Portable validation

Hosts supply source documents and available capability information. Keep these questions separate so an editor can report what it knows offline.

| Stage | Example |
| --- | --- |
| Structural | Does each row have a supported shape? |
| Semantic | Does the referenced animation exist, and are its expressions valid? |
| Platform | Can this player receive a custom Sidebar value? |
| Live | Is the requested economy provider registered on this server? |

Expose Diagnostics through a public API with stable codes, severity, context, source locations where available and optional suggested corrections. Distinguish an outstanding live check from a failed check. Tools can present the same finding differently without parsing console messages.

Portable validation lets a host implement an offline editor. [Website previews](0014-limit-website-previews-to-multiplatform-features.md) retain their existing scope.
