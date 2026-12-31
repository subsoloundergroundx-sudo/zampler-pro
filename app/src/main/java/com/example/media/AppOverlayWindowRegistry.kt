package com.example.media

import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Zero-reflection, thread-safe registry of live in-app Compose `Dialog` windows
 * (plugin editors, settings, popups) so `PixelCopy` recording mode can safely
 * composite them via SurfaceFlinger without touching View trees off the UI thread.
 */
object AppOverlayWindowRegistry {

    class OverlayEntry(
        val windowRef: WeakReference<Window>,
        @Volatile var screenX: Int = 0,
        @Volatile var screenY: Int = 0,
        @Volatile var width: Int = 0,
        @Volatile var height: Int = 0
    )

    private val entries = CopyOnWriteArrayList<OverlayEntry>()

    fun register(window: Window, screenX: Int = 0, screenY: Int = 0, width: Int = 0, height: Int = 0): OverlayEntry {
        cleanupDead()
        val existing = entries.firstOrNull { it.windowRef.get() === window }
        if (existing != null) {
            existing.screenX = screenX
            existing.screenY = screenY
            existing.width = width
            existing.height = height
            return existing
        }
        val entry = OverlayEntry(WeakReference(window), screenX, screenY, width, height)
        entries.add(entry)
        return entry
    }

    fun updateBounds(window: Window, screenX: Int, screenY: Int, width: Int, height: Int) {
        entries.firstOrNull { it.windowRef.get() === window }?.let { entry ->
            entry.screenX = screenX
            entry.screenY = screenY
            entry.width = width
            entry.height = height
        }
    }

    fun unregister(window: Window) {
        entries.removeAll { entry ->
            val w = entry.windowRef.get()
            w == null || w === window
        }
    }

    fun snapshotActive(): List<Window> {
        cleanupDead()
        return entries.mapNotNull { it.windowRef.get() }
    }

    fun snapshotEntries(): List<OverlayEntry> {
        cleanupDead()
        return entries.toList()
    }

    private fun cleanupDead() {
        entries.removeAll { it.windowRef.get() == null }
    }
}

/**
 * Register the enclosing Compose `Dialog`'s native Android [Window] with [AppOverlayWindowRegistry]
 * for crash-free `PixelCopy` overlay capture. Safe no-op outside a `Dialog`.
 */
@Composable
fun RegisterOverlayWindow() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = findDialogWindow(view)
        val root = view.rootView
        val loc = IntArray(2)
        var layoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null
        if (window != null && root != null) {
            fun syncBounds() {
                root.getLocationOnScreen(loc)
                AppOverlayWindowRegistry.updateBounds(window, loc[0], loc[1], root.width, root.height)
            }
            root.getLocationOnScreen(loc)
            AppOverlayWindowRegistry.register(window, loc[0], loc[1], root.width, root.height)
            val vto = root.viewTreeObserver
            if (vto.isAlive) {
                val listener = ViewTreeObserver.OnGlobalLayoutListener { syncBounds() }
                vto.addOnGlobalLayoutListener(listener)
                layoutListener = listener
            }
        }
        onDispose {
            if (layoutListener != null && root != null) {
                val vto = root.viewTreeObserver
                if (vto.isAlive) {
                    vto.removeOnGlobalLayoutListener(layoutListener)
                }
            }
            if (window != null) {
                AppOverlayWindowRegistry.unregister(window)
            }
        }
    }
}

private fun findDialogWindow(view: View): Window? {
    var parent = view.parent
    var guard = 0
    while (parent != null && guard++ < 12) {
        if (parent is DialogWindowProvider) {
            return parent.window
        }
        parent = parent.parent
    }
    return null
}
