package com.bestassistant.skills.places

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import android.util.Log
import com.bestassistant.language.AppLanguage
import com.bestassistant.weather.DeviceLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** The address of where the phone is. */
fun interface Whereabouts {
    suspend fun find(): Found

    sealed interface Found {
        data object NoFix : Found

        /** It's known where the phone is, but not what's there (offline, or the middle of nowhere). */
        data object NoAddress : Found

        /** [rough]: the fix is too inexact to name the street. */
        data class At(val address: ShortAddress, val rough: Boolean) : Found
    }
}

/** [short] is how people say it ("Ermou 12, Athens"), [full] as it's written on an envelope. */
data class ShortAddress(val short: String, val full: String?) {

    companion object {
        /**
         * From the parts of an address; null when they name nothing. [line] keeps the country's own
         * order of street and number, so the street is taken from there.
         */
        fun of(line: String?, street: String?, number: String?, area: String?, city: String?, country: String?, rough: Boolean): ShortAddress? {
            val first = line?.substringBefore(',')?.trim()
            val named = first?.takeIf { street != null && street in it } ?: listOfNotNull(street, number).joinToString(" ").ifEmpty { null }
            val parts = listOfNotNull(if (rough) null else named, area.takeIf { rough || named == null }, city).distinct().ifEmpty { listOfNotNull(country) }
            return if (parts.isEmpty()) null else ShortAddress(parts.joinToString(", "), line.takeIf { !rough })
        }
    }
}

/**
 * From the phone's location and Android's own address lookup, which the phone's maker or Google
 * provides: it is the one that gets to see the location, and only when this is asked.
 */
class PhoneWhereabouts(private val context: () -> Context, private val location: () -> DeviceLocation) : Whereabouts {

    override suspend fun find(): Whereabouts.Found {
        val here = location().precise() ?: return Whereabouts.Found.NoFix
        val address = withTimeoutOrNull(TIMEOUT_MS) { lookUp(here) } ?: return Whereabouts.Found.NoAddress
        val rough = !here.hasAccuracy() || here.accuracy > STREET_METERS
        val found = ShortAddress.of(
            line = address.getAddressLine(0),
            street = address.thoroughfare,
            number = address.subThoroughfare,
            area = address.subLocality,
            city = address.locality ?: address.subAdminArea ?: address.adminArea,
            country = address.countryName,
            rough = rough,
        ) ?: return Whereabouts.Found.NoAddress
        return Whereabouts.Found.At(found, rough)
    }

    private suspend fun lookUp(here: Location): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context(), AppLanguage.locale)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            runCatching { geocoder.getFromLocation(here.latitude, here.longitude, 1)?.firstOrNull() }
                .onFailure { Log.w(TAG, "No address", it) }.getOrNull()
        }
        return suspendCancellableCoroutine { continuation ->
            geocoder.getFromLocation(here.latitude, here.longitude, 1, object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) = continuation.resume(addresses.firstOrNull())
                override fun onError(errorMessage: String?) {
                    Log.w(TAG, "No address: $errorMessage")
                    continuation.resume(null)
                }
            })
        }
    }

    private companion object {
        const val TAG = "Whereabouts"
        const val TIMEOUT_MS = 6_000L

        /** A fix less exact than this could be on the next street. */
        const val STREET_METERS = 100f
    }
}
