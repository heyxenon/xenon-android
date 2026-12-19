package dev.xenon.tools.location

import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import dev.xenon.devices.failure
import dev.xenon.permissions.locationNeeds
import dev.xenon.tools.Tool
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import org.json.JSONObject

// WhereAmI takes the phone's location now, with its place name when the geocoder knows it.
// The side build asks for location all the time, as it mostly runs with xenon
// in the background; the play build's works while xenon is in use.
class WhereAmI(private val context: Context) : Tool {
    override val name = "where_am_i"
    override val needs = locationNeeds()

    // The location and its place name share one deadline, so the model waits 15 seconds at most.
    override fun run(args: JSONObject): JSONObject {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(LIMIT_SECONDS)
        val location = locate(deadline)
        val found = JSONObject()
            .put("latitude", location.latitude)
            .put("longitude", location.longitude)
            .put("accuracy_meters", location.accuracy.toInt())
        place(location, deadline)?.let { found.put("place", it) }
        return found
    }

    // The fused provider is quickest and from Android 12; else the network's, else GPS.
    @Suppress("MissingPermission") // the gate has checked it
    private fun locate(deadline: Long): Location {
        val locations = context.getSystemService(LocationManager::class.java)
        val provider =
            listOf(
                LocationManager.FUSED_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.GPS_PROVIDER
            )
                .firstOrNull { locations.isProviderEnabled(it) }
                ?: throw failure("tools.location_off")
        val found = CompletableFuture<Location?>()
        val cancel = CancellationSignal()
        LocationManagerCompat.getCurrentLocation(
            locations,
            provider,
            cancel,
            ContextCompat.getMainExecutor(context)
        ) { found.complete(it) }
        val location = try {
            found.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)
        } catch (_: TimeoutException) {
            null
        } finally {
            cancel.cancel()
        }
        return location ?: throw failure("tools.location_timeout", "seconds" to "$LIMIT_SECONDS")
    }

    // place names the spot, as in "Brigade Road, Bengaluru, India"; it needs the network, so it may not
    // come in time, and then the answer goes without it.
    private fun place(location: Location, deadline: Long): String? {
        if (!Geocoder.isPresent()) return null
        val naming = CompletableFuture.supplyAsync {
            // the listener form needs Android 13; this runs off the main thread
            @Suppress("DEPRECATION")
            runCatching {
                Geocoder(context).getFromLocation(location.latitude, location.longitude, 1)
                    ?.firstOrNull()
            }.getOrNull()
        }
        val address = try {
            naming.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)
        } catch (_: TimeoutException) {
            null
        } ?: return null
        return listOfNotNull(address.featureName, address.locality, address.countryName)
            .distinct().joinToString(
                ", "
            ).ifEmpty { null }
    }

    private companion object {
        const val LIMIT_SECONDS = 15L
    }
}
