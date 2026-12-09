package com.lordoftheepgs.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.GlassPanel
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.model.SeekSteps

/** Small "Sleep timer 12:03" glass pill for a corner of the player. */
@Composable
fun SleepTimerBadge(remainingMs: Long, modifier: Modifier = Modifier) {
    Text(
        "Sleep timer ${SeekSteps.clock(remainingMs)}",
        style = LotType.Label,
        color = LotSurface.TextPrimary,
        modifier = modifier
            .background(LotSurface.Glass, LotShape.Pill)
            .padding(horizontal = LotSpace.l, vertical = LotSpace.s),
    )
}

/** Shown in the last minute of the timer. OK on the button extends it (the caller calls SleepTimer.extend). */
@Composable
fun SleepWarning(onStillWatching: () -> Unit, modifier: Modifier = Modifier) {
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
    GlassPanel(modifier) {
        Text("Sleep timer ending in under a minute", style = LotType.Headline, color = LotSurface.TextPrimary)
        LotButton("Still watching", onStillWatching, Modifier.focusRequester(requester), primary = true)
    }
}
