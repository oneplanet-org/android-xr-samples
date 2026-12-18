package com.example.oneplanetandroidxrsample261220xrealaurapackcontrol

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.util.Log

private fun jaType(type: Int): String = when (type) {
    Sensor.TYPE_ACCELEROMETER -> "加速度"
    Sensor.TYPE_GYROSCOPE -> "ジャイロ"
    Sensor.TYPE_GAME_ROTATION_VECTOR -> "傾き(ゲーム用)"
    Sensor.TYPE_ROTATION_VECTOR -> "傾き(方位つき)"
    Sensor.TYPE_GRAVITY -> "重力"
    Sensor.TYPE_LINEAR_ACCELERATION -> "加速度(重力除く)"
    Sensor.TYPE_MAGNETIC_FIELD -> "地磁気"
    Sensor.TYPE_PROXIMITY -> "近接"
    Sensor.TYPE_LIGHT -> "明るさ"
    else -> "その他($type)"
}

fun listSensors(context: Context): List<String> {
    val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val lines = sm.getSensorList(Sensor.TYPE_ALL)
        .filter { !it.isWakeUpSensor }
        .sortedBy { it.type }
        .map { "${jaType(it.type)}：${it.name.trim()}" }
    lines.forEach { Log.d("SensorLister", it) }
    return if (lines.isEmpty()) listOf("(センサーが見えません)") else lines
}