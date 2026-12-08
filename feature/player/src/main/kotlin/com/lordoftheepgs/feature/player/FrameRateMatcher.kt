package com.lordoftheepgs.feature.player

import android.app.Activity
import android.os.Build
import android.view.Display
import android.view.Surface
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.lordoftheepgs.core.model.DisplayModeInfo
import com.lordoftheepgs.core.model.FrameRates

/** Match frame rate: asks the display to run at the video's frame rate (or a multiple of it). */
object FrameRateMatcher {
    /** Pure choice, see [FrameRates.bestMode]. */
    fun bestMode(modes: List<DisplayModeInfo>, frameRate: Float, current: DisplayModeInfo? = null): DisplayModeInfo? =
        FrameRates.bestMode(modes, frameRate, current)

    /** True when a request was made. False when the frame rate is unknown or nothing fits. */
    @OptIn(UnstableApi::class)
    fun apply(activity: Activity, player: ExoPlayer): Boolean {
        val fps = player.videoFormat?.frameRate ?: return false
        if (fps == Format.NO_VALUE.toFloat() || fps <= 0f) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val surface = findSurface(activity.window.decorView)
            if (surface != null && surface.isValid) {
                surface.setFrameRate(fps, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
                return true
            }
        }
        return applyDisplayMode(activity, fps)
    }

    /** Back to the system's default mode. */
    fun reset(activity: Activity) {
        val lp = activity.window.attributes
        if (lp.preferredDisplayModeId != 0) {
            lp.preferredDisplayModeId = 0
            activity.window.attributes = lp
        }
    }

    private fun applyDisplayMode(activity: Activity, fps: Float): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        val display = displayOf(activity) ?: return false
        val cur = display.mode
        val modes = display.supportedModes.map {
            DisplayModeInfo(it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate)
        }
        val current = DisplayModeInfo(cur.modeId, cur.physicalWidth, cur.physicalHeight, cur.refreshRate)
        val best = FrameRates.bestMode(modes, fps, current) ?: return false
        val lp = activity.window.attributes
        lp.preferredDisplayModeId = best.id
        activity.window.attributes = lp
        return true
    }

    private fun displayOf(activity: Activity): Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay
        }

    @OptIn(UnstableApi::class)
    private fun findSurface(root: View): Surface? {
        if (root is PlayerView) return (root.videoSurfaceView as? SurfaceView)?.holder?.surface
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) findSurface(root.getChildAt(i))?.let { return it }
        }
        return null
    }
}
