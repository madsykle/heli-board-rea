# HeliBoard REA changelog

[Unreleased Labs changes](#unreleased) · [4.2-rea.2](#42-rea2) · [4.2-rea.1](#42-rea1) · [Upstream history](#upstream-history)

**Release** is the everyday keyboard. **Labs** installs alongside it and adds
experiments under **Advanced → Labs**. Each edition has its own settings,
dictionaries and local storage.

## Unreleased

These changes are on the [Labs branch](https://github.com/madsykle/heli-board-rea/tree/labs/touch-strip).
The [published 4.2-rea.2 APKs](https://github.com/madsykle/heli-board-rea/releases/tag/4.2-rea.2)
predate them. Development builds can still display version code 4202.

### Selected HeliBoard 4.3 fixes

Ten independent switches under **Advanced → Labs** start off. Results are
session counts. These are selective ports from [4.3-beta2](https://github.com/HeliBorg/HeliBoard/releases/tag/v4.3-beta2).

- [Keyboard startup](https://github.com/HeliBorg/HeliBoard/commit/50628345) randomly
  defers inflation of the emoji and clipboard panels on eligible view creations.
  Compare creation times and the first cost of inflating each deferred panel.
- [Word deletion](https://github.com/HeliBorg/HeliBoard/commit/c04a1ee9) uses a
  longer swipe step. Enable **Advanced → Delete swipe** too. Slide back to
  shrink the selection, then lift to delete. Labs custom layouts can also
  use the [delete-word action](https://github.com/HeliBorg/HeliBoard/commit/45933187)
  while the word deletion trial is active.
- [History](https://github.com/HeliBorg/HeliBoard/commit/c768bf5e) skips ambiguous
  sentence-start capitalization when both forms are valid. REA protects
  frequent history entries on automatic reverts or gesture rejection using
  the existing background dictionary worker. Explicit removal still works.
  The separate personal learner and autocorrect policy are unchanged.
- [Word boundaries](https://github.com/HeliBorg/HeliBoard/commit/bb85c36f) exclude
  enclosing word connectors while preserving internal apostrophes and hyphens.
- [Emoji search](https://github.com/HeliBorg/HeliBoard/commit/b6b62e83) adds
  results from installed secondary languages after primary matches. The same
  trial recognizes pairs of regional indicators as emoji.
- [Dictionary refresh](https://github.com/HeliBorg/HeliBoard/commit/4034b46b)
  compares the normal wait for the next lookup with requesting a background
  refresh right after a personal dictionary edit. Edits are assigned at random.
  No new permissions or changes to contact access.
- [Glide](https://github.com/HeliBorg/HeliBoard/commit/a37fb339) removes duplicate
  suggestions after capitalization, preserving the first match. Lists with a
  pending capitalization correction stay unchanged.
- [Recent emoji](https://github.com/HeliBorg/HeliBoard/commit/e90a1257) raises
  the history and grid limits to 80. Returning to the normal limit can trim
  the saved list on the next emoji pick.
- [Clipboard](https://github.com/HeliBorg/HeliBoard/commit/cfef63b9) gives the
  close button a larger tap target within the existing suggestion card.
- [Split keyboard](https://github.com/HeliBorg/HeliBoard/commit/e1a981be) uses
  the split mode selected in **Appearance** when building the keyboard.

### Local learning

- Added **Learn from typing**, off by default. It learns fully typed words and
  adjacent word pairs on the device. It requires personalised suggestions.
- With **Model suggestion order → A-B test**, the learner scores completions
  in the background while the original comparison continues. **On** lets
  learned completions move to the first suggestion. **Off** pauses learning.
- Two occurrences of a pair can produce a completion after one letter. A word
  on its own needs four occurrences and at least two letters. The learner
  leaves autocorrection targets and space commits alone.
- Skips suggestion picks, changed spellings, glide input, immediate deletions,
  incognito, password, URL, email and no-personalised-learning fields.
- Shows vocabulary size, pair count, first-choice hits with and without local
  learning, and how often the two rankings differ. Each comparison happens
  before the learner adds that answer.
- Stores up to 2,048 words and 4,096 pairs in private no-backup storage.
  A single occurrence can be saved. The file is separate from model export.
  Restoring keyboard settings cannot opt you into learning.
- **Clear learned words and pairs** deletes this file and its counters after
  confirmation. Turning learning off keeps the file. Disabling **Personalized
  suggestions** also clears it and switches the learner off.

[Learning guide](https://github.com/madsykle/heli-board-rea/blob/labs/touch-strip/MODEL_FORMAT.md#learning-from-typing-in-labs) · [Implementation](https://github.com/madsykle/heli-board-rea/commit/4feb6a0) · [Privacy changes](https://github.com/madsykle/heli-board-rea/commit/d549d9d)

### Selection and motion

- Added **Align overflow swipes**. The original popup offset could select
  the row above the finger. This option aligns eligible drag selections
  with the displayed cells and compares both detectors on the same releases.
  Separate taps, character popups and touch exploration keep their behaviour.
- Updated the optional emoji and suggestion fades to brighten quickly and
  settle gently. The correction row starts at 94% opacity, up from 80%.
  The durations remain 100 ms for emoji and 80 ms for suggestions.

[Overflow fix](https://github.com/madsykle/heli-board-rea/commit/1c0956e) · [Motion changes](https://github.com/madsykle/heli-board-rea/commit/c0361a7) · [Changes since 4.2-rea.2](https://github.com/madsykle/heli-board-rea/compare/4.2-rea.2...labs/touch-strip)

## 4.2-rea.2

**2 January 2027 · Version code 4202** · [Downloads and checksums](https://github.com/madsykle/heli-board-rea/releases/tag/4.2-rea.2) · [Full comparison](https://github.com/madsykle/heli-board-rea/compare/701dd5c...4.2-rea.2)

Install the same edition over 4.2-rea.1 to keep its data. Both APKs retain
their package IDs and signing certificate. Release keeps the existing typing
defaults. All keyboard experiments below are exclusive to Labs.

### Touch accuracy and predictions

- **Touch offset correction** compares the original and adjusted keyboards
  across randomly assigned text fields. The upward adjustment changes
  smoothly between the three letter rows. A field keeps its assignment.
- **Touch correction A/B** reports taps, quick deletes per 1,000 taps,
  vertical offset and autocorrection reversals. Compare totals and nine
  keyboard regions. The summary shows the change in delete and revert
  rates and the average vertical offset for each row.
- **Model order · A/B only** separates randomised fields from daily use.
  Compare first-choice and anywhere-in-list hits after one and two letters.
  Existing historical counters are preserved.
- **Export model** saves a copy of the imported model to a destination you
  choose. The APK contains no personal model. The import and export format
  is documented in the model guide.

### Suggestions, autocorrection and clipboard

- **Quoted original** displays the original spelling on the left, the best
  candidate in the centre and an alternative on the right. Tapping the
  quoted word keeps the original spelling without inserting quotation marks.
- **Equal suggestion slots** gives the three main choices equal widths and
  makes room for narrower emoji choices when space permits.
- **Correction pill** highlights the centre candidate only while a correction
  is pending. The highlight draws behind the text.
- Enabled strip options work together during daily use. **A/B comparison**
  randomises each enabled option by field and keeps its results separate.
- **Autocorrection undo chip** offers Undo for five seconds. It checks the
  selection and the exact corrected word and separator at the cursor before
  restoring the original. New input dismisses the chip.
- Fixed stale taps and popup actions when the word or field changes.
  Cancelling a removal or dragging away from the bin no longer arms the
  next tap. Removing a suggestion preserves the remaining slot assignments
  and leaves the engine’s space-commit decision intact.
- Fixed the toolbar staying open after leaving the clipboard. Paste and
  close actions stay inside the available strip width. Autofill and
  clipboard actions must belong to the current visible row.

### Dark appearance, motion and cursor control

- **Refined dark keyboard** adds inset keycaps, a compact suggestion row,
  a trailing toolbar control and a rounded Return arrow to iOS 27 Dark.
  Refined portrait key spacing keeps the letter touch targets in place.
  Fixed incomplete redraws on software-rendered keyboards.
- **Wider Return key** reserves a quarter of the four-key portrait bottom
  row for Return. This changes the tap areas and leaves less room for space.
- Optional fades cover key preview release (60 ms), the first suggestion
  row (80 ms), toolbar changes (100 ms), trackpad labels (70 ms) and the
  emoji grid (100 ms). The incoming controls are usable during the fade.
- **Steadier trackpad** preserves cursor progress through small changes
  in movement while holding space. The cursor step size stays the same.
- **Trackpad activation cue** uses the system gesture-start vibration
  on Android 11 and later when vibration is enabled. It respects Do Not
  Disturb. Labs counts holds that moved the cursor and reversals.
- Fixed interrupted previews, stale trackpad fades and repeated emoji
  animations. Reopening a panel cancels obsolete category scrolling.
  Repeated setup during one opening keeps the current transition.

### Glide, address fields and emoji

- Labs reports whether the separately supplied glide library is loaded.
  **Grey glide trail** preserves the existing visibility and fade settings.
  **Live glide suggestions** highlights the leading candidate in the centre
  during a swipe. The final glide selection is unchanged.
  Separate daily and comparison counts cover starts, cancellations, completed
  gestures and quick deletes after lifting the finger.
- **Period for URLs and email** inserts a period beside space when there
  is room. It leaves saved layouts untouched.
- **Compact URL keyboard** hides the strip in eligible portrait URL fields
  and makes room for autofill when needed. **Dim Go for empty URLs**
  changes the appearance of Go while keeping the key usable. Compare
  keyboard height, empty Go presses and switches to the symbols layout.
- **Seven-column emoji grid** spaces emoji evenly across supported
  full-width portrait keyboards, including recents.
- **Emoji search and bottom categories** places search at the top and
  scrollable categories between ABC and backspace. The bottom bar replaces
  the emoji spacebar on supported layouts. Labs tracks time to the first
  emoji pick, searches and panels closed without a pick.

### Performance and diagnostics

- **Faster key previews** skips a second size calculation. Compare setup
  time, first draw, reuse, missed draws and tap-to-preview latency.
- **Faster key highlights** compares the original renderer with a simpler
  highlight. The paired trial uses both styles in random order across
  eligible fields. Frame timing reports include frames over one or two
  refresh intervals and dropped timing reports.
- Fixed timing samples from interrupted previews and old windows.
  Reattaching the keyboard waits for a fresh draw before counting it.
- **Compare refinements by field** separates everyday behaviour from
  comparisons of enabled rendering, motion, trackpad and URL options.
  Glide, emoji, strip and model comparisons have their own controls.

### Builds and documentation

- The build workflow publishes the signed Labs artifact first, then debug
  and signed Release. It runs the manifest privacy guard, selected unit
  tests and APK signature verification.
- Updated the README, privacy and contribution guides, issue forms and
  pull request template. Added a model format guide and release history.
  Removed the redundant debug build workflow and unused discussion forms.
- Excluded local training files, signing material, downloaded APKs and
  personal working notes from Git.

[Build and tests](https://github.com/madsykle/heli-board-rea/actions/runs/53253877588) · [Setup](https://github.com/madsykle/heli-board-rea/blob/4.2-rea.2/README.md) · [Privacy](https://github.com/madsykle/heli-board-rea/blob/4.2-rea.2/PRIVACY.md) · [Model format](https://github.com/madsykle/heli-board-rea/blob/4.2-rea.2/MODEL_FORMAT.md)

## 4.2-rea.1

**October–November 2026 · Version code 4201** · [First REA development series](https://github.com/madsykle/heli-board-rea/compare/v4.2...701dd5c)

The fork started from upstream HeliBoard 4.2. This section covers the
initial REA builds through [15 November](https://github.com/madsykle/heli-board-rea/commit/701dd5c).

### Keyboard and installation

- Introduced the REA app identity, separate provider authorities and
  signed update builds. Release uses `com.rea.heliboard`. Labs uses
  `com.rea.heliboard.labs`. Both can coexist with upstream HeliBoard.
- Added Midnight, Nord, Gruvbox, Solarized Dark, Terminal Green and Sunset
  colour schemes.
- Added iOS 27 Dark with Inter lettering, custom icons, rounded keys,
  translucent surfaces, compact dividers and a neutral press highlight.
  Extended the panel through the navigation bar area.
- Sized preview bubbles from the pressed key. Refined modifier visibility,
  popup backgrounds, key opacity and spacebar styling. Fixed a crash
  while drawing rounded shading.

### First Labs experiments

- **Predicted key boost** enlarges the effective target of a predicted
  letter for taps. Counters compare boosted and unboosted taps and quick
  deletes. Drags and gestures keep the original detection path.
- **Prediction shadow mode** imports a private model and compares first
  choices against HeliBoard after one and two letters. Separate results
  cover all evaluated words and fully typed words. Capitalised context
  words are retained for lookup.
- **Model suggestion order** adds Off, On and a per-field A/B test.
  Ranking leaves a pending autocorrection alone.
- **Space-bar trackpad** starts after a stationary 350 ms hold. Labels
  disappear while you drag to move the cursor. Release ends the gesture
  without inserting a space.
- **Touch offset** records the average distance from key centres and
  its spread across the letter grid. This first version only measured taps.
- **Autocorrect** counts corrections and reversals within three seconds,
  including model agreement, disagreement and missing predictions.
  A subsequent commit settles a pending event.

### Privacy and builds

- Disabled Android app backup and removed contacts access, the contacts
  setting and the gesture-trace export provider. Disabled active and
  background gesture collection and removed its settings prompts.
- Preserved upstream clipboard history, file storage and clipboard
  suggestions. These settings can retain copied content locally.
- Added merged-manifest checks for network and personal-data permissions
  and Android backup. Added signing, artifact verification, synthetic
  prediction tests and persisted aggregate Labs measurements.

[Original privacy and signing notes](https://github.com/madsykle/heli-board-rea/blob/701dd5c/PRIVACY.md)

## Upstream history

The [HeliBoard 4.2 source](https://github.com/madsykle/heli-board-rea/tree/v4.2)
is the starting point for REA. Earlier upstream release notes are preserved
in the [Android changelog archive](fastlane/metadata/android/en-US/changelogs/).
