package com.truedetector.app

import android.content.Context
import android.net.Uri
import android.media.MediaMetadataRetriever

/** Local descriptive inspection only; not an AI classifier. Call off the UI thread. */
object VideoMetadataAnalyzer {
    data class Result(
        val durationMs: Long?,
        val width: Int?,
        val height: Int?,
        val rotation: Int?,
        val mimeType: String?,
        val hasAudio: Boolean?,
        val sampledFrames: Int,
        val meanFrameLumaChange: Double?
    )

    private fun checkCancelled() {
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
    }

    fun inspect(context: Context, uri: Uri): Result {
        checkCancelled()
        require(uri.scheme == "content") { "Expected content URI" }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            checkCancelled()
            fun metadata(key: Int): String? = retriever.extractMetadata(key)
            require(metadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes") {
                "No video track found"
            }
            val duration = metadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 }
            var count = 0
            var previous: Double? = null
            var changes = 0
            var totalChange = 0.0
            if (duration != null && android.os.Build.VERSION.SDK_INT >= 27) {
                for (i in 0 until 8) {
                    checkCancelled()
                    val timeUs = (duration.toDouble() * (i + 0.5) / 8 * 1000).toLong()
                    val frame = try {
                        retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 128, 128)
                    } catch (_: Exception) { null } ?: continue
                    try {
                        checkCancelled()
                        var sum = 0L
                        var samples = 0
                        for (y in 0 until frame.height step 4) {
                            for (x in 0 until frame.width step 4) {
                                val p = frame.getPixel(x, y)
                                sum += ((77 * android.graphics.Color.red(p) + 150 * android.graphics.Color.green(p) + 29 * android.graphics.Color.blue(p)) shr 8).toLong()
                                samples++
                            }
                        }
                        if (samples > 0) {
                            val mean = sum.toDouble() / samples
                            previous?.let { totalChange += kotlin.math.abs(mean - it); changes++ }
                            previous = mean
                            count++
                        }
                    } finally { frame.recycle() }
                }
            }
            checkCancelled()
            return Result(
                durationMs = metadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 },
                width = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()?.takeIf { it > 0 },
                height = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()?.takeIf { it > 0 },
                rotation = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull(),
                mimeType = metadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE),
                hasAudio = metadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)?.let { it == "yes" },
                sampledFrames = count,
                meanFrameLumaChange = if (changes > 0) totalChange / changes else null
            )
        } finally {
            retriever.release()
        }
    }
}
