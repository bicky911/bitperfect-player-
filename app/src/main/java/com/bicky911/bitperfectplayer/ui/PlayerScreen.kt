package com.bicky911.bitperfectplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bicky911.bitperfectplayer.R
import com.bicky911.bitperfectplayer.library.ScannedTrack
import com.bicky911.bitperfectplayer.player.DacPlaybackEngine
import java.util.Locale

/**
 * Now-playing surface. The honest indicator lives here: "Bit-perfect —
 * verified on the USB stream" is the library's own live verdict from its
 * payload audit, clock check and loss counters — never a badge this app
 * paints itself. Every other state names what stands in the way, and every
 * failure reason is the engine's verbatim text.
 */
@Composable
fun PlayerScreen(engine: DacPlaybackEngine) {
    val state by engine.state.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.player_header),
            style = MaterialTheme.typography.headlineSmall,
        )
        when (state.phase) {
            DacPlaybackEngine.Phase.IDLE -> {
                Text(
                    text = stringResource(R.string.player_idle_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.notice?.let { notice ->
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            DacPlaybackEngine.Phase.PREPARING -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = stringResource(R.string.player_opening) +
                        (state.dacName?.let { " — $it" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                )
                state.notice?.let { notice ->
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            DacPlaybackEngine.Phase.FAILED -> {
                Text(
                    text = state.failure ?: stringResource(R.string.player_failed_unknown),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                state.notice?.let { notice ->
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            else -> NowPlaying(state, engine)
        }
    }
}

@Composable
private fun NowPlaying(state: DacPlaybackEngine.State, engine: DacPlaybackEngine) {
    val track = state.track ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val who = listOfNotNull(
                track.artist.takeIf { it.isNotBlank() },
                track.album.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (who.isNotEmpty()) {
                Text(
                    text = who,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = fileFormatLine(track),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.wireFormatLine?.let { wire ->
                Text(
                    text = wire,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // The honest indicator: the engine carries the library's live verdict.
        state.bitPerfectLine?.let { line ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.bitPerfectVerified == true) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (state.durationMs > 0) {
            Text(
                text = "${formatTime(state.positionMs)} / ${formatTime(state.durationMs)}",
                style = MaterialTheme.typography.labelMedium,
            )
            var dragPosition by remember(track.id) { mutableStateOf<Float?>(null) }
            val shown = dragPosition
                ?: (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
            Slider(
                value = shown,
                onValueChange = { dragPosition = it },
                onValueChangeFinished = {
                    dragPosition?.let { fraction ->
                        engine.seekTo((fraction * state.durationMs).toLong())
                    }
                    dragPosition = null
                },
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { engine.togglePause() },
                enabled = state.phase == DacPlaybackEngine.Phase.PLAYING ||
                    state.phase == DacPlaybackEngine.Phase.PAUSED,
            ) {
                Text(
                    text = stringResource(
                        if (state.phase == DacPlaybackEngine.Phase.PAUSED) {
                            R.string.player_resume
                        } else {
                            R.string.player_pause
                        },
                    ),
                )
            }
            OutlinedButton(onClick = { engine.stop() }) {
                Text(text = stringResource(R.string.player_stop))
            }
        }

        if (state.phase == DacPlaybackEngine.Phase.ENDED) {
            Text(
                text = stringResource(R.string.player_ended),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        state.statsLine?.let { stats ->
            Text(
                text = stats,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        state.notice?.let { notice ->
            Text(
                text = notice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val volume = state.volume
        if (volume != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.player_volume) +
                        (volume.dbText?.let { " — $it" } ?: ""),
                    style = MaterialTheme.typography.labelMedium,
                )
                Slider(
                    value = volume.fraction.toFloat().coerceIn(0f, 1f),
                    onValueChange = { engine.setVolumeFraction(it.toDouble()) },
                )
                if (volume.hasMute) {
                    OutlinedButton(onClick = { engine.toggleMute() }) {
                        Text(
                            text = stringResource(
                                if (volume.muted) R.string.player_unmute else R.string.player_mute,
                            ),
                        )
                    }
                }
            }
        } else if (state.phase == DacPlaybackEngine.Phase.PLAYING ||
            state.phase == DacPlaybackEngine.Phase.PAUSED
        ) {
            Text(
                text = stringResource(R.string.player_volume_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun fileFormatLine(track: ScannedTrack): String {
    val kHz = if (track.sampleRateHz % 1000 == 0) {
        (track.sampleRateHz / 1000).toString()
    } else {
        "%.1f".format(Locale.US, track.sampleRateHz / 1000.0)
    }
    return "${track.container.name} · ${track.bitDepth}-bit / $kHz kHz · ${track.channels} ch"
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    return "%d:%02d".format(Locale.US, totalSeconds / 60, totalSeconds % 60)
}
