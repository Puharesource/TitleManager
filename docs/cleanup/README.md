# Initial cleanup review

The one-time [cleanup](https://github.com/Puharesource/TitleManager/issues/768)
ended at `f9283ea8`. Repeating Doctor on its tracked file list selected 509
Kotlin and Gradle Kotlin files and 145 website files. Both saved patches
were empty. For future changes use the [PR workflow](../../scripts/doctor/README.md).
The full-repository check remains available through `deep` and is read-only.

## Remaining findings

The [detekt pilot](../detekt.md) compared all 472 Kotlin sources with
`4154eea5` and found **73 existing findings and zero new findings**.
Each finding has a review in the corresponding batch. These documents have
no effect on the checks. There is no stored detekt baseline.

| Review | Complexity | Swallowed exceptions |
| --- | ---: | ---: |
| [Shared libraries and build logic](shared.md) | 18 | 1 |
| [Plugin and adapters](plugin.md) | 42 | 0 |
| [Applications, simulation and automation](apps.md) | 12 | 0 |

The original run had 73 complexity findings and six swallowed exceptions.
Extracting the padding operation removed one complexity finding. Five
translated command failures now retain their causes. Keep the remaining
checks visible when changing these paths. Light mode cannot check types,
so always run the full Gradle check too.

## PR preparation checks

[CI](../../.github/workflows/ci.yml) runs Doctor in check mode. Its
[disposable repository tests](../../scripts/doctor/test_doctor.py) make two
commits against a release branch, select an untracked file and run the draft
PR fix once. A shared library change expands verification to the consumer,
whose unformatted file must stay untouched. The tests compare the index,
saved patches and file contents, including a rename, deletion, restored
file, staged local work and an excluded fixture.

A committed formatting violation must block an update without changing
the checkout. A missing analyzer must replace the previous clean report
with an unavailable result. A missing or ambiguous target must stop even
the fix pass before writing.
