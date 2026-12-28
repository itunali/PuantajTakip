package com.puantajtakip.app.location

import com.puantajtakip.app.data.settings.VerificationMode
import com.puantajtakip.app.data.settings.WorkplaceSettings
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class VerificationSnapshot(
    val currentLatitude: Double? = null,
    val currentLongitude: Double? = null,
    val accuracyMeters: Float? = null,
    val distanceMeters: Double? = null,
    val isWithinGpsRadius: Boolean = false,
    val connectedWifiSsid: String? = null,
    val isWifiMatched: Boolean = false,
    val isAllowed: Boolean = false,
    val matchedMethodLabel: String = "",
    val matchedDetail: String = "",
    val statusMessageTr: String = "Konum ve Wi-Fi durumu kontrol ediliyor...",
    val hasLocationPermission: Boolean = false,
    val isLocationEnabled: Boolean = true,
    val isWorkplaceConfigured: Boolean = false
)

object WorkplaceVerifier {

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /**
     * Computes great-circle distance in meters using the Haversine formula.
     */
    fun haversineDistanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = sin(dLat / 2).pow(2) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2).pow(2)
        val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_METERS * c
    }

    /**
     * Cleans Android's WifiInfo.ssid value (removes surrounding quotes and rejects <unknown ssid>).
     */
    fun normalizeSsid(rawSsid: String?): String? {
        if (rawSsid.isNullOrBlank()) return null
        val cleaned = rawSsid.trim().removeSurrounding("\"").trim()
        if (cleaned.isEmpty() || cleaned.equals("<unknown ssid>", ignoreCase = true)) {
            return null
        }
        return cleaned
    }

    fun evaluate(
        settings: WorkplaceSettings,
        currentLat: Double?,
        currentLon: Double?,
        accuracyMeters: Float?,
        rawWifiSsid: String?,
        hasLocationPermission: Boolean,
        isLocationEnabled: Boolean
    ): VerificationSnapshot {
        val normalizedSsid = normalizeSsid(rawWifiSsid)
        val distance = if (
            currentLat != null &&
            currentLon != null &&
            settings.officeLatitude != null &&
            settings.officeLongitude != null
        ) {
            haversineDistanceMeters(
                lat1 = currentLat,
                lon1 = currentLon,
                lat2 = settings.officeLatitude,
                lon2 = settings.officeLongitude
            )
        } else {
            null
        }

        val gpsOk = distance != null && distance <= settings.effectiveRadiusMeters
        val wifiOk = normalizedSsid != null && settings.parsedWifiSsids.any { allowed ->
            allowed.equals(normalizedSsid, ignoreCase = true)
        }

        val configured = settings.isWorkplaceConfiguredForMode
        val isAllowed = if (!configured) {
            false
        } else {
            when (settings.verificationMode) {
                VerificationMode.GPS_OR_WIFI -> gpsOk || wifiOk
                VerificationMode.GPS_ONLY -> gpsOk
                VerificationMode.WIFI_ONLY -> wifiOk
                VerificationMode.GPS_AND_WIFI -> gpsOk && wifiOk
            }
        }

        val matchedMethod = when {
            gpsOk && wifiOk -> "GPS + Wi-Fi"
            gpsOk -> "GPS"
            wifiOk -> "Wi-Fi"
            else -> ""
        }

        val matchedDetail = buildList {
            if (gpsOk) {
                add("GPS (${distance.roundToInt()} m)")
            }
            if (wifiOk) {
                add("Wi-Fi: $normalizedSsid")
            }
        }.joinToString(" + ")

        val statusMessage = buildStatusMessage(
            settings = settings,
            configured = configured,
            hasLocationPermission = hasLocationPermission,
            isLocationEnabled = isLocationEnabled,
            isAllowed = isAllowed,
            gpsOk = gpsOk,
            wifiOk = wifiOk,
            distance = distance,
            normalizedSsid = normalizedSsid,
            matchedDetail = matchedDetail
        )

        return VerificationSnapshot(
            currentLatitude = currentLat,
            currentLongitude = currentLon,
            accuracyMeters = accuracyMeters,
            distanceMeters = distance,
            isWithinGpsRadius = gpsOk,
            connectedWifiSsid = normalizedSsid,
            isWifiMatched = wifiOk,
            isAllowed = isAllowed,
            matchedMethodLabel = matchedMethod,
            matchedDetail = matchedDetail,
            statusMessageTr = statusMessage,
            hasLocationPermission = hasLocationPermission,
            isLocationEnabled = isLocationEnabled,
            isWorkplaceConfigured = configured
        )
    }

    private fun buildStatusMessage(
        settings: WorkplaceSettings,
        configured: Boolean,
        hasLocationPermission: Boolean,
        isLocationEnabled: Boolean,
        isAllowed: Boolean,
        gpsOk: Boolean,
        wifiOk: Boolean,
        distance: Double?,
        normalizedSsid: String?,
        matchedDetail: String
    ): String {
        if (!configured) {
            return "Yönetici sekmesinden işyeri GPS konumunu veya Wi-Fi ağını tanımlayın."
        }
        if (!hasLocationPermission) {
            return "GPS ve Wi-Fi doğrulaması için konum izni gerekli."
        }
        if (!isLocationEnabled) {
            return "Cihazın Konum (GPS) servisi kapalı. Lütfen konumu açın."
        }
        if (isAllowed) {
            return "Doğrulandı: $matchedDetail"
        }

        return when (settings.verificationMode) {
            VerificationMode.GPS_ONLY -> {
                if (distance == null) {
                    "GPS konumu alınamadı. Yenile düğmesine dokunun."
                } else {
                    "İşyeri alanının dışındasınız (${distance.roundToInt()} m / izin: ${settings.effectiveRadiusMeters.roundToInt()} m)."
                }
            }

            VerificationMode.WIFI_ONLY -> {
                if (normalizedSsid == null) {
                    "İşyeri Wi-Fi ağına bağlı değilsiniz."
                } else {
                    "Bağlı ağ ($normalizedSsid) işyeri Wi-Fi listesinde değil."
                }
            }

            VerificationMode.GPS_AND_WIFI -> {
                val missing = buildList {
                    if (!gpsOk) {
                        add(
                            if (distance != null) "GPS (${distance.roundToInt()} m)"
                            else "GPS konumu"
                        )
                    }
                    if (!wifiOk) {
                        add("işyeri Wi-Fi")
                    }
                }.joinToString(" ve ")
                "Hem GPS hem Wi-Fi gerekli. Eksik: $missing."
            }

            VerificationMode.GPS_OR_WIFI -> {
                val distText = distance?.let { "GPS uzaklığı: ${it.roundToInt()} m" } ?: "GPS alınamadı"
                val wifiText = normalizedSsid?.let { "Wi-Fi: $it" } ?: "Wi-Fi bağlı değil"
                "İşyeri alanı doğrulanamadı ($distText, $wifiText)."
            }
        }
    }
}
