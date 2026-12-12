package com.truedetector.app
import android.app.Activity
import android.content.*
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.graphics.Color
import android.widget.*
import android.view.View
class AudioShareActivity : Activity() {
    private lateinit var label: TextView
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            label.text = intent?.getStringExtra("message") ?: TranscriptionService.state
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(245,247,250)) }
        val pad = (20 * resources.displayMetrics.density).toInt()
        root.setOnApplyWindowInsetsListener { v, insets ->
            val bars = if (Build.VERSION.SDK_INT >= 30) insets.getInsets(android.view.WindowInsets.Type.systemBars()) else null
            v.setPadding(pad + (bars?.left ?: insets.systemWindowInsetLeft), pad + (bars?.top ?: insets.systemWindowInsetTop), pad + (bars?.right ?: insets.systemWindowInsetRight), pad + (bars?.bottom ?: insets.systemWindowInsetBottom))
            insets
        }
        root.addView(TextView(this).apply { text = "TRUE DETECTOR · Alfa 20"; textSize = 24f; setTextColor(Color.rgb(22,45,75)) })
        root.addView(TextView(this).apply { text = "Transcripción secundaria · local y privada"; textSize = 14f; setTextColor(Color.DKGRAY) })
        label = TextView(this).apply { textSize = 18f; setTextColor(Color.BLACK); setPadding(0,pad,0,pad); setTextIsSelectable(false) }
        root.addView(ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = true; addView(label) }, LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
        root.requestApplyInsets()
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, IntentFilter(TranscriptionService.ACTION), Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(receiver, IntentFilter(TranscriptionService.ACTION))
        label.text = TranscriptionService.state.ifBlank { "Comparte un audio desde WhatsApp." }
        if (savedInstanceState == null) {
            @Suppress("DEPRECATION")
            val uri = if (intent.action == Intent.ACTION_SEND) (intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri) else intent.data
            if (uri?.scheme == "content") {
                val job = Intent(this, TranscriptionService::class.java).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                try { startForegroundService(job) } catch (_: Exception) { label.text = "No se pudo abrir el audio. Vuelve a compartirlo." }
            } else if (intent.action == Intent.ACTION_SEND) { label.text = "No se recibió un audio válido." }
        }
    }
    override fun onResume() { super.onResume(); if (::label.isInitialized && TranscriptionService.state.isNotBlank()) label.text = TranscriptionService.state }
    override fun onDestroy() { unregisterReceiver(receiver); super.onDestroy() }
}
