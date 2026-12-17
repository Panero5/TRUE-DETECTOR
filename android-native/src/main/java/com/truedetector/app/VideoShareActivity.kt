package com.truedetector.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.*

class VideoShareActivity : Activity() {
    private lateinit var status: TextView
    private var generation = 0
    private val worker = LatestVideoWorker()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 64, 32, 32)
        }
        root.addView(TextView(this).apply { text = "TRUE DETECTOR · Vídeos"; textSize = 22f })
        root.addView(Button(this).apply {
            text = "Elegir vídeo"
            setOnClickListener {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    type = "video/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                }, 27)
            }
        })
        status = TextView(this).apply { text = "Selecciona o comparte un vídeo." }
        root.addView(status)
        setContentView(ScrollView(this).apply { addView(root) })
        if (intent.action == Intent.ACTION_SEND) {
            @Suppress("DEPRECATION")
            val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            if (uri != null) inspect(uri) else status.text = "No se recibió un vídeo."
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 27 && resultCode == RESULT_OK) data?.data?.let { inspect(it) }
    }

    private fun inspect(uri: Uri) {
        val token = ++generation
        status.text = "Analizando vídeo localmente…"
        worker.submit {
            val report = try {
                val r = VideoMetadataAnalyzer.inspect(applicationContext, uri)
                val duration = r.durationMs?.let { "${it / 1000.0} s" } ?: "Desconocida"
                val audio = when (r.hasAudio) { true -> "Sí"; false -> "No"; null -> "Desconocido" }
                val change = r.meanFrameLumaChange?.let { String.format(java.util.Locale.ROOT, "%.2f / 255", it) } ?: "No disponible"
                "Duración: $duration\nDimensiones: ${r.width ?: "?"} × ${r.height ?: "?"}\nFormato: ${r.mimeType ?: "Desconocido"}\nRotación: ${r.rotation ?: "?"}\nAudio: $audio\nMuestras de fotogramas clave: ${r.sampledFrames}\nVariación media de luminosidad: $change\nLa variación visual no demuestra manipulación.\n\nAutenticidad: indeterminada. Los metadatos no prueban generación con IA.\nProcesamiento local."
            } catch (_: InterruptedException) {
                return@submit
            } catch (_: Exception) {
                "No se pudo analizar el vídeo."
            }
            runOnUiThread { if (!isDestroyed && token == generation) status.text = report }
        }
    }

    override fun onDestroy() {
        generation++
        worker.close()
        super.onDestroy()
    }
}
