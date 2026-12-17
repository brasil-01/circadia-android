package com.circadia.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.circadia.app.core.CircadianCurve
import com.circadia.app.core.Prefs
import com.circadia.app.service.FilterService
import com.circadia.app.ui.DialView
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import java.util.Calendar
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs

    private lateinit var dial: DialView
    private lateinit var liveClock: TextView
    private lateinit var liveKelvin: TextView
    private lateinit var livePhase: TextView
    private lateinit var statusChip: TextView
    private lateinit var protectBar: TextView
    private lateinit var switchMaster: MaterialSwitch
    private lateinit var sliderIntensity: Slider
    private lateinit var switchAutoBright: MaterialSwitch
    private lateinit var switchManual: MaterialSwitch
    private lateinit var manualBox: LinearLayout
    private lateinit var sliderKelvin: Slider
    private lateinit var kelvinValue: TextView
    private lateinit var switchSun: MaterialSwitch
    private lateinit var permOverlay: Button
    private lateinit var permBright: Button
    private lateinit var permNotif: Button
    private lateinit var dawnLabel: TextView
    private lateinit var duskLabel: TextView

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var ticker: Runnable

    private val overlayPerm = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refreshPermissions() }

    private val notifPerm = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshPermissions() }

    private val locationPerm = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) tryResolveLocation()
        refreshPermissions()
    }

    private val serviceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == FilterService.ACTION_REFRESH) updateLive()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        bindViews()
        setupControls()
        refreshPermissions()

        ticker = object : Runnable {
            override fun run() {
                updateLive()
                handler.postDelayed(this, 15_000L)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        handler.post(ticker)
        ContextCompat.registerReceiver(
            this, serviceReceiver,
            IntentFilter(FilterService.ACTION_REFRESH),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        updateLive()
    }

    override fun onStop() {
        handler.removeCallbacks(ticker)
        try {
            unregisterReceiver(serviceReceiver)
        } catch (_: Exception) {
        }
        super.onStop()
    }

    // ─────────────────────────── setup ───────────────────────────

    private fun bindViews() {
        dial = findViewById(R.id.dial)
        liveClock = findViewById(R.id.liveClock)
        liveKelvin = findViewById(R.id.liveKelvin)
        livePhase = findViewById(R.id.livePhase)
        statusChip = findViewById(R.id.statusChip)
        protectBar = findViewById(R.id.protectBar)
        switchMaster = findViewById(R.id.switchMaster)
        sliderIntensity = findViewById(R.id.sliderIntensity)
        switchAutoBright = findViewById(R.id.switchAutoBright)
        switchManual = findViewById(R.id.switchManual)
        manualBox = findViewById(R.id.manualBox)
        sliderKelvin = findViewById(R.id.sliderKelvin)
        kelvinValue = findViewById(R.id.kelvinValue)
        switchSun = findViewById(R.id.switchSun)
        permOverlay = findViewById(R.id.permOverlay)
        permBright = findViewById(R.id.permBright)
        permNotif = findViewById(R.id.permNotif)
        dawnLabel = findViewById(R.id.dawnLabel)
        duskLabel = findViewById(R.id.duskLabel)
    }

    private fun setupControls() {
        // estado inicial
        switchMaster.isChecked = prefs.enabled
        sliderIntensity.value = prefs.intensity * 100f
        switchAutoBright.isChecked = prefs.autoBrightness
        switchManual.isChecked = prefs.manualMode
        manualBox.visibility = if (prefs.manualMode) View.VISIBLE else View.GONE
        sliderKelvin.value = prefs.manualKelvin.toFloat()
        kelvinValue.text = getString(R.string.kelvin_value, prefs.manualKelvin)
        switchSun.isChecked = prefs.useSunSchedule
        updateScheduleLabels()

        switchMaster.setOnCheckedChangeListener { _, checked ->
            prefs.enabled = checked
            if (checked) {
                maybeAskOverlay()
                FilterService.start(this)
            } else {
                FilterService.stop(this)
            }
            updateLive()
        }

        sliderIntensity.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                prefs.intensity = value / 100f
                FilterService.refresh(this)
                updateLive()
            }
        }

        switchAutoBright.setOnCheckedChangeListener { _, checked ->
            prefs.autoBrightness = checked
            if (checked) requestWriteSettings()
            FilterService.refresh(this)
        }

        switchManual.setOnCheckedChangeListener { _, checked ->
            prefs.manualMode = checked
            manualBox.visibility = if (checked) View.VISIBLE else View.GONE
            FilterService.refresh(this)
            updateLive()
        }

        sliderKelvin.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                prefs.manualKelvin = value.roundToInt()
                kelvinValue.text = getString(R.string.kelvin_value, prefs.manualKelvin)
                FilterService.refresh(this)
                updateLive()
            }
        }

        switchSun.setOnCheckedChangeListener { _, checked ->
            prefs.useSunSchedule = checked
            if (checked) {
                maybeAskLocation()
            }
            FilterService.refresh(this)
            updateScheduleLabels()
        }

        permOverlay.setOnClickListener {
            overlayPerm.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }
        permBright.setOnClickListener { requestWriteSettings() }
        permNotif.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33) {
                notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        findViewById<View>(R.id.btnDawn).setOnClickListener {
            prefs.dawnMinutes = (prefs.dawnMinutes + 30) % 1440
            updateScheduleLabels()
            FilterService.refresh(this)
        }
        findViewById<View>(R.id.btnDusk).setOnClickListener {
            prefs.duskMinutes = (prefs.duskMinutes + 30) % 1440
            updateScheduleLabels()
            FilterService.refresh(this)
        }
    }

    // ─────────────────────────── permissões ───────────────────────────

    private fun refreshPermissions() {
        val canOverlay = Settings.canDrawOverlays(this)
        val canWrite = Settings.System.canWrite(this)
        val canNotif = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

        permOverlay.visibility = if (canOverlay) View.GONE else View.VISIBLE
        permBright.visibility = if (!canWrite && prefs.autoBrightness) View.VISIBLE else View.GONE
        permNotif.visibility = if (canNotif) View.GONE else View.VISIBLE

        val allOk = canOverlay && canNotif
        statusChip.text = when {
            !prefs.enabled -> getString(R.string.status_off)
            !allOk -> getString(R.string.status_need_perm)
            else -> getString(R.string.status_on, FilterService.currentKelvin.roundToInt())
        }
        statusChip.setBackgroundResource(
            if (prefs.enabled && allOk) R.drawable.bg_chip_on else R.drawable.bg_chip_off
        )
    }

    private fun maybeAskOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            overlayPerm.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun requestWriteSettings() {
        if (!Settings.System.canWrite(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    private fun maybeAskLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            tryResolveLocation()
        } else {
            locationPerm.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    private fun tryResolveLocation() {
        try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
            val provider = when {
                lm.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER) ->
                    android.location.LocationManager.NETWORK_PROVIDER
                lm.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) ->
                    android.location.LocationManager.GPS_PROVIDER
                else -> null
            } ?: return
            @Suppress("MissingPermission")
            val loc = lm.getLastKnownLocation(provider) ?: return
            prefs.latitude = loc.latitude.toFloat()
            prefs.longitude = loc.longitude.toFloat()
            prefs.lastLocationLabel =
                String.format("%.2f, %.2f", loc.latitude, loc.longitude)
            updateScheduleLabels()
            FilterService.refresh(this)
        } catch (_: Exception) {
        }
    }

    private fun updateScheduleLabels() {
        val (dawn, dusk) = prefs.resolveSchedule(currentMinutes())
        dawnLabel.text = getString(R.string.dawn_at, formatHour(dawn))
        duskLabel.text = getString(R.string.dusk_at, formatHour(dusk))
    }

    // ─────────────────────────── live ───────────────────────────

    private fun currentMinutes(): Double {
        val c = Calendar.getInstance()
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) +
            c.get(Calendar.SECOND) / 60.0
    }

    private fun formatHour(decimal: Double): String {
        val total = ((decimal % 24.0) + 24.0) % 24.0
        val hh = total.toInt()
        val mm = ((total - hh) * 60).roundToInt() % 60
        return String.format("%02d:%02d", hh, mm)
    }

    private fun updateLive() {
        val now = currentMinutes()
        val phase = CircadianCurve.phase(now / 60.0)
        dial.setTime(now, FilterService.currentPhase.takeIf {
            prefs.enabled && FilterService.running
        } ?: if (prefs.manualMode) "Manual" else phase)

        val k = if (prefs.enabled && FilterService.running) {
            FilterService.currentKelvin
        } else {
            val (base, _) = CircadianCurve.at(now)
            val i = prefs.intensity
            if (prefs.manualMode) prefs.manualKelvin.toDouble()
            else CircadianCurve.MAX_KELVIN - (CircadianCurve.MAX_KELVIN - base) * i
        }

        liveClock.text = String.format("%02d:%02d", (now / 60).toInt(), (now % 60).toInt())
        liveKelvin.text = getString(R.string.kelvin_value, k.roundToInt())
        livePhase.text = if (prefs.manualMode) "Manual" else phase

        val protect = CircadianCurve.melatoninProtection(k).roundToInt()
        protectBar.text = getString(R.string.protect_value, protect)
        protectBar.setTextColor(CircadianCurve.kelvinToColor(k))

        switchMaster.isChecked = prefs.enabled
        refreshPermissions()
        updateScheduleLabels()
    }
}
