package com.lordoftheepgs.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.GlassPanel
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import kotlinx.coroutines.delay

/**
 * Frosted "Captions on / off" toast. Pass the latest toggle as [event] (a counter-tagged value so two
 * identical toggles still show): `CaptionsToastEvent(on, nonce)`; null shows nothing. It hides itself
 * after [visibleMs]. Place it in the player overlay layer, top-centre, over the video.
 */
data class CaptionsToastEvent(val on: Boolean, val nonce: Long)

@Composable
fun CaptionsToast(event: CaptionsToastEvent?, modifier: Modifier = Modifier, visibleMs: Long = 1_800) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(event) {
        if (event == null) return@LaunchedEffect
        shown = true
        delay(visibleMs)
        shown = false
    }
    Box(modifier.fillMaxSize().padding(top = LotSpace.xxxl), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(shown && event != null, enter = fadeIn(), exit = fadeOut()) {
            GlassPanel(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, padding = LotSpace.l) {
                Text(
                    if (event?.on == true) "Captions on" else "Captions off",
                    style = LotType.Headline,
                    color = LotSurface.TextPrimary,
                )
            }
        }
    }
}
