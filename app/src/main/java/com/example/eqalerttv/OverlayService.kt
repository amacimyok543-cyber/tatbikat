package com.example.eqalerttv

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.media.MediaPlayer
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.*
import android.widget.TextView
import androidx.core.app.NotificationCompat
import fi.iki.elonen.NanoHTTPD
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

class OverlayService : Service() {

    private lateinit var server: MiniServer
    private lateinit var wm: WindowManager
    private var overlayView: View? = null
    private var mp: MediaPlayer? = null
    private val showing = AtomicBoolean(false)
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        const val CHANNEL_ID = "eq_alert_tv_channel"
        const val NOTIF_ID = 1001
        const val DEFAULT_PORT = 8765
        const val AUTH_TOKEN = "MY_SECRET_PIN_1234"
    }

    override fun onCreate() {
        super.onCreate()
        createNotifChannel()
        startForeground(NOTIF_ID, notif())
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        server = MiniServer(DEFAULT_PORT) { json -> onAlert(json) }
        server.start()
    }

    override fun onDestroy() {
        server.stop()
        removeOverlay()
        mp?.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notif(): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Deprem Uyarı Servisi")
            .setContentText("HTTP port $DEFAULT_PORT dinleniyor")
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentIntent(pi)
            .build()
    }

    private fun createNotifChannel() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "Deprem Uyarı", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        }
    }

    private fun onAlert(json: JSONObject) {
        val token = json.optString("token", "")
        val drill = json.optBoolean("drill", false)
        if (token != AUTH_TOKEN) return
        if (!drill) return
        val delay = json.optLong("delaySec", 5L)
        handler.postDelayed({ showOverlay(json) }, delay * 1000)
    }

    private fun showOverlay(payload: JSONObject) {
        if (showing.getAndSet(true)) { removeOverlay() }
        val inflater = getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
        overlayView = inflater.inflate(R.layout.overlay_alert, null)
        val title = payload.optString("title", "DEPREM UYARISI")
        val body = payload.optString("body", "Marmara Denizi – İstanbul yakınlarında 6.2 büyüklüğünde.")
        val seconds = payload.optInt("seconds", 15)
        val siren = payload.optBoolean("siren", true)
        overlayView!!.findViewById<TextView>(R.id.tvTitle).text = title
        overlayView!!.findViewById<TextView>(R.id.tvBody).text = body
        val tvCountdown = overlayView!!.findViewById<TextView>(R.id.tvCountdown)
        if (siren) {
            try {
                mp?.release()
                mp = MediaPlayer.create(this, R.raw.siren)
                mp?.isLooping = true
                mp?.start()
            } catch (e: Exception) { }
        }
        var remaining = seconds
        tvCountdown.text = "${remaining}s"
        val runnable = object : Runnable {
            override fun run() {
                remaining--
                if (remaining >= 0) {
                    tvCountdown.text = "${remaining}s"
                    handler.postDelayed(this, 1000)
                } else {
                    removeOverlay()
                }
            }
        }
        handler.postDelayed(runnable, 1000)
        val type = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.END
        params.x = 48
        params.y = 48
        wm.addView(overlayView, params)
    }

    private fun removeOverlay() {
        try { mp?.stop(); mp?.release() } catch (e: Exception) {}
        mp = null
        overlayView?.let { try { wm.removeView(it) } catch (e: Exception) {} }
        overlayView = null
        showing.set(false)
    }
}

class MiniServer(port: Int, val listener: (org.json.JSONObject) -> Unit) : NanoHTTPD(port) {
    override fun serve(session: IHTTPSession): Response {
        return try {
            if (session.uri == "/alert" && Method.POST == session.method) {
                val map = HashMap<String, String>()
                session.parseBody(map)
                val body = map["postData"] ?: "{}"
                val json = org.json.JSONObject(body)
                listener(json)
                newFixedLengthResponse(Response.Status.OK, "application/json", "{"ok":true}")
            } else {
                newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Not found")
            }
        } catch (e: Exception) {
            newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", e.message ?: "error")
        }
    }
}
