package com.truedetector.app

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.graphics.ImageDecoder
import android.widget.*
import android.view.ViewGroup
import android.view.WindowInsets

class PhotoShareActivity : Activity() {
    private lateinit var preview: ImageView
    private lateinit var status: TextView
    private var generation = 0
    private var displayedBitmap: android.graphics.Bitmap? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = if (android.os.Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars()) else null
                v.setPadding(24 + (bars?.left ?: insets.systemWindowInsetLeft), 24 + (bars?.top ?: insets.systemWindowInsetTop), 24 + (bars?.right ?: insets.systemWindowInsetRight), 24 + (bars?.bottom ?: insets.systemWindowInsetBottom))
                insets
            }
        }
        root.addView(TextView(this).apply { text = "TRUE DETECTOR · Fotografías"; textSize = 22f })
        root.addView(Button(this).apply {
            text = "Elegir fotografía"
            setOnClickListener {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    type = "image/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                }, 26)
            }
        })
        status = TextView(this).apply { text = "Selecciona o comparte una fotografía." }
        root.addView(status)
        preview = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        root.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        if (intent.action == Intent.ACTION_SEND) {
            @Suppress("DEPRECATION")
            val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            if (uri != null) load(uri) else status.text = "No se recibió una fotografía."
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 26 && resultCode == RESULT_OK) data?.data?.let { load(it) }
    }

    private fun clearPreview() {
        preview.setImageDrawable(null)
        displayedBitmap = null
    }

    override fun onDestroy() {
        generation++
        clearPreview()
        super.onDestroy()
    }

    private fun load(uri: Uri) {
        val token = ++generation
        clearPreview()
        status.text = "Abriendo fotografía…"
        Thread {
            try {
                require(uri.scheme == "content")
                val mime = contentResolver.getType(uri) ?: "Desconocido"
                val software = try {
                    contentResolver.openInputStream(uri)?.use { stream ->
                        android.media.ExifInterface(stream).getAttribute(android.media.ExifInterface.TAG_SOFTWARE)
                    }
                } catch (_: Exception) { null }
                val declaredTool = software.orEmpty().lowercase(java.util.Locale.ROOT)
                val aiTools = listOf("stable diffusion", "midjourney", "dall-e", "comfyui")
                val editors = listOf("photoshop", "lightroom", "gimp", "snapseed")
                val signal = when {
                    aiTools.any { declaredTool.contains(it) } -> "El campo Software menciona una herramienta de IA; no demuestra generación artificial."
                    editors.any { declaredTool.contains(it) } -> "El campo Software menciona un editor; no demuestra retoque ni uso de IA."
                    software.isNullOrBlank() -> "Sin información de software; no permite determinar procedencia."
                    else -> "Software sin clasificar; procedencia indeterminada."
                }
                var width = 0
                var height = 0
                val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
                    width = info.size.width
                    height = info.size.height
                    val scale = minOf(1.0, 1600.0 / maxOf(width, height))
                    decoder.setTargetSize(maxOf(1, (width * scale).toInt()), maxOf(1, (height * scale).toInt()))
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
                // Descriptive pixel statistics, not a manipulation classifier.
                val histogram = IntArray(256)
                val stride = maxOf(1, maxOf(bitmap.width, bitmap.height) / 256)
                var samples = 0
                for (y in 0 until bitmap.height step stride) {
                    for (x in 0 until bitmap.width step stride) {
                        val p = bitmap.getPixel(x, y)
                        if (android.graphics.Color.alpha(p) < 255) continue
                        val luma = (77 * android.graphics.Color.red(p) + 150 * android.graphics.Color.green(p) + 29 * android.graphics.Color.blue(p)) shr 8
                        histogram[luma]++
                        samples++
                    }
                }
                val pixelSummary = if (samples == 0) "Sin muestras opacas" else {
                    val dark = 100.0 * histogram.take(6).sum() / samples
                    val bright = 100.0 * histogram.takeLast(6).sum() / samples
                    String.format(java.util.Locale.ROOT, "Sombras extremas: %.1f%% · Luces extremas: %.1f%%", dark, bright)
                }
                runOnUiThread {
                    if (!isDestroyed && token == generation) {
                        displayedBitmap = bitmap
                        preview.setImageBitmap(bitmap)
                        status.text = "Dimensiones: ${width} × ${height} px\nFormato declarado: $mime\nSoftware EXIF: ${software?.take(160) ?: "No disponible"}\nIndicio: $signal\nAnálisis de luminosidad (vista reducida): $pixelSummary\nAutenticidad: indeterminada. Los metadatos pueden modificarse o eliminarse y no prueban el uso de IA.\nProcesamiento local."
                    } else {
                        bitmap.recycle()
                    }
                }
            } catch (_: Exception) {
                runOnUiThread { if (!isDestroyed && token == generation) status.text = "No se pudo abrir la fotografía. Prueba otra imagen." }
            }
        }.start()
    }
}
