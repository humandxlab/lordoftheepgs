package com.lordoftheepgs.feature.dvr

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lordoftheepgs.core.designsystem.GlassDialog
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.model.Airing
import com.lordoftheepgs.core.model.Channel
import com.lordoftheepgs.core.model.TimeLabels
import java.time.ZoneId

/** Asks how to record a programme: this one, or every airing of the title. */
@Composable
fun RecordDialog(
    airing: Airing,
    channel: Channel,
    onRecordOnce: () -> Unit,
    onRecordSeries: () -> Unit,
    onCancel: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val label = listOfNotNull(channel.displayNumber, channel.name).joinToString(" ")
    val whenText = "$label · ${TimeLabels.clock(airing.start, zone)} – ${TimeLabels.clock(airing.end, zone)}"
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        GlassDialog(title = airing.title, body = whenText) {
            LotButton("Record this programme", onRecordOnce, Modifier.fillMaxWidth().focusRequester(focus), primary = true)
            LotButton("Record series", onRecordSeries, Modifier.fillMaxWidth())
            LotButton("Cancel", onCancel, Modifier.fillMaxWidth())
        }
    }
}
