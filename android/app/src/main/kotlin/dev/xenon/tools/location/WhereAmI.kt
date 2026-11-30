package dev.xenon.tools.location

import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import dev.xenon.permissions.locationAlways
import dev.xenon.tools.Tool
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import org.json.JSONObject

// WhereAmI takes the phone's location now, with its place name when the geocoder knows it.
// It needs location all the time, as it mostly runs with xenon in the background.
class WhereAmI(private val context: Context) : Tool {
    override val name = "where_am_i"
    override val needs = locationAlways()

    override fun run(args: JSONObject): JSONObject {
        val location = locate()
        val found = JSONObject()
            .put("latitude", location.latitude)
            .put("longitude", location.longitude)
            .put("accuracy_meters", location.accuracy.toInt())
        place(location)?.let { found.put("place", it) }
        return found
    }

    // The fused provider is quickest and from Android 12; else the network's, else GPS.
    @Suppress("MissingPermission") // the gate has checked it
    private fun locate(): Location {
        val locations = context.getSystemService(LocationManager::class.java)
        if (!LocationManagerCompat.isLocationEnabled(locations)) error("Location is off on this phone.")
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { locations.isProviderEnabled(it) } ?: error("Location is off on this phone.")
        val found = CompletableFuture<Location?>()
        val cancel = CancellationSignal()
        LocationManagerCompat.getCurrentLocation(locations, provider, cancel, ContextCompat.getMainExecutor(context)) { found.complete(it) }
        val location = try {
            found.get(LIMIT_SECONDS, TimeUnit.SECONDS)
        } catch (_: TimeoutException) {
            null
        } finally {
            cancel.cancel()
        }
        return location ?: error("The phone couldn't find where it is within $LIMIT_SECONDS seconds.")
    }

    // place names the spot, as in "Brigade Road, Bengaluru, India"; it needs the network, so it may not come.
    private fun place(location: Location): String? {
        if (!Geocoder.isPresent()) return null
        @Suppress("DEPRECATION") // the listener form needs Android 13; this runs on a tool's own thread
        val address = runCatching { Geocoder(context).getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull() }.getOrNull() ?: return null
        return listOfNotNull(address.featureName, address.locality, address.countryName).distinct().joinToString(", ").ifEmpty { null }
    }

    private companion object {
        const val LIMIT_SECONDS = 15L
    }
}
