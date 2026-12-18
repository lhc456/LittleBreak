package org.littlebreak.app

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** One non-focusable window per break. The service owns the deadline and all actions. */
internal class BreakOverlay(context: Context) : SavedStateRegistryOwner {
    private val registry = SavedStateRegistryController.create(this)
    override val savedStateRegistry get() = registry.savedStateRegistry
    override val lifecycle = LifecycleRegistry(this)
    private val host = if (Build.VERSION.SDK_INT >= 30) {
        context.createDisplayContext(context.getSystemService(android.hardware.display.DisplayManager::class.java)
            .getDisplay(android.view.Display.DEFAULT_DISPLAY))
            .createWindowContext(LayoutParams.TYPE_APPLICATION_OVERLAY, null)
    } else context
    private val windows = host.getSystemService(WindowManager::class.java)
    private val view = ComposeView(host)

    fun show(options: Options, acknowledge: () -> Unit, mute: (() -> Unit)?,
             snooze: Int = 0, later: () -> Unit = {}, task: TaskAlert? = null) {
        registry.performRestore(null)
        lifecycle.currentState = Lifecycle.State.RESUMED
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        view.setContent {
            val visible = remember { MutableTransitionState(true) }
            BannerCard(visible, options, acknowledge, mute, snooze, later, task)
        }
        val params = LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
            LayoutParams.TYPE_APPLICATION_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            title = task?.kind?.label ?: "歇会儿 · 用屏提醒"
        }
        windows.addView(view, params)
    }

    fun close() {
        if (view.parent != null) {
            try { windows.removeViewImmediate(view) }
            catch (_: IllegalArgumentException) { /* Window already removed by Android. */ }
        }
        view.disposeComposition()
        lifecycle.currentState = Lifecycle.State.DESTROYED
    }
}
