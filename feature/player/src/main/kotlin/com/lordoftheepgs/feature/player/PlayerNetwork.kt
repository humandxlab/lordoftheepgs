package com.lordoftheepgs.feature.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/** Network settings shared by every player: the app's User-Agent, and redirects between http and https. */
object PlayerNetwork {
    /** Set once at start-up to "MatriArchTV/<versionName>". */
    @Volatile var userAgent: String = "MatriArchTV"

    @OptIn(UnstableApi::class)
    fun mediaSourceFactory(context: Context): DefaultMediaSourceFactory {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setAllowCrossProtocolRedirects(true)
        return DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http))
    }
}
