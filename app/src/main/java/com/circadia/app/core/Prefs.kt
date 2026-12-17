package com.circadia.app.core

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Preferências do Circadia (SharedPreferences tipadas).
 */
class Prefs(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("circadia", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp.getBoolean(KEY_ENABLED, false)
        set(v) = sp.edit { putBoolean(KEY_ENABLED, v) }

    /** Força do filtro 0..1 (intensidade global). */
    var intensity: Float
        get() = sp.getFloat(KEY_INTENSITY, 1f)
        set(v) = sp.edit { putFloat(KEY_INTENSITY, v.coerceIn(0f, 1f)) }

    /** Modo manual: ignora a curva e fixa o Kelvin escolhido. */
    var manualMode: Boolean
        get() = sp.getBoolean(KEY_MANUAL, false)
        set(v) = sp.edit { putBoolean(KEY_MANUAL, v) }

    var manualKelvin: Int
        get() = sp.getInt(KEY_MANUAL_K, 3400)
        set(v) = sp.edit { putInt(KEY_MANUAL_K, v.coerceIn(1800, 6500)) }

    /** Ajustar o brilho da tela junto com a cor. */
    var autoBrightness: Boolean
        get() = sp.getBoolean(KEY_AUTO_BRIGHT, false)
        set(v) = sp.edit { putBoolean(KEY_AUTO_BRIGHT, v) }

    /** Escurecer ainda mais à noite (filtro de sombra). */
    var nightDim: Boolean
        get() = sp.getBoolean(KEY_NIGHT_DIM, true)
        set(v) = sp.edit { putBoolean(KEY_NIGHT_DIM, v) }

    /** Usar o sol real da localização (senão, os horários manuais). */
    var useSunSchedule: Boolean
        get() = sp.getBoolean(KEY_USE_SUN, true)
        set(v) = sp.edit { putBoolean(KEY_USE_SUN, v) }

    /** Horários manuais (minutos desde 00:00) — fallback do modo sol. */
    var dawnMinutes: Int
        get() = sp.getInt(KEY_DAWN, 6 * 60)
        set(v) = sp.edit { putInt(KEY_DAWN, v.coerceIn(0, 1439)) }

    var duskMinutes: Int
        get() = sp.getInt(KEY_DUSK, 18 * 60)
        set(v) = sp.edit { putInt(KEY_DUSK, v.coerceIn(0, 1439)) }

    var latitude: Float
        get() = sp.getFloat(KEY_LAT, Float.NaN)
        set(v) = sp.edit { putFloat(KEY_LAT, v) }

    var longitude: Float
        get() = sp.getFloat(KEY_LON, Float.NaN)
        set(v) = sp.edit { putFloat(KEY_LON, v) }

    var lastLocationLabel: String
        get() = sp.getString(KEY_LOC_LABEL, "") ?: ""
        set(v) = sp.edit { putString(KEY_LOC_LABEL, v) }

    /**
     * Aplica o offset da curva conforme o nascer/pôr do sol do dia.
     * A curva base assume nascer às 06:00 e pôr às 18:00; se o sol real
     * difere, deslocamos as amostras para casar com o horário real.
     */
    fun resolveSchedule(nowMinutes: Double): Pair<Double, Double> {
        val fallback: Pair<Double, Double> = dawnMinutes.toDouble() to duskMinutes.toDouble()
        if (!useSunSchedule) return fallback
        val lat = latitude
        val lon = longitude
        if (lat.isNaN() || lon.isNaN()) return fallback
        return try {
            val t = Sun.times(lat.toDouble(), lon.toDouble(), System.currentTimeMillis())
            if (t == null) fallback
            else {
                val rise = (t.sunrise * 60.0)
                val set = (t.sunset * 60.0)
                rise to set
            }
        } catch (_: Exception) {
            fallback
        }
    }

    companion object {
        private const val KEY_ENABLED = "enabled"
        private const val KEY_INTENSITY = "intensity"
        private const val KEY_MANUAL = "manual"
        private const val KEY_MANUAL_K = "manual_kelvin"
        private const val KEY_AUTO_BRIGHT = "auto_brightness"
        private const val KEY_NIGHT_DIM = "night_dim"
        private const val KEY_USE_SUN = "use_sun"
        private const val KEY_DAWN = "dawn"
        private const val KEY_DUSK = "dusk"
        private const val KEY_LAT = "lat"
        private const val KEY_LON = "lon"
        private const val KEY_LOC_LABEL = "loc_label"
    }
}
