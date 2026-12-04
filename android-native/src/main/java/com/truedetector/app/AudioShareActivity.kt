package com.truedetector.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.app.ActivityManager
import android.widget.TextView
import android.widget.ScrollView
import android.view.WindowManager
import android.view.WindowInsets
import java.io.File
import java.util.concurrent.Executors

// Native audio import and recognition pipeline.
class AudioShareActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val label = TextView(this)
        val scroll = ScrollView(this).apply {
            addView(label)
            val pad = (16 * resources.displayMetrics.density).toInt()
            setOnApplyWindowInsetsListener { view, insets ->
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    view.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad + bars.bottom)
                } else {
                    @Suppress("DEPRECATION")
                    view.setPadding(pad + insets.systemWindowInsetLeft, pad + insets.systemWindowInsetTop, pad + insets.systemWindowInsetRight, pad + insets.systemWindowInsetBottom)
                }
                insets
            }
        }
        label.textSize = 18f
        label.setTextIsSelectable(true)
        setContentView(scroll)
        scroll.requestApplyInsets()
        val uri = if (intent.action == Intent.ACTION_SEND) {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        } else intent.data
        if (uri == null) { label.text = "No se recibió audio"; return }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        label.text = "Preparando audio localmente..."
        worker.execute {
            val file = File.createTempFile("td-audio-", ".bin", cacheDir)
            try {
                contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(65536)
                        var total = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            total += n
                            require(total <= 25L * 1024 * 1024) { "Audio demasiado grande" }
                            output.write(buffer, 0, n)
                        }
                    }
                } ?: error("No se pudo abrir el audio")
                val manager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
                val threads = if (manager.isLowRamDevice) 1 else (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
                runOnUiThread { label.text = "Decodificando audio..." }
                val start = android.os.SystemClock.elapsedRealtime()
                val pcm = AudioDecoder.decode(file)
                val decoded = android.os.SystemClock.elapsedRealtime()
                val language = preferencesLanguage()
                runOnUiThread { label.text = "Transcribiendo localmente..." }
                val modelDir = File(filesDir, "whisper-small").apply { mkdirs() }
                for (name in listOf("small-encoder.int8.onnx", "small-decoder.int8.onnx", "small-tokens.txt")) {
                    val destination = File(modelDir, name)
                    if (!destination.exists()) {
                        val temp = File(modelDir, "$name.tmp")
                        assets.open("whisper-small/$name").use { input -> temp.outputStream().use { input.copyTo(it) } }
                        check(temp.renameTo(destination)) { "No se pudo preparar el modelo" }
                    }
                }
                val result = NativeTranscriber(modelDir, threads).transcribe(pcm, 16000, language) { done, total ->
                    runOnUiThread { label.text = "Transcribiendo localmente... ${done * 100L / total}%" }
                }
                val end = android.os.SystemClock.elapsedRealtime()
                runOnUiThread {
                    label.text = (if (result.isBlank()) "No se obtuvo texto." else result) +
                        "\nPreparación: " + (decoded-start)/1000.0 + " s" +
                        "\nReconocimiento: " + (end-decoded)/1000.0 + " s"
                }
            } catch (e: LinkageError) {
                runOnUiThread { label.text = "Biblioteca nativa no disponible." }
            } catch (e: Exception) {
                runOnUiThread { label.text = "Error al importar audio: ${e.message}" }
            } finally {
                file.delete()
                runOnUiThread { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }
        }
    }
    private fun preferencesLanguage(): String {
        val lang = getSharedPreferences("settings", MODE_PRIVATE).getString("audio_language", "es")
        return if (lang in setOf("es","en","de","fr")) lang!! else "es"
    }
    override fun onDestroy() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        worker.shutdownNow()
        super.onDestroy()
    }
}
