package com.lordoftheepgs.feature.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational

/** Picture-in-picture. Devices without the feature (Fire TV, many TVs) report unsupported. */
object PipHelper {
    fun supported(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    /** Enters picture-in-picture at [aspect] (clamped to what the system allows). False when not possible. */
    fun enter(activity: Activity, aspect: Rational = Rational(16, 9)): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !supported(activity)) return false
        val ratio = clamp(aspect)
        return try {
            val params = PictureInPictureParams.Builder().setAspectRatio(ratio).build()
            activity.enterPictureInPictureMode(params)
        } catch (_: IllegalStateException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun clamp(a: Rational): Rational {
        val v = a.toDouble()
        return when {
            a.denominator == 0 || v.isNaN() -> Rational(16, 9)
            v > 2.39 -> Rational(239, 100)
            v < 1 / 2.39 -> Rational(100, 239)
            else -> a
        }
    }
}
