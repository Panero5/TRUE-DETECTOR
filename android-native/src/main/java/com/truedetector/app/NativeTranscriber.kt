package com.truedetector.app

import com.k2fsa.sherpa.onnx.*
import java.io.File

// Requires matching Sherpa Android runtime and multilingual ONNX model files.
// Input: normalized mono PCM; audio container decoding is a separate stage.
class NativeTranscriber(private val modelDir: File, private val threads: Int) {
    fun transcribe(samples: FloatArray, sampleRate: Int, language: String, onModelLoaded: (Long) -> Unit = {}): String {
        require(language in setOf("es", "en", "de", "fr"))
        require(sampleRate == 16000 && samples.isNotEmpty())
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
        val loadStart = android.os.SystemClock.elapsedRealtime()
        val recognizer = OfflineRecognizer(config = config)
        try {
            onModelLoaded(android.os.SystemClock.elapsedRealtime() - loadStart)
            val parts = mutableListOf<String>()
            var start = 0
            while (start < samples.size) {
                check(!Thread.currentThread().isInterrupted)
                val end = minOf(start + 25 * sampleRate, samples.size)
                val stream = recognizer.createStream()
                try {
                    stream.acceptWaveform(samples.copyOfRange(start, end), sampleRate = sampleRate)
                    recognizer.decode(stream)
                    parts.add(recognizer.getResult(stream).text.trim())
                } finally { stream.release() }
                start = end
            }
            return parts.filter { it.isNotBlank() }.joinToString(" ")
        } finally { recognizer.release() }
    }
}
