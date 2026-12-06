package com.example.oneplanetandroidxrsample261217tiltgesture

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.xr.arcore.ArDevice
import androidx.xr.runtime.Session
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Quaternion
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.GltfModel
import androidx.xr.scenecore.GltfModelEntity
import androidx.xr.scenecore.scene
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.nio.file.Paths
import kotlin.math.sqrt

private const val TAG = "HeadModel"

/** assets/models/Duck.glb に置いたモデル（3日目の記事と同じ）。 */
private const val MODEL_ASSET = "models/Fox.glb"
private const val MODEL_SCALE = 0.005f

/** 頭の正面から何m先に置くか、頭の高さからどれだけ下げるか（m）。 */
private const val PLACE_DISTANCE_M = 1.0f
private const val PLACE_DOWN_M = 0.2f

/**
 * 操作とモデルの向きの対応（ここを変えれば割り当てを変えられる）。
 *
 * - TiltGesture の状態（Tilt.UP / Tilt.DOWN）: 現在の状態に応じて pitch が決まる（絶対値）。
 *   モデルの前方向を -Z と想定し、正の pitch は鼻先が上がる。
 * - ロールのイベント（RollLeft / RollRight）: 発火のたびに yaw が積み重なる。
 *   正の yaw は左回り（真上から見て反時計回り）。
 *
 * Duck.glb の向きによっては、見た目の上下左右が逆になる。逆なら符号を入れ替える。
 */
const val MODEL_PITCH_WHEN_UP = 0f
const val MODEL_PITCH_WHEN_DOWN = 25f
const val MODEL_YAW_STEP = 45f

/** モデルの初期の向きを合わせる（必要なら 180f などにする）。 */
private const val MODEL_BASE_YAW = 0f

/** 現在の頭の位置から、水平方向の正面 PLACE_DISTANCE_M 先の位置（activitySpace 基準）を返す。 */
private fun frontPosition(session: Session): Vector3 {
    val device = ArDevice.getInstance(session).state.value.devicePose
    val q = device.rotation
    val t = device.translation

    // 前方向 = rotation * (0, 0, -1)。上下の向きに左右されないよう、水平成分だけを使う。
    val fx = -2f * (q.x * q.z + q.w * q.y)
    val fz = -(1f - 2f * (q.x * q.x + q.y * q.y))
    val len = sqrt(fx * fx + fz * fz)
    val dx = if (len > 1e-3f) fx / len else 0f
    val dz = if (len > 1e-3f) fz / len else -1f

    val inPerception = Pose(
        Vector3(t.x + dx * PLACE_DISTANCE_M, t.y - PLACE_DOWN_M, t.z + dz * PLACE_DISTANCE_M),
        q,
    )
    return session.scene.perceptionSpace
        .transformPoseTo(inPerception, session.scene.activitySpace)
        .translation
}

/**
 * Duck.glb を頭の正面に1度だけ配置し（頭には追従しない）、
 * debug.modelPitchDeg / debug.modelYawDeg に向かってなめらかに向きを変える。
 * 前提: Full Space（isContent3dEnabled）で、トラッキングの準備ができていること。
 */
@Composable
fun HeadControlledModel(session: Session, debug: HeadDebugState) {
    var entity by remember(session) { mutableStateOf<GltfModelEntity?>(null) }
    var position by remember(session) { mutableStateOf<Vector3?>(null) }

    // 1. モデルの読み込み（配置が決まるまでは非表示）
    LaunchedEffect(session) {
        try {
            val model = GltfModel.create(session, Paths.get(MODEL_ASSET))
            val e = GltfModelEntity.create(
                session = session,
                model = model,
                pose = Pose(Vector3(0f, 0f, 0f)),
                parent = session.scene.activitySpace,
            )
            e.setScale(MODEL_SCALE)
            e.setEnabled(false)
            entity = e
            debug.modelStatus = "loaded"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            debug.modelStatus = "load failed: ${e.message}"
            Log.e(TAG, "load failed", e)
        }
    }

    // 2. 頭の正面に配置する（読み込み直後と、Recenter ボタンを押したとき）
    LaunchedEffect(entity, debug.recenterCount) {
        val e = entity ?: return@LaunchedEffect
        try {
            position = frontPosition(session)
            e.setEnabled(true)
            debug.modelStatus = "placed"
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            debug.modelStatus = "place failed: ${ex.message}"
            Log.e(TAG, "place failed", ex)
        }
    }

    // 3. 目標の向きへ、なめらかに近づける
    LaunchedEffect(entity, position) {
        val e = entity ?: return@LaunchedEffect
        val pos = position ?: return@LaunchedEffect
        try {
            var current = Quaternion.fromEulerAngles(
                debug.modelPitchDeg, debug.modelYawDeg + MODEL_BASE_YAW, 0f,
            )
            while (true) {
                val target = Quaternion.fromEulerAngles(
                    debug.modelPitchDeg, debug.modelYawDeg + MODEL_BASE_YAW, 0f,
                )
                current = Quaternion.slerp(current, target, 0.15f)
                e.setPose(Pose(pos, current))
                delay(16)
            }
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            debug.modelStatus = "update failed: ${ex.message}"
            Log.e(TAG, "update failed", ex)
        }
    }

    DisposableEffect(entity) {
        val e = entity
        onDispose {
            e?.setEnabled(false)
            e?.parent = null
        }
    }
}