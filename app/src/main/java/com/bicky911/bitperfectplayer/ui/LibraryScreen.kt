package com.bicky911.bitperfectplayer.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bicky911.bitperfectplayer.R
import com.bicky911.bitperfectplayer.library.LibraryScanner
import com.bicky911.bitperfectplayer.library.ScannedTrack
import java.util.Locale

/**
 * Phase 1 library screen: a MediaStore scan for FLAC/WAV/AIFF where every
 * sample-format fact is read from the file header itself. Tapping a track
 * hands it to the playback engine: WAV starts playing over the USB DAC;
 * other containers surface the honest "decoder milestone" note on the
 * player screen instead of a silent no-op.
 */
@Composable
fun LibraryScreen(onPlayTrack: (ScannedTrack) -> Unit) {
    val context = LocalContext.current
    val scanner = remember(context) { LibraryScanner(context.applicationContext) }

    var hasPermission by remember { mutableStateOf(hasAudioPermission(context)) }
    var scanCount by remember { mutableStateOf(0) }
    var result by remember { mutableStateOf<LibraryScanner.ScanResult?>(null) }
    var scanning by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        if (granted) scanCount++
    }

    LaunchedEffect(hasPermission, scanCount) {
        if (hasPermission) {
            scanning = true
            result = scanner.scan()
            scanning = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.library_header),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = stringResource(R.string.library_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when {
            !hasPermission -> PermissionCard { permissionLauncher.launch(audioPermission()) }

            scanning -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = stringResource(R.string.library_scanning),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            else -> {
                val scan = result
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = scanSummary(scan),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { scanCount++ }) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.rescan),
                        )
                    }
                }
                if (scan != null && scan.skippedTotal > 0) {
                    Text(
                        text = stringResource(R.string.library_skipped_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(R.string.library_play_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val tracks = scan?.tracks.orEmpty()
                if (tracks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.library_empty),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                TrackRow(track = track, onClick = { onPlayTrack(track) })
                                if (index < tracks.lastIndex) {
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(onGrant: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.library_permission_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.library_permission_rationale),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onGrant) {
                Text(stringResource(R.string.grant_audio_access))
            }
        }
    }
}

@Composable
private fun TrackRow(track: ScannedTrack, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleMedium,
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
            text = track.formatLine(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun scanSummary(scan: LibraryScanner.ScanResult?): String {
    if (scan == null) return stringResource(R.string.library_not_scanned_yet)
    val count = scan.tracks.size
    return if (scan.skippedTotal == 0) {
        pluralStringResource(R.plurals.track_count, count, count)
    } else {
        pluralStringResource(R.plurals.track_count, count, count) + " · " +
            stringResource(R.string.library_skipped_count, scan.skippedTotal)
    }
}

private fun ScannedTrack.formatLine(): String {
    val kHz = if (sampleRateHz % 1000 == 0) {
        (sampleRateHz / 1000).toString()
    } else {
        String.format(Locale.US, "%.1f", sampleRateHz / 1000.0)
    }
    val parts = mutableListOf(
        container.name,
        if (bitDepth > 0) "$bitDepth-bit / $kHz kHz" else "$kHz kHz",
        "$channels ch",
    )
    if (durationMs > 0) {
        val totalSeconds = durationMs / 1000
        parts += "%d:%02d".format(Locale.US, totalSeconds / 60, totalSeconds % 60)
    }
    return parts.joinToString(" · ")
}

/** API 33+ asks for the granular audio permission; older devices the storage one. */
private fun audioPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

private fun hasAudioPermission(context: Context): Boolean =
    context.checkSelfPermission(audioPermission()) == PackageManager.PERMISSION_GRANTED
