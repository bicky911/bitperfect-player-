package com.bicky911.bitperfectplayer.library

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scans Android's media index for lossless tracks. The index hands us
 * title/artist/album rows and file handles; every sample-format fact the
 * UI shows is then read from the file header via [FormatSniffer], because
 * the media scanner cannot be trusted for bit depth.
 */
class LibraryScanner(private val context: Context) {

    data class ScanResult(
        val tracks: List<ScannedTrack>,
        /** Rows that looked lossless but whose header could not be parsed. */
        val unreadable: Int,
        /** IEEE-float WAV files: lossless, but Phase 1 lists integer PCM only. */
        val floatSkipped: Int,
    ) {
        val skippedTotal: Int get() = unreadable + floatSkipped
    }

    suspend fun scan(): ScanResult = withContext(Dispatchers.IO) { scanBlocking() }

    private fun scanBlocking(): ScanResult {
        val tracks = mutableListOf<ScannedTrack>()
        var unreadable = 0
        var floatSkipped = 0

        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
        )

        context.contentResolver.query(
            collection,
            projection,
            null,
            null,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

            while (cursor.moveToNext()) {
                val name = cursor.getString(nameCol) ?: continue
                val container = LosslessContainer.from(cursor.getString(mimeCol), name) ?: continue
                val uri = Uri.withAppendedPath(collection, cursor.getLong(idCol).toString())

                val sniffed = sniffUri(uri)
                if (sniffed == null) {
                    unreadable++
                    continue
                }
                if (sniffed.isFloat) {
                    floatSkipped++
                    continue
                }

                val mediaDurationMs = cursor.getLong(durationCol)
                val durationMs = when {
                    mediaDurationMs > 0 -> mediaDurationMs
                    sniffed.totalFrames != null && sniffed.sampleRateHz > 0 ->
                        sniffed.totalFrames * 1000 / sniffed.sampleRateHz
                    else -> 0L
                }

                tracks += ScannedTrack(
                    id = cursor.getLong(idCol),
                    uri = uri,
                    title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: name,
                    artist = cursor.getString(artistCol).orEmpty(),
                    album = cursor.getString(albumCol).orEmpty(),
                    fileName = name,
                    container = sniffed.container,
                    sampleRateHz = sniffed.sampleRateHz,
                    bitDepth = sniffed.bitDepth,
                    channels = sniffed.channels,
                    durationMs = durationMs,
                    sizeBytes = cursor.getLong(sizeCol),
                )
            }
        }
        return ScanResult(tracks = tracks, unreadable = unreadable, floatSkipped = floatSkipped)
    }

    private fun sniffUri(uri: Uri): SniffedFormat? = try {
        context.contentResolver.openInputStream(uri)?.use { FormatSniffer.sniff(it) }
    } catch (_: Exception) {
        null
    }
}
