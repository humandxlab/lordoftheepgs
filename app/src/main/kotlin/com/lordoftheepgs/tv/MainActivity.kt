package com.lordoftheepgs.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LotEpgTheme
import com.lordoftheepgs.core.model.TimeLabels
import com.lordoftheepgs.core.model.TuneArbiter
import com.lordoftheepgs.core.testing.Fixtures
import com.lordoftheepgs.feature.guide.GuideScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LotEpgTheme { FixtureGuide() }
        }
    }
}

/**
 * M0 shell: the TV Guide on the synthetic fixture lineup and clock.
 * Select tunes through the [TuneArbiter]; real playback (Media3) arrives in M2.
 */
@Composable
private fun FixtureGuide() {
    val arbiter = remember { TuneArbiter(Fixtures.harbourNews.id) }
    var playing by remember { mutableStateOf(arbiter.playing) }
    val schedules = remember { Fixtures.schedules() }
    val zone = Fixtures.toronto
    val now = Fixtures.now
    val playingName = Fixtures.lineup.firstOrNull { it.id == playing }?.let { "${it.displayNumber} ${it.name}" }.orEmpty()

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 48.dp, vertical = 27.dp), // Android TV overscan-safe margins
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "TV Guide",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Live: $playingName · ${TimeLabels.clock(now, zone)}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        GuideScreen(
            channels = Fixtures.lineup,
            schedules = schedules,
            now = now,
            zone = zone,
            playing = playing,
            onSelect = { channelId, _ ->
                val token = arbiter.request(channelId)
                // Fixture player: fails for the test channel, succeeds otherwise.
                arbiter.onResult(token, channelId, success = channelId !in Fixtures.failingChannels)
                playing = arbiter.playing
            },
        )
    }
}
