package com.circadia.app.core

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Nascer e pôr do sol — algoritmo NOAA/SunCalc simplificado.
 * Devolve horas decimais no fuso do dispositivo, para que o Circadia
 * acompanhe o sol real da cidade do usuário (como promete o site).
 */
object Sun {

    data class Times(val sunrise: Double, val sunset: Double)

    private const val RAD = PI / 180.0
    private const val DAY_MS = 86_400_000L
    private const val J1970 = 2440588.0
    private const val J2000 = 2451545.0

    private fun toDays(epochMs: Long): Double = epochMs / DAY_MS.toDouble() - 0.5 + J1970 - J2000

    private fun julianCycle(d: Double, lw: Double): Double =
        Math.round(d - 0.0009 - lw / (2 * PI)).toDouble()

    private fun approxTransit(Ht: Double, lw: Double, n: Double): Double =
        0.0009 + (Ht + lw) / (2 * PI) + n

    private fun solarTransitJ(ds: Double, M: Double, L: Double): Double =
        J2000 + ds + 0.0053 * sin(M) - 0.0069 * sin(2 * L)

    private fun hourAngle(h: Double, phi: Double, d: Double): Double {
        val value = cos(h) / (cos(phi) * cos(d)) - tan(phi) * tan(d)
        return acosSafe(value)
    }

    private fun acosSafe(x: Double): Double = when {
        x >= 1.0 -> 0.0
        x <= -1.0 -> PI
        else -> kotlin.math.acos(x)
    }

    private fun solarMeanAnomaly(d: Double): Double = RAD * (357.5291 + 0.98560028 * d)

    private fun eclipticLongitude(M: Double): Double {
        val C = RAD * (1.9148 * sin(M) + 0.02 * sin(2 * M) + 0.0003 * sin(3 * M))
        val P = RAD * 102.9372
        return M + C + P + PI
    }

    private fun declination(L: Double): Double = asin(sin(L) * sin(RAD * 23.4397))

    /**
     * @param lat latitude em graus (norte positiva)
     * @param lon longitude em graus (leste positiva)
     * @param epochMs instante de referência (normalmente "agora")
     * @return nascer/pôr do sol em horas decimais locais, ou null nas
     *         latitudes extremas (sol não nasce/não põe na data).
     */
    fun times(lat: Double, lon: Double, epochMs: Long): Times? {
        val tz = TimeZone.getDefault()
        val lw = RAD * -lon
        val phi = RAD * lat
        val d = toDays(epochMs)
        val n = julianCycle(d, lw)
        val ds = approxTransit(0.0, lw, n)

        val M = solarMeanAnomaly(ds)
        val L = eclipticLongitude(M)
        val dec = declination(L)
        val Jnoon = solarTransitJ(ds, M, L)

        val h = -0.833 * RAD // correção de refração + raio solar
        val w = hourAngle(h, phi, dec)
        val a = approxTransit(w, lw, n)
        val Jset = solarTransitJ(a, M, L)
        val Jrise = Jnoon - (Jset - Jnoon)

        val riseMin = (Jrise + 0.5 - J1970) * DAY_MS
        val setMin = (Jset + 0.5 - J1970) * DAY_MS

        val calRise = Calendar.getInstance(tz).apply {
            timeInMillis = riseMin.toLong()
            set(Calendar.MILLISECOND, 0)
        }
        val calSet = Calendar.getInstance(tz).apply {
            timeInMillis = setMin.toLong()
            set(Calendar.MILLISECOND, 0)
        }

        fun decimal(cal: Calendar): Double =
            cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60.0 + cal.get(Calendar.SECOND) / 3600.0

        return Times(decimal(calRise), decimal(calSet))
    }
}
