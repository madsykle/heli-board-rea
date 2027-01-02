// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import helium314.keyboard.latin.settings.Settings

internal fun emojiRailOffset(left: Int, width: Int, viewport: Int, content: Int): Int? {
    if (width <= 0 || viewport <= 0 || content <= 0) return null
    return (left + (width - viewport) / 2).coerceIn(0, (content - viewport).coerceAtLeast(0))
}

internal fun supportsEmojiNavigation(count: Int, hasSearch: Boolean, hasSpace: Boolean,
                                     alphaRight: Int, deleteLeft: Int, minimumWidth: Int) =
    count == 4 && hasSearch && hasSpace && alphaRight > 0 &&
        deleteLeft - alphaRight >= minimumWidth && minimumWidth > 0

object LabsEmojiNavigation : EmojiPanelExperiment(
    "labs_emoji_navigation", "labs_emoji_navigation_compare", "emoji_navigation_"
) {
    fun search() = searchStarted()
}

enum class EmojiEntrance { INSTANT, FADE, KEEP }

object LabsEmojiReveal : EmojiPanelExperiment(
    "labs_emoji_reveal", "labs_emoji_reveal_compare", "emoji_reveal_"
) {
    fun entrance(context: Context): EmojiEntrance {
        if (!available(context) || !Settings.getValues().mColors.refinedDark) return EmojiEntrance.INSTANT
        return reveal(Build.VERSION.SDK_INT >= 26 && ValueAnimator.areAnimatorsEnabled())
    }

    fun search() = searchStarted()
}
