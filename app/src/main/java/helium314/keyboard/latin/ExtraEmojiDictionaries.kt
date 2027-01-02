// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.dictionary.DictionaryFactory
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.DictionaryInfoUtils
import java.util.Locale

/** Each search surface owns its secondary dictionaries. Keep the normal primary results first. */
class ExtraEmojiDictionaries {
    private var locales = emptyList<Locale>()
    private var dictionaries = emptyList<SingleDictionaryFacilitator>()

    @Synchronized fun prepare(context: Context, enabled: Boolean): Boolean {
        val settings = Settings.getValues()
        val next = if (BuildConfig.BUILD_TYPE == "labs" && enabled && !settings.mIncognitoModeEnabled)
            settings.mSecondaryLocales.distinct() - RichInputMethodManager.getInstance().currentSubtypeLocale
        else emptyList()
        if (next != locales) {
            close()
            locales = next
            dictionaries = next.mapNotNull { locale ->
                DictionaryInfoUtils.getCachedDictForLocaleAndType(locale, Dictionary.TYPE_EMOJI, context)
                    ?.let { DictionaryFactory.getDictionary(it, locale) }?.let { SingleDictionaryFacilitator(it) }
            }
        }
        return dictionaries.isNotEmpty()
    }

    @Synchronized fun close() {
        dictionaries.forEach { it.closeDictionaries() }
        dictionaries = emptyList()
        locales = emptyList()
    }

    @Synchronized fun combine(primary: Collection<SuggestedWordInfo>, query: List<String>): Collection<SuggestedWordInfo> {
        if (dictionaries.isEmpty() || query.all { it.isBlank() } || Settings.getValues().mIncognitoModeEnabled)
            return primary
        val secondary = dictionaries.flatMap { it.getSuggestions(query) }.filter { it.isEmoji }
        val merged = supplement(primary, secondary, SuggestedWords.MAX_SUGGESTIONS) { it.mWord }
        Port.EMOJI.add(0)
        Port.EMOJI.add(1, merged.size - primary.size)
        return merged
    }
}

internal inline fun <T> supplement(primary: Collection<T>, others: List<T>, limit: Int,
                                   label: (T) -> String): List<T> {
    val merged = ArrayList(primary)
    for (entry in others) {
        if (merged.size >= limit) break
        if (merged.none { label(it) == label(entry) }) merged.add(entry)
    }
    return merged
}
