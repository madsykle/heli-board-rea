// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.internal

import android.view.View
import helium314.keyboard.keyboard.Key
import helium314.keyboard.latin.LabsRelease
import java.util.ArrayDeque

/** Keep attached views for the next press, but never reuse a removed child. */
internal inline fun <V : Any> clearPreviewViews(
    showing: MutableMap<*, V>, pool: ArrayDeque<V>, detached: Boolean, reset: (V) -> Unit,
) {
    for (view in showing.values) {
        reset(view)
        if (!detached) pool.add(view)
    }
    showing.clear()
    if (detached) pool.clear()
}

/** The press manager has already restored the key face. Only one outgoing balloon can exist. */
internal class PreviewRelease(private val pool: ArrayDeque<KeyPreviewView>) : Runnable {
    private var outgoing: KeyPreviewView? = null
    private var generation = 0L

    fun start(view: KeyPreviewView): Boolean {
        if (!view.isShown || !view.isLaidOut || view.isLayoutRequested) return false
        val token = LabsRelease.start(this)
        if (token == 0L) return false
        generation = token
        outgoing = view
        val animator = view.animate()
        animator.cancel()
        // Continue from the current entrance scale, including on very short taps.
        animator.alpha(0f).scaleX(view.scaleX * 0.97f).scaleY(view.scaleY * 0.97f)
            .setDuration(60L).withEndAction { finish(token, true) }.start()
        return true
    }

    override fun run() = cancel()

    fun cancel() = finish(generation, false)

    fun clear(showing: MutableMap<Key, KeyPreviewView>, detached: Boolean) {
        // A cancelled release returns its view to the pool. Drain that pool last.
        cancel()
        clearPreviewViews(showing, pool, detached) { view ->
            view.finishFirstDraw(false)
            view.tag = null
            resetView(view, cancelAnimation = true)
        }
    }

    private fun finish(token: Long, completed: Boolean) {
        if (generation != token) return
        val view = outgoing ?: return
        outgoing = null
        generation = 0L
        LabsRelease.finish(token, completed)
        resetView(view, cancelAnimation = !completed)
        pool.add(view)
    }

    private fun resetView(view: KeyPreviewView, cancelAnimation: Boolean) {
        if (cancelAnimation) view.animate().cancel()
        view.visibility = View.INVISIBLE
        view.alpha = 1f
        view.scaleX = 1f
        view.scaleY = 1f
        view.markReused()
    }
}
