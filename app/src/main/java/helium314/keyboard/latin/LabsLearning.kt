// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import android.util.AtomicFile
import android.view.inputmethod.EditorInfo
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.util.Locale
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Opt-in local learning. The file is deliberately separate from the import/export model. */
object LabsLearning {
    const val PREF = "labs_learn_while_typing"
    internal val results = MutableStateFlow(LearningStats())
    private val worker by lazy { ScheduledThreadPoolExecutor(1).apply { removeOnCancelPolicy = true } }
    private var started = false
    private lateinit var file: AtomicFile
    private var memory = AdaptiveVocabulary()
    @Volatile private var index: LearningIndex? = null
    @Volatile private var active = false
    @Volatile private var generation = 0
    @Volatile private var previous: String? = null
    private var pending: java.util.concurrent.ScheduledFuture<*>? = null
    private var savePending = false
    private var failedRead = false
    private var first: String? = null
    private var second: String? = null

    // UI thread. All file and vocabulary access is serialized on the worker.
    internal fun load(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs" || started) return
        started = true
        val app = context.applicationContext
        worker.execute {
            file = AtomicFile(File(app.noBackupFilesDir, "rea_learning_v1"))
            try {
                memory = DataInputStream(file.openRead().buffered()).use { AdaptiveVocabulary.read(it) }
            } catch (_: FileNotFoundException) {
                // First use.
            } catch (_: Exception) {
                failedRead = true
            }
            publish()
        }
    }

    internal fun field(context: Context, settings: SettingsValues, editor: EditorInfo, enabled: Boolean) {
        endField()
        if (BuildConfig.BUILD_TYPE != "labs" || !enabled || !context.prefs().getBoolean(PREF, false)) return
        if (!learningField(editor.inputType, editor.imeOptions, settings.mUsePersonalizedDicts,
                settings.mIncognitoModeEnabled) || !allowed(settings)) return
        load(context)
        active = true
    }

    private fun allowed(settings: SettingsValues): Boolean {
        val a = settings.mInputAttributes
        return settings.mUsePersonalizedDicts && !settings.mIncognitoModeEnabled &&
            !a.mNoLearning && !a.mIsPasswordField && !a.mApplicationSpecifiedCompletionOn &&
            settings.needsToLookupSuggestions()
    }

    fun endField() {
        active = false
        previous = null
        first = null
        second = null
        pending = null
    }

    internal fun interrupt() {
        previous = null
        first = null
        second = null
        pending?.cancel(false)
        pending = null
    }

    internal fun disable() {
        generation++
        interrupt()
        endField()
    }

    internal fun capture(prefix: Int, words: SuggestedWords) {
        if (!active) return
        val original = words.shadowSuggestions
        val top = if (original.mWillAutoCorrect) null else (1 until original.size())
            .firstOrNull { LabsSuggestionOrder.isRealSuggestion(original.getInfo(it)) }
            ?.let { original.getWord(it).lowercase(Locale.ROOT) }
        if (prefix == 1) first = top else second = top
    }

    /** Suggestion worker only. A/B keeps both original arms intact. */
    internal fun predict(settings: SettingsValues, mode: String, prefix: String): String? {
        if (!applyLearning(active, mode) || !allowed(settings)) return null
        return index?.predict(previous, prefix.lowercase(Locale.ROOT))
    }

    internal fun commit(settings: SettingsValues, typed: String, committed: String, type: Int,
                        separator: String?, valid: Boolean, context: List<String>) {
        if (!active) return
        if (!allowed(settings)) return endField()
        val word = if (valid) learningWord(typed, committed, type, separator) else null
        val before = previous
        val one = first
        val two = second
        first = null
        second = null
        previous = if (separator == " ") word else null
        pending = null
        if (word == null) return
        val version = generation
        // Delay the latest commit so an immediate delete never teaches the abandoned word.
        pending = worker.schedule({
            if (version == generation && !failedRead) {
                val snapshot = index
                // Evaluate before updating. Compare the imported model with HeliBoard fallback
                // against the same order plus learned completions, on fully typed words only.
                for (length in 1..2) {
                    if (word.length <= length) continue
                    val fallback = (if (length == 1) one else two) ?: continue
                    val prefix = word.take(length)
                    val base = LabsShadowEval.predictForOrdering(prefix, context)
                        ?.takeUnless { it == prefix } ?: fallback
                    memory.score(word, base, snapshot?.predict(before, prefix))
                }
                memory.learn(before, word)
                publish()
                if (!savePending) {
                    savePending = true
                    worker.schedule({ savePending = false; save() }, 5, TimeUnit.SECONDS)
                }
            }
        }, 1500, TimeUnit.MILLISECONDS)
    }

    fun forget(word: String) {
        if (BuildConfig.BUILD_TYPE != "labs" || !active) return
        generation++
        interrupt()
        worker.execute {
            if (!failedRead && memory.stats.vocabulary > 0) {
                memory.forget(word.lowercase(Locale.ROOT))
                publish()
                save()
            }
        }
    }

    internal fun clear(context: Context) {
        if (BuildConfig.BUILD_TYPE != "labs") return
        load(context)
        disable()
        index = null
        worker.execute {
            memory = AdaptiveVocabulary()
            failedRead = !deleteFile()
            publish()
        }
    }

    private fun publish() {
        index = if (failedRead) null else memory.index()
        results.value = memory.stats.copy(error = failedRead)
    }

    private fun deleteFile(): Boolean {
        file.delete()
        return listOf("", ".bak", ".new").none { File(file.baseFile.path + it).exists() }
    }

    private fun save() {
        if (failedRead) return
        if (memory.stats.vocabulary == 0) {
            if (!deleteFile()) results.value = memory.stats.copy(error = true)
            return
        }
        try {
            val stream = file.startWrite()
            try {
                val out = DataOutputStream(stream.buffered())
                memory.write(out)
                out.flush()
                file.finishWrite(stream)
                results.value = memory.stats
            } catch (e: Exception) {
                file.failWrite(stream)
                throw e
            }
        } catch (_: Exception) {
            results.value = memory.stats.copy(error = true)
        }
    }
}
