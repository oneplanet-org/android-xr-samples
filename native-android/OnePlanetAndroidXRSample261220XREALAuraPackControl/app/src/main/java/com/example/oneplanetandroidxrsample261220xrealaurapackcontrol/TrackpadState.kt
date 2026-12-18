package com.example.oneplanetandroidxrsample261220xrealaurapackcontrol

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class TrackpadState {
    var action by mutableStateOf("-")
    var source by mutableStateOf("-")
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
    var dx by mutableFloatStateOf(0f)
    var dy by mutableFloatStateOf(0f)
    var scrollX by mutableFloatStateOf(0f)
    var scrollY by mutableFloatStateOf(0f)
    var buttons by mutableIntStateOf(0)
    var pointers by mutableIntStateOf(0)
    var tapCount by mutableIntStateOf(0)

    // 仮想カーソル(dx,dyの累積)。将来Duckの回転・移動に使える
    var cursorX by mutableFloatStateOf(0f)
    var cursorY by mutableFloatStateOf(0f)

    val sensors = mutableStateListOf<String>()

    val log = mutableStateListOf<String>()

    val imu = SensorState()

    private var lastX = 0f
    private var lastY = 0f
    private var hasLast = false

    fun record(e: MotionEvent) {
        val act = e.actionMasked
        action = jaAction(act)
        source = sourceName(e)
        pointers = e.pointerCount
        buttons = e.buttonState
        scrollX = e.getAxisValue(MotionEvent.AXIS_HSCROLL)
        scrollY = e.getAxisValue(MotionEvent.AXIS_VSCROLL)

        // キャプチャ時(SOURCE_TOUCHPAD/相対)はx,yがそのままdelta、通常時は座標差分
        val captured = e.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE) ||
                (e.isFromSource(InputDevice.SOURCE_TOUCHPAD) && !e.isFromSource(InputDevice.SOURCE_TOUCHSCREEN) && e.device?.motionRanges?.isEmpty() == true)
        if (captured) {
            dx = e.x; dy = e.y
        } else {
            dx = if (hasLast && act != MotionEvent.ACTION_DOWN) e.x - lastX else 0f
            dy = if (hasLast && act != MotionEvent.ACTION_DOWN) e.y - lastY else 0f
            lastX = e.x; lastY = e.y; hasLast = true
        }
        x = e.x; y = e.y
        cursorX = (cursorX + dx).coerceIn(-500f, 500f)
        cursorY = (cursorY + dy).coerceIn(-300f, 300f)

        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_BUTTON_RELEASE) tapCount++
        if (act == MotionEvent.ACTION_UP) hasLast = false

        if (act != MotionEvent.ACTION_MOVE && act != MotionEvent.ACTION_HOVER_MOVE) {
            val t = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            val detail = if (act == MotionEvent.ACTION_SCROLL)
                "縦%+.1f 横%+.1f".format(scrollY, scrollX)
            else
                "位置(%.0f, %.0f)".format(x, y)
            log.add(0, "$t ${action}｜$source｜$detail")
            if (log.size > 30) log.removeAt(log.lastIndex)
        }
    }

    private fun sourceName(e: MotionEvent): String = buildList {
        if (e.isFromSource(InputDevice.SOURCE_TOUCHPAD)) add("トラックパッド")
        if (e.isFromSource(InputDevice.SOURCE_MOUSE)) add("マウス")
        if (e.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)) add("相対マウス")
        if (e.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) add("タッチ画面")
        if (e.isFromSource(InputDevice.SOURCE_STYLUS)) add("スタイラス")
        if (e.isFromSource(InputDevice.SOURCE_JOYSTICK)) add("ジョイスティック")
    }.joinToString("+").ifEmpty { "不明(0x" + e.source.toString(16) + ")" }

    private fun jaAction(a: Int): String = when (a) {
        MotionEvent.ACTION_DOWN -> "指を置いた"
        MotionEvent.ACTION_UP -> "指を離した"
        MotionEvent.ACTION_MOVE -> "指を動かし中"
        MotionEvent.ACTION_CANCEL -> "キャンセル"
        MotionEvent.ACTION_SCROLL -> "スクロール"
        MotionEvent.ACTION_HOVER_MOVE -> "カーソル移動"
        MotionEvent.ACTION_HOVER_ENTER -> "カーソル出現"
        MotionEvent.ACTION_HOVER_EXIT -> "カーソル消失"
        MotionEvent.ACTION_BUTTON_PRESS -> "クリック(押す)"
        MotionEvent.ACTION_BUTTON_RELEASE -> "クリック(離す)"
        else -> MotionEvent.actionToString(a)
    }
}

fun buttonText(b: Int): String = buildList {
    if (b and MotionEvent.BUTTON_PRIMARY != 0) add("左")
    if (b and MotionEvent.BUTTON_SECONDARY != 0) add("右")
    if (b and MotionEvent.BUTTON_TERTIARY != 0) add("中")
}.joinToString("+").ifEmpty { "なし" }