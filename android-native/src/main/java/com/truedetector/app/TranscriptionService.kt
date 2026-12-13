package com.truedetector.app

import android.app.Service
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.PowerManager
import android.os.IBinder
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.app.ActivityManager
import android.widget.TextView
import java.io.File
import java.util.concurrent.Executors

// Native audio import and recognition pipeline.
class TranscriptionService : Service() {
    private val worker = Executors.newSingleThreadExecutor()
    private var busy = false
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (busy) {
            android.widget.Toast.makeText(this, "Hay un audio en curso. Vuelve a compartir el nuevo audio cuando termine.", android.widget.Toast.LENGTH_LONG).show()
            return START_NOT_STICKY
        }
        val uri = intent?.data ?: run { stopSelf(); return START_NOT_STICKY }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("transcription", "Transcripción local", NotificationManager.IMPORTANCE_LOW))
        startForeground(17, Notification.Builder(this, "transcription").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("True Detector").setContentText("Transcribiendo audio localmente").setOngoing(true).build())
        busy = true
        publish("Preparando audio localmente...")
        worker.execute {
            val totalStart = android.os.SystemClock.elapsedRealtime()
            var temporary: File? = null
            val lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TrueDetector:Transcription")
            try {
                lock.acquire(30 * 60 * 1000L)
                val file = File.createTempFile("td-audio-", ".bin", cacheDir)
                temporary = file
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
                require(file.length() > 0L) { "El audio recibido está vacío" }
                val imported = android.os.SystemClock.elapsedRealtime()
                val manager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
                val threads = if (manager.isLowRamDevice) 1 else (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
                publish("Decodificando audio...")
                val start = android.os.SystemClock.elapsedRealtime()
                val pcm = AudioDecoder.decode(file)
                val decoded = android.os.SystemClock.elapsedRealtime()
                val language = preferencesLanguage()
                publish("Transcribiendo localmente...")
                val modelDir = File(filesDir, "whisper-small").apply { mkdirs() }
                for (name in listOf("small-encoder.int8.onnx", "small-decoder.int8.onnx", "small-tokens.txt")) {
                    val destination = File(modelDir, name)
                    if (!destination.exists()) {
                        val temp = File(modelDir, "$name.tmp")
                        assets.open("whisper-small/$name").use { input -> temp.outputStream().use { input.copyTo(it) } }
                        check(temp.renameTo(destination)) { "No se pudo preparar el modelo" }
                    }
                }
                val modelPrepared = android.os.SystemClock.elapsedRealtime()
                var loadMs = 0L
                val result = NativeTranscriber(modelDir, threads).transcribe(pcm, 16000, language) { loadMs = it }
                val end = android.os.SystemClock.elapsedRealtime()
                publish((if (result.isBlank()) "No se obtuvo texto." else result) +
                        "\nImportación: " + (imported-totalStart)/1000.0 + " s" +
                        "\nDecodificación: " + (decoded-start)/1000.0 + " s" +
                        "\nPreparación del modelo: " + (modelPrepared-decoded)/1000.0 + " s" +
                        "\nCarga del modelo: " + loadMs/1000.0 + " s" +
                        "\nReconocimiento y cierre: " + (end-modelPrepared-loadMs)/1000.0 + " s" +
                        "\nTotal: " + (end-totalStart)/1000.0 + " s")
            } catch (e: LinkageError) {
                publish("Biblioteca nativa no disponible.")
            } catch (e: Exception) {
                publish("Error al importar audio: ${e.message}")
            } finally { temporary?.delete(); if (lock.isHeld) lock.release(); stopSelf() }
        }
        return START_NOT_STICKY
    }
    private fun publish(message: String) { state = message; sendBroadcast(Intent(ACTION).setPackage(packageName).putExtra("message", message)) }
    companion object { const val ACTION = "com.truedetector.app.TRANSCRIPTION_STATUS"; @Volatile var state = "" }
    private fun preferencesLanguage(): String {
        val lang = getSharedPreferences("settings", MODE_PRIVATE).getString("audio_language", "es")
        return if (lang in setOf("es","en","de","fr")) lang!! else "es"
    }
    override fun onDestroy() { worker.shutdownNow(); super.onDestroy() }
}
