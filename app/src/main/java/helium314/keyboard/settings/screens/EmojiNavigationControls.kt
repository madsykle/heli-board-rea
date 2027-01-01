// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import androidx.compose.runtime.Composable
import helium314.keyboard.latin.LabsEmojiNavigation
import helium314.keyboard.latin.LabsEmojiReveal
import helium314.keyboard.latin.R

@Composable
internal fun EmojiNavigationControls() {
    EmojiTrialControls(LabsEmojiNavigation, R.string.labs_navigation_title, R.string.labs_navigation_hint,
        R.string.labs_navigation_compare, R.string.labs_navigation_compare_hint,
        R.string.labs_navigation_changed, R.string.labs_navigation_reset)
    EmojiTrialControls(LabsEmojiReveal, R.string.labs_emoji_reveal, R.string.labs_emoji_reveal_hint,
        R.string.labs_emoji_reveal_compare, R.string.labs_emoji_reveal_compare_hint,
        R.string.labs_emoji_reveal_changed, R.string.labs_emoji_reveal_reset)
}
