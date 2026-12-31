package de.goork.songflip.core.analytics

import android.content.Context
import android.telephony.TelephonyManager
import de.goork.songflip.core.cache.AndroidSharedPreferencesCacheStorage
import de.goork.songflip.core.util.SongFlipLogger
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

actual fun getIso8601Timestamp(): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return sdf.format(Date())
}

actual fun generateRandomSessionId(): String {
    return UUID.randomUUID().toString()
}

private fun normalizeIso2Country(raw: String?): String? {
    val trimmed = raw?.trim()?.uppercase(Locale.ROOT) ?: return null
    return if (trimmed.length == 2 && trimmed.all { it in 'A'..'Z' }) trimmed else null
}

internal fun resolveSystemCountryCode(
    simCountryIso: String?,
    networkCountryIso: String?,
    isCdma: Boolean,
    localeCountry: String?,
    fallback: String = "DE"
): String {
    return normalizeIso2Country(simCountryIso)
        ?: (if (!isCdma) normalizeIso2Country(networkCountryIso) else null)
        ?: normalizeIso2Country(localeCountry)
        ?: fallback
}

actual fun getSystemCountryCode(): String {
    val ctx = AndroidSharedPreferencesCacheStorage.getApplicationContextOrNull()
    var simIso: String? = null
    var netIso: String? = null
    var isCdma = false
    if (ctx != null) {
        try {
            val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            if (tm != null) {
                simIso = tm.simCountryIso
                netIso = tm.networkCountryIso
                isCdma = tm.phoneType == TelephonyManager.PHONE_TYPE_CDMA
            }
        } catch (t: Throwable) {
            SongFlipLogger.w("PlatformUtils", "Failed to read TelephonyManager country ISO, falling back to Locale", t)
        }
    }
    return resolveSystemCountryCode(
        simCountryIso = simIso,
        networkCountryIso = netIso,
        isCdma = isCdma,
        localeCountry = Locale.getDefault().country,
        fallback = "DE"
    )
}

