// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

internal fun supportsEmojiNavigation(count: Int, hasSearch: Boolean, hasSpace: Boolean,
                                     alphaRight: Int, deleteLeft: Int, minimumWidth: Int) =
    count == 4 && hasSearch && hasSpace && alphaRight > 0 &&
        deleteLeft - alphaRight >= minimumWidth && minimumWidth > 0

object LabsEmojiNavigation : EmojiPanelExperiment(
    "labs_emoji_navigation", "labs_emoji_navigation_compare", "emoji_navigation_"
) {
    fun search() = searchStarted()
}
