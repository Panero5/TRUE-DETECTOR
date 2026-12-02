package com.truedetector.app

import com.k2fsa.sherpa.onnx.*
import java.io.File

// Requires matching Sherpa Android runtime and multilingual ONNX model files.
// Input: normalized mono PCM; audio container decoding is a separate stage.
class NativeTranscriber(private val modelDir: File, private val threads: Int) {
    fun transcribe(samples: FloatArray, sampleRate: Int, language: String, onProgress: (Int, Int) -> Unit = { _, _ -> }): String {
        require(language in setOf("es", "en", "de", "fr"))
        require(sampleRate == 16000 && samples.isNotEmpty())
        require(samples.size <= 120 * sampleRate) { "Maximum audio: 120 seconds" }
        fun path(name: String): String = File(modelDir, name).also {
            require(it.isFile && it.length() > 0) { "Missing model file: $name" }
        }.absolutePath
        val config = OfflineRecognizerConfig(
            featConfig = getFeatureConfig(sampleRate = 16000, featureDim = 80),
            modelConfig = OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = path("small-encoder.int8.onnx"),
                    decoder = path("small-decoder.int8.onnx"),
                    language = language,
                    task = "transcribe"
                ),
                tokens = path("small-tokens.txt"),
                modelType = "whisper",
                numThreads = threads.coerceIn(1, 4),
                provider = "cpu"
            )
        )
        val recognizer = OfflineRecognizer(config = config)
        try {
            val parts = mutableListOf<String>()
            val maxSegment = 28 * sampleRate
            var start = 0
            while (start < samples.size) {
                check(!Thread.currentThread().isInterrupted) { "Cancelled" }
                var end = minOf(start + maxSegment, samples.size)
                if (end < samples.size) {
                    // Prefer a quiet 40 ms window near the segment boundary.
                    val window = sampleRate / 25
                    var bestEnergy = Double.POSITIVE_INFINITY
                    var candidate = end - 2 * sampleRate
                    while (candidate + window <= end) {
                        var energy = 0.0
                        for (i in candidate until candidate + window) energy += samples[i] * samples[i]
                        if (energy < bestEnergy) {
                            bestEnergy = energy
                        }
                        candidate += window
                    }
                    candidate = end - 2 * sampleRate
                    while (candidate + window <= end) {
                        var energy = 0.0
                        for (i in candidate until candidate + window) energy += samples[i] * samples[i]
                        if (energy <= bestEnergy) { end = candidate + window / 2; break }
                        candidate += window
                    }
                }
                val stream = recognizer.createStream()
                try {
                    stream.acceptWaveform(samples.copyOfRange(start, end), sampleRate = sampleRate)
                    recognizer.decode(stream)
                    val part = recognizer.getResult(stream).text.trim()
                    if (part.isNotBlank()) parts.add(part)
                } finally { stream.release() }
                start = end
                onProgress(start, samples.size)
            }
            return parts.joinToString(" ")
        } finally { recognizer.release() }
    }
}
