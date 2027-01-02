# Working on HeliBoard REA

Use [this fork’s issue tracker](https://github.com/madsykle/heli-board-rea/issues)
for REA bugs. Include the version, edition, Android version, active settings
and a short reproduction in a blank editor. Use made-up input. Crop out the
suggestion row if it contains personal information.

## Where to start

Paths below are relative to [the keyboard sources](app/src/main/java/helium314/keyboard).

| Area | Entry points |
| --- | --- |
| Layouts and key geometry | [Layout formats](layouts.md), `keyboard/internal/KeyboardBuilder.kt` |
| Touch and gestures | `keyboard/PointerTracker`, `keyboard/KeyDetector` |
| Editor interaction | `latin/LatinIME.java`, `latin/inputlogic/InputLogic.java`, `RichInputConnection` |
| Candidates | `latin/Suggest.kt`, `latin/suggestions/SuggestionStripView.kt` |
| Theme and previews | [Theme notes](IOS27-THEME.md), `keyboard/KeyboardTheme.kt` |
| Experiments | `latin/Labs*.kt`, `settings/screens/LabsScreen.kt` |

Keep experimental behaviour behind the Labs build check and a default-off
switch. Preserve the original path when disabled. Exclude sensitive fields and
measure outcomes using aggregate counters. Keep file access, preferences and
model lookups off the touch path. See [privacy](PRIVACY.md).

## Build and verify

Use the [Build APK workflow](.github/workflows/build-apk.yml) in GitHub Actions.
It runs on pull requests, pushes to main, version tags beginning with `v` and
manual dispatch. It sets up JDK 21 and the Android toolchain, checks the merged
manifests and runs the selected unit tests. Add new test classes to the
`testDebugUnitTest` command with their fully qualified names and individual
`--tests` filters.

Without signing credentials the workflow produces a debug APK. With signing
configured it also verifies and uploads the signed Labs and Release APKs.
For publication, check the run’s commit, package IDs, version codes and signer.
Keep APKs, signing keys, personal models and real typing samples out of Git.

Describe what changed, which checks you ran, and any remaining uncertainty.
Disclose AI assistance. The [upstream AI guidelines](AI_USAGE.md) are retained
for reference. Direct fork-specific changes to this repository.
