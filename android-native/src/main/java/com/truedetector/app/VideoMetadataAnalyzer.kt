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
        val hasAudio: Boolean?
    )

    fun inspect(context: Context, uri: Uri): Result {
        require(uri.scheme == "content") { "Expected content URI" }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            fun metadata(key: Int): String? = retriever.extractMetadata(key)
            require(metadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes") {
                "No video track found"
            }
            return Result(
                durationMs = metadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 },
                width = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()?.takeIf { it > 0 },
                height = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()?.takeIf { it > 0 },
                rotation = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull(),
                mimeType = metadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE),
                hasAudio = metadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)?.let { it == "yes" }
            )
        } finally {
            retriever.release()
        }
    }
}
