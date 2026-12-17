package com.circadia.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.circadia.app.MainActivity
import com.circadia.app.R
import com.circadia.app.core.CircadianCurve
import com.circadia.app.core.Prefs
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Foreground service que mantém o filtro circadiano vivo:
 * desenha uma camada de cor sobre TODA a tela (overlay), interpola
 * suavemente a temperatura ao longo do dia e, se habilitado, ajusta
 * o brilho junto com a curva.
 */
class FilterService : Service() {

    companion object {
        const val ACTION_START = "com.circadia.app.action.START"
        const val ACTION_STOP = "com.circadia.app.action.STOP"
        const val ACTION_TOGGLE = "com.circadia.app.action.TOGGLE"
        const val ACTION_REFRESH = "com.circadia.app.action.REFRESH"

        const val CHANNEL_ID = "circadia_filter"
        const val NOTIF_ID = 42

        /** Tick do relógio interno (ms) — recalcula a curva. */
        private const val TICK_MS = 30_000L

        /** Duração da transição de cor (ms). */
        private const val FADE_MS = 400L

        fun start(context: Context) {
            val intent = Intent(context, FilterService::class.java).setAction(ACTION_START)
            startForegroundServiceCompat(context, intent)
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, FilterService::class.java).setAction(ACTION_STOP)
            )
        }

        fun refresh(context: Context) {
            context.startService(
                Intent(context, FilterService::class.java).setAction(ACTION_REFRESH)
            )
        }

        private fun startForegroundServiceCompat(context: Context, intent: Intent) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        /** Estado compartilhado para a UI ( Kelvin atual, etc. ). */
        @Volatile
        var currentKelvin: Double = 6500.0
            private set

        @Volatile
        var currentPhase: String = "—"
            private set

        @Volatile
        var running: Boolean = false
            private set

        @Volatile
        var overlayGranted: Boolean = false
            private set
    }

    private lateinit var prefs: Prefs
    private lateinit var windowManager: WindowManager
    private var overlayView: View? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lastColor: Int = 0
    private var lastAlphaApplied: Int = -1

    private val ticker = object : Runnable {
        override fun run() {
            applyNow(animate = true)
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                teardown()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE -> {
                prefs.enabled = !prefs.enabled
                if (prefs.enabled) boot() else teardown()
                return START_STICKY
            }
            ACTION_REFRESH -> {
                if (prefs.enabled && overlayView != null) applyNow(animate = true)
                else if (prefs.enabled) boot()
                return START_STICKY
            }
            else -> boot() // ACTION_START ou restart do sistema
        }
        return START_STICKY
    }

    private fun boot() {
        if (!prefs.enabled) {
            teardown()
            return
        }
        overlayGranted = Settings.canDrawOverlays(this)
        startForeground(NOTIF_ID, buildNotification())
        if (overlayView == null && overlayGranted) addOverlay()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        running = true
    }

    private fun teardown() {
        handler.removeCallbacks(ticker)
        removeOverlay()
        running = false
        currentKelvin = CircadianCurve.MAX_KELVIN
        currentPhase = "—"
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ─────────────────────────── overlay ───────────────────────────

    private fun addOverlay() {
        val v = View(this)
        v.visibility = View.INVISIBLE
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
        }

        try {
            windowManager.addView(v, params)
            overlayView = v
        } catch (_: Exception) {
            overlayGranted = false
        }
    }

    private fun removeOverlay() {
        overlayView?.let {
            try {
                windowManager.removeViewImmediate(it)
            } catch (_: Exception) {
            }
        }
        overlayView = null
        lastAlphaApplied = -1
    }

    // ─────────────────────────── núcleo ───────────────────────────

    /** Calcula o estado atual e aplica na overlay + notificação + brilho. */
    private fun applyNow(animate: Boolean) {
        if (!prefs.enabled) return

        val cal = Calendar.getInstance()
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE) +
            cal.get(Calendar.SECOND) / 60.0
        val hour = nowMinutes / 60.0

        // Amostra base da curva, com offset do sol real (ou manual)
        val (baseKelvin, baseBright) = if (prefs.manualMode) {
            prefs.manualKelvin.toDouble() to 100.0
        } else {
            val (dawn, dusk) = prefs.resolveSchedule(nowMinutes)
            val shifted = shiftCurveMinutes(nowMinutes, dawn, dusk)
            val (k, b) = CircadianCurve.at(shifted)
            k to b
        }

        val intensity = prefs.intensity.toDouble()
        // Intensidade reduz a "distância" até o branco (6500K)
        val kelvin = if (prefs.manualMode) {
            baseKelvin
        } else {
            CircadianCurve.MAX_KELVIN - (CircadianCurve.MAX_KELVIN - baseKelvin) * intensity
        }

        val color = CircadianCurve.kelvinToColor(kelvin, 255)
        var alphaF = CircadianCurve.tintOpacity(kelvin) * intensity
        if (prefs.nightDim && hour >= 22.0 || prefs.nightDim && hour < 5.0) {
            alphaF *= 1.15 // sombra extra na madrugada
        }
        val alpha = (alphaF.coerceIn(0.0, 0.9) * 255).roundToInt()

        currentKelvin = kelvin
        currentPhase = if (prefs.manualMode) "Manual" else CircadianCurve.phase(hour)

        // Desenha a camada (transição suave)
        overlayView?.let { v ->
            val target = withAlpha(color, alpha)
            if (v.visibility != View.VISIBLE) {
                v.setBackgroundColor(target)
                v.visibility = View.VISIBLE
                lastColor = target
                lastAlphaApplied = alpha
            } else if (animate && lastColor != target) {
                val from = lastColor
                val startA = ColorAlpha(from)
                val anim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = FADE_MS
                    addUpdateListener { a ->
                        val f = a.animatedValue as Float
                        val c = lerpColor(from, target, f)
                        v.setBackgroundColor(c)
                    }
                }
                anim.start()
                lastColor = target
                lastAlphaApplied = alpha
            } else {
                v.setBackgroundColor(target)
                lastColor = target
                lastAlphaApplied = alpha
            }
        }

        // Brilho automático (proporcional ao % da curva)
        if (prefs.autoBrightness && Settings.System.canWrite(this)) {
            val sysMax = Settings.System.getInt(contentResolver, "screen_brightness_max", 255)
            val pct = if (prefs.manualMode) 1.0 else baseBright / 100.0
            val floor = 0.25 // nunca abaixo de 25% para não travar o usuário
            val value = (sysMax * (floor + (1 - floor) * pct * intensity)).roundToInt()
                .coerceIn(15, sysMax)
            try {
                Settings.System.putInt(
                    contentResolver, Settings.System.SCREEN_BRIGHTNESS, value
                )
            } catch (_: Exception) {
            }
        }

        // Notificação viva
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            nm.notify(NOTIF_ID, buildNotification())
        } catch (_: Exception) {
        }

        sendBroadcast(Intent(ACTION_REFRESH).setPackage(packageName))
    }

    /**
     * Reamostra a curva para os horários reais do dia:
     *  - dia   [dawn..dusk]  →  trecho diurno da curva [360..1080] (06h→18h)
     *  - noite [dusk..dawn]  →  trecho noturno da curva [1080..1800≡360]
     * Assim o amanhecer e o pôr do sol reais ancoram a curva inteira.
     */
    private fun shiftCurveMinutes(now: Double, dawn: Double, dusk: Double): Double {
        val refDawn = 6.0 * 60.0   // 06:00 na curva de referência
        val refDusk = 18.0 * 60.0   // 18:00 na curva de referência
        val dayLen = dusk - dawn
        return if (dayLen > 30.0 && now >= dawn && now < dusk) {
            // parte diurna
            val f = (now - dawn) / dayLen
            refDawn + f * (refDusk - refDawn)
        } else {
            // parte noturna (de dusk até dawn de novo)
            val nightLen = 1440.0 - dayLen
            val sinceDusk = ((now - dusk) % 1440.0 + 1440.0) % 1440.0
            val f = if (nightLen > 0) sinceDusk / nightLen else 0.0
            val t = refDusk + f * (1440.0 - refDusk + refDawn)
            t % 1440.0
        }
    }

    private fun ColorAlpha(c: Int) = c ushr 24

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha shl 24)

    private fun lerpColor(a: Int, b: Int, f: Float): Int {
        val ia = a ushr 24 and 0xFF
        val ib = b ushr 24 and 0xFF
        val ra = a shr 16 and 0xFF
        val rb = b shr 16 and 0xFF
        val ga = a shr 8 and 0xFF
        val gb = b shr 8 and 0xFF
        val ba = a and 0xFF
        val bb = b and 0xFF
        val alpha = (ia + (ib - ia) * f).roundToInt()
        val r = (ra + (rb - ra) * f).roundToInt()
        val g = (ga + (gb - ga) * f).roundToInt()
        val bl = (ba + (bb - ba) * f).roundToInt()
        return (alpha shl 24) or (r shl 16) or (g shl 8) or bl
    }

    // ─────────────────────────── notificação ───────────────────────────

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val pause = PendingIntent.getService(
            this, 1,
            Intent(this, FilterService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val k = currentKelvin.roundToInt()
        val body = if (running || prefs.enabled) {
            getString(R.string.notif_body, k, currentPhase)
        } else {
            getString(R.string.notif_paused)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sun)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(body)
            .setColor(CircadianCurve.kelvinToColor(currentKelvin))
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(R.drawable.ic_stat_pause, getString(R.string.notif_pause), pause)
            .setSilent(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        removeOverlay()
        running = false
        super.onDestroy()
    }
}
