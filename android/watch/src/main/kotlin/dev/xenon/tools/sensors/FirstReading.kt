package dev.xenon.tools.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

private const val READING_WAIT_S = 15L

// firstReading waits for the first reading of the sensor that accept takes.
// what names the sensor for errors, as in "heart rate sensor".
fun Context.firstReading(what: String, type: Int, accept: (Float) -> Boolean = { true }): Float {
    val sensors = getSystemService(SensorManager::class.java)
    val sensor = sensors.getDefaultSensor(type) ?: error("This watch has no $what.")
    val reading = CompletableFuture<Float>()
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (accept(event.values[0])) reading.complete(event.values[0])
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
    }
    sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    try {
        return reading.get(READING_WAIT_S, TimeUnit.SECONDS)
    } catch (_: TimeoutException) {
        error("The $what gave no reading in $READING_WAIT_S seconds.")
    } finally {
        sensors.unregisterListener(listener)
    }
}
