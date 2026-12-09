package com.lordoftheepgs.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotFocus
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType

/** Welcome screen shown before any playlist exists. Applies the safe area itself. */
@Composable
fun FirstRunScreen(
    onAddPlaylist: () -> Unit,
    onSample: () -> Unit,
    modifier: Modifier = Modifier,
    /** Shows "Set up from your phone" when given. */
    onPhoneSetup: (() -> Unit)? = null,
    /** Shows "Watch free channels" in place of the sample channels when given. */
    onFreeChannels: (() -> Unit)? = null,
) {
    val focus = remember { FocusRequester() }
    Box(
        modifier.fillMaxSize().background(
            Brush.radialGradient(
                colors = listOf(LotFocus.Glow.copy(alpha = 0.35f), Color.Transparent),
                radius = 900f,
            ),
        ),
    ) {
        Column(
            Modifier.fillMaxSize().padding(LotSpace.Safe),
            verticalArrangement = Arrangement.spacedBy(LotSpace.m, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(com.lordoftheepgs.core.designsystem.R.drawable.lot_logo),
                contentDescription = null,
                modifier = Modifier.size(96.dp),
            )
            Text("MatriArch TV", style = LotType.Headline, color = LotFocus.Border)
            Text("Welcome", style = LotType.Display, color = LotSurface.TextPrimary)
            Text(
                "Add your playlist, or start with free news, movie and music channels.",
                style = LotType.Body,
                color = LotSurface.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Column(
                Modifier.padding(top = LotSpace.xl),
                verticalArrangement = Arrangement.spacedBy(LotSpace.m),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LotButton("Add playlist", onAddPlaylist, Modifier.width(420.dp).focusRequester(focus), primary = true)
                if (onPhoneSetup != null) LotButton("Set up from your phone", onPhoneSetup, Modifier.width(420.dp))
                if (onFreeChannels != null) {
                    LotButton("Watch free channels", onFreeChannels, Modifier.width(420.dp))
                } else {
                    LotButton("Look around with sample channels", onSample, Modifier.width(420.dp))
                }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}
