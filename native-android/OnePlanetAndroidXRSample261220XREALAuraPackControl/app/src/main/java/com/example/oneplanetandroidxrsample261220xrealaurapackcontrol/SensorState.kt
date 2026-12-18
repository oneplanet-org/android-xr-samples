package com.example.oneplanetandroidxrsample261220xrealaurapackcontrol

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class SensorState : SensorEventListener {
    var hasRotation by mutableStateOf(true)
    var count by mutableIntStateOf(0)

    // 傾き(度)
    var pitch by mutableFloatStateOf(0f)
    var roll by mutableFloatStateOf(0f)
    var yaw by mutableFloatStateOf(0f)

    // ジャイロ(rad/s)
    var gx by mutableFloatStateOf(0f)
    var gy by mutableFloatStateOf(0f)
    var gz by mutableFloatStateOf(0f)

    // 加速度(m/s²)
    var ax by mutableFloatStateOf(0f)
    var ay by mutableFloatStateOf(0f)
    var az by mutableFloatStateOf(0f)

    private var sm: SensorManager? = null
    private val rot = FloatArray(9)
    private val ori = FloatArray(3)

    fun start(context: Context) {
        val m = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        sm = m
        hasRotation = m.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) != null
        listOf(
            Sensor.TYPE_GAME_ROTATION_VECTOR,
            Sensor.TYPE_GYROSCOPE,
            Sensor.TYPE_ACCELEROMETER,
        ).forEach { type ->
            m.getDefaultSensor(type)?.let {
                m.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
        }
    }

    fun stop() {
        sm?.unregisterListener(this)
    }

    override fun onSensorChanged(e: SensorEvent) {
        when (e.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rot, e.values)
                SensorManager.getOrientation(rot, ori) // [0]=yaw [1]=pitch [2]=roll (rad)
                yaw = Math.toDegrees(ori[0].toDouble()).toFloat()
                pitch = Math.toDegrees(ori[1].toDouble()).toFloat()
                roll = Math.toDegrees(ori[2].toDouble()).toFloat()
                count++
            }
            Sensor.TYPE_GYROSCOPE -> { gx = e.values[0]; gy = e.values[1]; gz = e.values[2] }
            Sensor.TYPE_ACCELEROMETER -> { ax = e.values[0]; ay = e.values[1]; az = e.values[2] }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}