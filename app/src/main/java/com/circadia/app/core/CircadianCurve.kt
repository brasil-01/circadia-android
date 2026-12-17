package com.circadia.app.core

import android.graphics.Color
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Núcleo circadiano do Circadia.
 * Curva hora → temperatura de cor (Kelvin) + brilho (%), a mesma
 * calibrada no protótipo web (app.js) — do branco-azulado do meio-dia
 * ao âmbar de vela da madrugada.
 */
object CircadianCurve {

    data class Pt(val hour: Double, val kelvin: Double, val brightness: Double)

    /** [hora, Kelvin, brilho%] — 0h às 24h */
    private val KF = listOf(
        Pt(0.0, 1800.0, 46.0),
        Pt(5.0, 1800.0, 46.0),
        Pt(6.0, 2200.0, 56.0),
        Pt(7.0, 3000.0, 70.0),
        Pt(8.0, 4200.0, 84.0),
        Pt(10.0, 5600.0, 100.0),
        Pt(13.0, 6200.0, 100.0),
        Pt(16.0, 5600.0, 96.0),
        Pt(18.0, 4200.0, 86.0),
        Pt(19.5, 3200.0, 76.0),
        Pt(21.0, 2600.0, 62.0),
        Pt(22.0, 2100.0, 54.0),
        Pt(23.0, 1900.0, 49.0),
        Pt(24.0, 1800.0, 46.0)
    )

    const val MIN_KELVIN = 1800.0
    const val MAX_KELVIN = 6500.0

    /** Amostra a curva em [minutes] (0..1440). Retorna (kelvin, brilho%). */
    fun at(minutes: Double): Pair<Double, Double> {
        val h = ((minutes % 1440.0) + 1440.0) % 1440.0 / 60.0
        var i = 0
        while (i < KF.size - 2 && h >= KF[i + 1].hour) i++
        val a = KF[i]
        val b = KF[i + 1]
        val f = if (b.hour - a.hour == 0.0) 0.0 else (h - a.hour) / (b.hour - a.hour)
        val kelvin = a.kelvin + (b.kelvin - a.kelvin) * f
        val bright = a.brightness + (b.brightness - a.brightness) * f
        return kelvin to bright
    }

    /** Fase do dia em português, igual ao site. */
    fun phase(hour: Double): String = when {
        hour < 5.0 -> "Madrugada"
        hour < 7.5 -> "Amanhecer"
        hour < 11.5 -> "Manhã"
        hour < 14.5 -> "Meio-dia"
        hour < 17.0 -> "Tarde"
        hour < 19.5 -> "Entardecer"
        hour < 22.0 -> "Noite"
        else -> "Sono profundo"
    }

    /** Opacidade do tint (0 = dia pleno, ~0.82 = madrugada profunda). */
    fun tintOpacity(kelvin: Double): Double =
        min(0.82, max(0.0, (5600.0 - kelvin) / (5600.0 - MIN_KELVIN)) * 0.82)

    /** % de proteção contra a supressão de melatonina (0..100). */
    fun melatoninProtection(kelvin: Double): Double =
        min(100.0, max(0.0, (MAX_KELVIN - kelvin) / (MAX_KELVIN - MIN_KELVIN)) * 100.0)

    /**
     * Kelvin → RGB (aproximação de corpo negro, Tanner Helland —
     * a mesma do protótipo web). Retorna um color int ARGB.
     */
    fun kelvinToColor(kelvin: Double, alpha: Int = 255): Int {
        val t = min(12000.0, max(1500.0, kelvin)) / 100.0
        var r: Double
        var g: Double
        var b: Double
        if (t <= 66.0) {
            r = 255.0
            g = 99.4708025861 * ln(t) - 161.1195681661
            b = if (t <= 19.0) 0.0 else 138.5177312231 * ln(t - 10.0) - 305.0447927307
        } else {
            r = 329.698727446 * (t - 60.0).pow(-0.1332047592)
            g = 288.1221695283 * (t - 60.0).pow(-0.0755148492)
            b = 255.0
        }
        val ri = min(255.0, max(0.0, r)).toInt()
        val gi = min(255.0, max(0.0, g)).toInt()
        val bi = min(255.0, max(0.0, b)).toInt()
        return Color.argb(alpha, ri, gi, bi)
    }

    fun kelvinToHex(kelvin: Double): String {
        val c = kelvinToColor(kelvin)
        return String.format("#%06X", 0xFFFFFF and c)
    }
}
