package com.lordoftheepgs.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.model.SeekSteps

/** Small "Sleep timer 12:03" badge for a corner of the player. */
@Composable
fun SleepTimerBadge(remainingMs: Long, modifier: Modifier = Modifier) {
    val colors = LocalGuideColors.current
    Text(
        "Sleep timer ${SeekSteps.clock(remainingMs)}",
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 14.sp,
        modifier = modifier
            .background(colors.cell, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Shown in the last minute of the timer. OK on the button extends it (the caller calls SleepTimer.extend). */
@Composable
fun SleepWarning(onStillWatching: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalGuideColors.current
    val requester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { requester.requestFocus() }
    Column(
        modifier = modifier
            .background(colors.cell, RoundedCornerShape(12.dp))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Sleep timer ending in under a minute",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "Still watching",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 18.sp,
            modifier = Modifier
                .focusRequester(requester)
                .onFocusChanged { focused = it.isFocused }
                .background(if (focused) colors.focusedCell else colors.cell, RoundedCornerShape(8.dp))
                .border(2.dp, if (focused) colors.focusRing else colors.gapOutline, RoundedCornerShape(8.dp))
                .clickable(onClick = onStillWatching)
                .focusable()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }
}
