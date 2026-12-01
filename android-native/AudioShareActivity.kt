package com.truedetector.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.app.ActivityManager
import android.widget.TextView
import java.io.File
import java.util.concurrent.Executors

// Initial native import component; ASR integration pending.
class AudioShareActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val label = TextView(this)
        setContentView(label)
        val uri = if (intent.action == Intent.ACTION_SEND) {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        } else intent.data
        if (uri == null) { label.text = "No se recibió audio"; return }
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
                runOnUiThread { label.text = "Audio recibido. Hilos previstos: $threads. Motor ASR pendiente de integración." }
            } catch (e: Exception) {
                runOnUiThread { label.text = "Error al importar audio: ${e.message}" }
            } finally { file.delete() }
        }
    }
    override fun onDestroy() { worker.shutdownNow(); super.onDestroy() }
}
