package com.truedetector.app

import android.media.MediaExtractor
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.AudioFormat
import java.io.File
import java.nio.ByteOrder
import android.os.SystemClock
import kotlin.math.*

object AudioDecoder {
    fun decode(file: File): FloatArray {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("No audio track")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            val info = MediaCodec.BufferInfo()
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            var inputEnded = false
            var outputEnded = false
            val maxSeconds = 120
            var mono = FloatArray(65536)
            var count = 0
            val deadline = SystemClock.elapsedRealtime() + 120000
            while (!outputEnded) {
                check(!Thread.currentThread().isInterrupted && SystemClock.elapsedRealtime() < deadline) { "Audio decoding timed out or cancelled" }
                if (!inputEnded) {
                    val i = decoder.dequeueInputBuffer(5000)
                    if (i >= 0) {
                        val input = decoder.getInputBuffer(i)!!
                        input.clear()
                        val size = extractor.readSampleData(input, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            decoder.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = decoder.dequeueOutputBuffer(info, 5000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = decoder.outputFormat
                    val nextRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    require(count == 0 || nextRate == rate) { "Changing sample rate unsupported" }
                    rate = nextRate
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    encoding = if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) f.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                    require(rate in 8000..192000 && channels in 1..8)
                } else if (o >= 0) {
                    try {
                        val b = decoder.getOutputBuffer(o)!!
                        b.position(info.offset)
                        b.limit(info.offset + info.size)
                        b.order(ByteOrder.nativeOrder())
                        val bytes = when(encoding) {
                            AudioFormat.ENCODING_PCM_16BIT -> 2
                            AudioFormat.ENCODING_PCM_FLOAT -> 4
                            else -> error("Unsupported PCM encoding")
                        }
                        while (b.remaining() >= bytes * channels) {
                            require(count < rate * maxSeconds) { "Límite de audio: 120 segundos" }
                            if (count == mono.size) mono = mono.copyOf(min(mono.size * 2, rate * maxSeconds))
                            var sum = 0f
                            repeat(channels) { sum += if(bytes == 2) b.short / 32768f else b.float }
                            mono[count++] = sum / channels
                        }
                        outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    } finally { decoder.releaseOutputBuffer(o, false) }
                }
            }
            require(count > 0 && rate > 0)
            // Windowed sinc resampling with low-pass filtering before downsampling.
            val size = (count.toLong() * 16000 / rate).toInt()
            val cutoff = min(1.0, 16000.0 / rate) * 0.94
            // Cache weights for exact rational phases; preserve boundary normalization.
            fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
            val divisor = gcd(rate, 16000)
            val phases = 16000 / divisor
            val weights = Array(phases) { phase ->
                val fraction = phase.toDouble() / phases
                DoubleArray(33) { k ->
                    val x = fraction - (k - 16)
                    if (abs(x) > 16) 0.0 else {
                        val a = PI*x*cutoff
                        cutoff * (if(abs(a)<1e-9) 1.0 else sin(a)/a) * (0.5+0.5*cos(PI*x/16))
                    }
                }
            }
            return FloatArray(size) { i ->
                val numerator = i.toLong() * rate
                val center = (numerator / 16000).toInt()
                val phase = ((numerator % 16000) / divisor).toInt()
                var sum = 0.0
                var weight = 0.0
                for (k in 0..32) {
                    val j = center + k - 16
                    if (j !in 0 until count) continue
                    val w = weights[phase][k]
                    sum += mono[j]*w
                    weight += w
                }
                (if(abs(weight)>1e-9) sum/weight else 0.0).toFloat().coerceIn(-1f,1f)
            }
        } finally {
            codec?.let { runCatching { it.stop() }; it.release() }
            extractor.release()
        }
    }
}
