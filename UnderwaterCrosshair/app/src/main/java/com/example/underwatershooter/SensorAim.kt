package com.example.underwatershooter

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI

data class AimDelta(
    val dx: Float = 0f,
    val dy: Float = 0f,
    val azimuthDeg: Float = 0f
)

@Composable
fun rememberGyroCompassAim(): State<AimDelta> {
    val context = LocalContext.current
    val aimState = remember { mutableStateOf(AimDelta()) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gyroSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

        val rotationMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)
        var lastAzimuthDeg: Float? = null
        var lastGyroTimeNs: Long? = null

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_GYROSCOPE -> {
                        val now = event.timestamp
                        val prev = lastGyroTimeNs
                        lastGyroTimeNs = now
                        if (prev != null && now > prev) {
                            val dt = (now - prev) / 1_000_000_000f
                            val sensitivity = 900f
                            val dX = -event.values[1] * dt * sensitivity
                            val dY = -event.values[0] * dt * sensitivity

                            aimState.value = aimState.value.copy(
                                dx = aimState.value.dx + dX,
                                dy = aimState.value.dy + dY
                            )
                        }
                    }

                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                        SensorManager.getOrientation(rotationMatrix, orientationAngles)
                        val azimuth = ((orientationAngles[0] * 180.0 / PI) + 360.0) % 360.0
                        val azimuthFloat = azimuth.toFloat()

                        val prevAz = lastAzimuthDeg
                        lastAzimuthDeg = azimuthFloat

                        if (prevAz != null) {
                            var diff = azimuthFloat - prevAz
                            if (diff > 180f) diff -= 360f
                            if (diff < -180f) diff += 360f

                            aimState.value = aimState.value.copy(
                                dx = aimState.value.dx + diff * 6f,
                                azimuthDeg = azimuthFloat
                            )
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        gyroSensor?.let {
            sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
        }
        rotationSensor?.let {
            sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
        }

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    return aimState
}
