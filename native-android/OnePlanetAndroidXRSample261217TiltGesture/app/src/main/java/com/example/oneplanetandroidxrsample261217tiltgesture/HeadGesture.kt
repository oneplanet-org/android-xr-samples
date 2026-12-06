package com.example.oneplanetandroidxrsample261217tiltgesture

import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.xr.arcore.ArDevice
import androidx.xr.runtime.Config
import androidx.xr.runtime.DeviceTrackingMode
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionConfigureSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin

private const val HEAD_TRACKING_PERMISSION = "android.permission.HEAD_TRACKING"
private const val TAG = "HeadGestures"
private const val ROLL_POLL_MS = 33L

/**
 * 自前計算の「左右の傾き（ロール）」イベント。
 * TiltGesture（公式API）は上下の傾きだけを扱うため、左右はこちらで計算する。
 */
enum class RollGesture {
    /** 首を左に傾けた（右側が上がる向き） */
    RollLeft,

    /** 首を右に傾けた */
    RollRight,

    /** 傾けた状態から、水平付近（rollResetDeg 以下）に戻った */
    RollCenter,
}

/**
 * デバイスの「右方向ベクトル」（ローカルの +X をクォータニオンで回したもの）の
 * 上方向（Y）成分から、左右の傾き（ロール）を度で返す。
 * 正の値 = 右側が上がっている = 首を左に傾けている。
 */
fun rollDegrees(x: Float, y: Float, z: Float, w: Float): Float {
    val rightY = (2f * (x * y + w * z)).coerceIn(-1f, 1f)
    return (asin(rightY) * 180.0 / PI).toFloat()
}

/**
 * デバイスの「前方向ベクトル」（ローカルの -Z を回したもの）の Y 成分から、
 * 上下の向き（ピッチ）を度で返す。正の値 = 上を向いている。
 * ※ TiltGesture の出力ではなく、参考用の自前計算。
 */
fun pitchDegrees(x: Float, y: Float, z: Float, w: Float): Float {
    val forwardY = (2f * (w * x - y * z)).coerceIn(-1f, 1f)
    return (asin(forwardY) * 180.0 / PI).toFloat()
}

/**
 * ロールの Flow。rollFireDeg を超えたら1回発火し、rollResetDeg 以下に戻るまで再発火しない。
 * 前提: DeviceTrackingMode.SPATIAL で configure 済みで、HEAD_TRACKING 権限が許可されていること。
 */
fun rollGestures(
    session: Session,
    rollFireDeg: Float,
    rollResetDeg: Float,
): Flow<RollGesture> = flow {
    val arDevice = ArDevice.getInstance(session)
    var armed = true
    while (true) {
        try {
            val q = arDevice.state.value.devicePose.rotation
            val roll = rollDegrees(q.x, q.y, q.z, q.w)
            if (armed && abs(roll) >= rollFireDeg) {
                emit(if (roll > 0f) RollGesture.RollLeft else RollGesture.RollRight)
                armed = false
            } else if (!armed && abs(roll) <= rollResetDeg) {
                armed = true
                emit(RollGesture.RollCenter)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "roll update failed", e)
        }
        delay(ROLL_POLL_MS)
    }
}

/**
 * HEAD_TRACKING 権限の確認・要求と、DeviceTrackingMode.SPATIAL の設定を行い、
 * 準備ができたら true を返す。
 */
@Composable
fun rememberHeadTrackingReady(session: Session?): Boolean {
    val context = LocalContext.current

    var hasPermission by remember {
        mutableStateOf(
            context.checkSelfPermission(HEAD_TRACKING_PERMISSION) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(HEAD_TRACKING_PERMISSION)
    }

    var ready by remember(session) { mutableStateOf(false) }
    LaunchedEffect(session, hasPermission) {
        if (session == null || !hasPermission) return@LaunchedEffect
        try {
            val config = Config.Builder(session.config)
                .setDeviceTracking(DeviceTrackingMode.SPATIAL)
                .build()
            ready = session.configure(config) is SessionConfigureSuccess
            if (!ready) Log.e(TAG, "configure did not succeed")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ready = false
            Log.e(TAG, "configure threw", e)
        }
    }
    return ready
}

/** ready になったら rollGestures を collect し、発火ごとに onGesture を呼ぶ。 */
@Composable
fun RollGestureEffect(
    session: Session?,
    ready: Boolean,
    rollFireDeg: Float,
    rollResetDeg: Float,
    onGesture: (RollGesture) -> Unit,
) {
    val currentOnGesture by rememberUpdatedState(onGesture)
    LaunchedEffect(session, ready, rollFireDeg, rollResetDeg) {
        if (session == null || !ready) return@LaunchedEffect
        rollGestures(session, rollFireDeg, rollResetDeg).collect { currentOnGesture(it) }
    }
}
