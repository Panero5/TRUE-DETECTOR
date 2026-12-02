package com.truedetector.app

import com.k2fsa.sherpa.onnx.*
import java.io.File

// Requires matching Sherpa Android runtime and multilingual ONNX model files.
// Input: normalized mono PCM; audio container decoding is a separate stage.
class NativeTranscriber(private val modelDir: File, private val threads: Int) {
    fun transcribe(samples: FloatArray, sampleRate: Int, language: String): String {
        require(language in setOf("es", "en", "de", "fr"))
        require(sampleRate == 16000 && samples.isNotEmpty())
        require(samples.size <= 60 * sampleRate) { "Maximum audio: 60 seconds" }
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
            val results = mutableListOf<String>()
            val segmentSize = 30 * sampleRate
            for (start in samples.indices step segmentSize) {
            check(!Thread.currentThread().isInterrupted) { "Cancelled" }
            val segment = samples.copyOfRange(start, minOf(start + segmentSize, samples.size))
            val stream = recognizer.createStream()
            try {
                stream.acceptWaveform(segment, sampleRate = sampleRate)
                recognizer.decode(stream)
                results.add(recognizer.getResult(stream).text.trim())
            } finally { stream.release() }
            }
            return results.filter { it.isNotBlank() }.joinToString(" ")
        } finally { recognizer.release() }
    }
}
