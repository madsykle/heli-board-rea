// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.View
import android.view.Window
import androidx.annotation.RequiresApi

/** Main-thread observer for one eligible field. No frame objects leave the callback. */
@RequiresApi(24)
internal class PreviewWindowFrames(
    private val window: Window, private val trial: PreviewTrial, private val active: () -> Boolean,
) :
    View.OnAttachStateChangeListener, DisplayManager.DisplayListener, AutoCloseable {
    private val decor = window.decorView
    private val displays = decor.context.getSystemService(DisplayManager::class.java)
    private val token = trial.generation
    private var hz = 0f
    private var listener: Window.OnFrameMetricsAvailableListener? = null

    init {
        decor.addOnAttachStateChangeListener(this)
        if (decor.isAttachedToWindow) onViewAttachedToWindow(decor)
    }

    override fun onViewAttachedToWindow(view: View) {
        if (listener != null || !view.isHardwareAccelerated || token != trial.generation) return
        val handler = Handler(Looper.getMainLooper())
        hz = view.display?.refreshRate ?: 0f
        val surface = trial.beginWindow()
        val observer = Window.OnFrameMetricsAvailableListener { _, metrics, dropped ->
            if (listener != null && token == trial.generation && decor.isShown && active()) {
                trial.windowFrame(surface, metrics.getMetric(FrameMetrics.TOTAL_DURATION),
                    metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 0L, hz, dropped)
            }
        }
        try {
            window.addOnFrameMetricsAvailableListener(observer, handler)
        } catch (_: IllegalStateException) {
            // Some IME windows have no hardware renderer during a surface change.
            return
        }
        listener = observer
        displays?.registerDisplayListener(this, handler)
    }

    override fun onDisplayChanged(id: Int) {
        if (listener != null && decor.display?.displayId == id) hz = decor.display?.refreshRate ?: 0f
    }

    override fun onDisplayRemoved(id: Int) {
        if (decor.display == null || decor.display?.displayId == id) hz = 0f
    }

    override fun onDisplayAdded(id: Int) = Unit

    override fun onViewDetachedFromWindow(view: View) {
        val observer = listener ?: return
        listener = null
        displays?.unregisterDisplayListener(this)
        try {
            window.removeOnFrameMetricsAvailableListener(observer)
        } catch (_: IllegalArgumentException) {
            // The detached renderer may already have discarded its observers.
        } catch (_: IllegalStateException) {
            // The window no longer owns a hardware renderer.
        }
    }

    override fun close() {
        decor.removeOnAttachStateChangeListener(this)
        onViewDetachedFromWindow(decor)
    }
}
