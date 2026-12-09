package com.lordoftheepgs.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.designsystem.Purple
import java.util.Locale

/** Audio and subtitle tracks of the current stream. Subtitles have an "Off" row. */
@Composable
fun TrackPicker(player: Player, modifier: Modifier = Modifier) {
    var tracks by remember(player) { mutableStateOf(player.currentTracks) }
    var params by remember(player) { mutableStateOf(player.trackSelectionParameters) }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onTracksChanged(t: Tracks) { tracks = t }
            override fun onTrackSelectionParametersChanged(p: androidx.media3.common.TrackSelectionParameters) { params = p }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }

    val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    val text = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    val textOff = C.TRACK_TYPE_TEXT in params.disabledTrackTypes || text.none { g -> (0 until g.length).any { g.isTrackSelected(it) } }

    Column(
        modifier.verticalScroll(rememberScrollState()).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(LotSpace.s),
    ) {
        Heading("Audio")
        if (audio.isEmpty()) Muted("No audio tracks")
        audio.forEachIndexed { gi, g ->
            for (ti in 0 until g.length) {
                if (!g.isTrackSupported(ti)) continue
                PickerRow(label(g.getTrackFormat(ti), "Audio ${gi + 1}"), g.isTrackSelected(ti)) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, ti))
                        .build()
                }
            }
        }
        Heading("Subtitles")
        PickerRow("Off", textOff) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }
        text.forEachIndexed { gi, g ->
            for (ti in 0 until g.length) {
                if (!g.isTrackSupported(ti)) continue
                PickerRow(label(g.getTrackFormat(ti), "Subtitles ${gi + 1}"), !textOff && g.isTrackSelected(ti)) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, ti))
                        .build()
                }
            }
        }
    }
}

private fun label(f: androidx.media3.common.Format, fallback: String): String {
    val lang = f.language?.takeIf { it != "und" }?.let { Locale.forLanguageTag(it).displayLanguage.takeIf { n -> n.isNotBlank() } }
    val parts = listOfNotNull(
        f.label ?: lang,
        if (f.channelCount > 0) "${f.channelCount} ch" else null,
    )
    return parts.joinToString(", ").ifBlank { fallback }
}

@Composable
private fun Heading(text: String) {
    Text(text, color = LotSurface.TextPrimary, style = LotType.Headline, modifier = Modifier.padding(top = LotSpace.s, start = LotSpace.s))
}

@Composable
private fun Muted(text: String) {
    Text(text, color = LotSurface.TextSecondary, style = LotType.Body, modifier = Modifier.padding(start = LotSpace.s))
}

@Composable
private fun PickerRow(text: String, selected: Boolean, onClick: () -> Unit) {
    LotRow(onClick = onClick, selected = selected) {
        Text(text, style = LotType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        // A check mark as well as the tint, so selection never relies on colour alone.
        if (selected) Text("\u2713", style = LotType.BodyStrong, color = Purple.CatchUp)
    }
}
