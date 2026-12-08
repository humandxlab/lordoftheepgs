package com.lordoftheepgs.feature.player

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Hands a stream to another app. The URL carries credentials: it goes only into the intent, never a log. */
object ExternalPlayer {
    const val MX_PLAYER = "com.mxtech.videoplayer.ad"
    const val MX_PLAYER_PRO = "com.mxtech.videoplayer.pro"
    const val VLC = "org.videolan.vlc"
    const val JUST_PLAYER = "com.brouken.player"

    private val known = listOf(
        MX_PLAYER to "MX Player",
        MX_PLAYER_PRO to "MX Player Pro",
        VLC to "VLC",
        JUST_PLAYER to "Just Player",
    )

    /** Opens [url] in [packageName], or lets the system choose when it is null. False when nothing could open it. */
    fun open(context: Context, url: String, title: String, packageName: String? = null): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(url), "video/*")
            putExtra("title", title)
            putExtra(Intent.EXTRA_TITLE, title)
            if (packageName != null) setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    /** Apps that can play a video link: (package, label), known players first. Needs the manifest <queries> entry. */
    fun installed(context: Context): List<Pair<String, String>> {
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("http://example.invalid/stream.m3u8"), "video/*")
        @Suppress("DEPRECATION")
        val found = pm.queryIntentActivities(probe, 0)
        val all = found.mapNotNull { ri ->
            val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
            pkg to (ri.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg)
        }.distinctBy { it.first }.filter { it.first != context.packageName }
        val order = known.map { it.first }
        return all.sortedWith(
            compareBy<Pair<String, String>> { order.indexOf(it.first).let { i -> if (i < 0) Int.MAX_VALUE else i } }
                .thenBy { it.second.lowercase() },
        )
    }
}
