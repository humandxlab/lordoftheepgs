package com.lordoftheepgs.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

/** Welcome screen shown before any playlist exists. */
@Composable
fun FirstRunScreen(
    onAddPlaylist: () -> Unit,
    onSample: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    Column(
        modifier.fillMaxSize().padding(64.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Welcome", fontSize = 44.sp, fontWeight = FontWeight.Bold)
        Text(
            "Add your playlist to get a TV Guide for your channels.",
            fontSize = 22.sp,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OnbButton("Add playlist", onAddPlaylist, primary = true, modifier = Modifier.width(380.dp).focusRequester(focus))
        OnbButton("Look around with sample channels", onSample, modifier = Modifier.width(380.dp))
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}
