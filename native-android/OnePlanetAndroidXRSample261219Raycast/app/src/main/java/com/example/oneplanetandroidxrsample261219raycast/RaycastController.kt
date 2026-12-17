package com.example.oneplanetandroidxrsample261219raycast

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.xr.arcore.ArDevice
import androidx.xr.arcore.Plane
import androidx.xr.arcore.hitTest
import androidx.xr.runtime.Config
import androidx.xr.runtime.DeviceTrackingMode
import androidx.xr.runtime.PlaneTrackingMode
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionConfigureSuccess
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Ray
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.GltfModel
import androidx.xr.scenecore.GltfModelEntity
import androidx.xr.scenecore.scene
import java.nio.file.Paths

private const val TAG = "RaycastController"

/**
 * 頭の正面方向にレイを飛ばし、当たった平面上にマーカーを表示する。
 * onResult には画面表示用のテキストを返す。
 */
@Composable
fun RaycastController(session: Session, onResult: (String) -> Unit) {
    LaunchedEffect(session) {
        // 1) 平面トラッキング + デバイスポーズ取得を有効化
        val config = Config.Builder(session.config)
            .setPlaneTracking(PlaneTrackingMode.HORIZONTAL_AND_VERTICAL)
            .setDeviceTracking(DeviceTrackingMode.SPATIAL)
            .build()
        if (session.configure(config) !is SessionConfigureSuccess) {
            onResult("Session configure 失敗（Full Spaceか、権限を確認）")
            return@LaunchedEffect
        }

        // 2) マーカー生成（SceneCoreのエンティティをactivitySpace直下へ）
        var marker: GltfModelEntity? = null
        try {
            val model = GltfModel.create(session, Paths.get("models/Duck.glb"))
            marker = GltfModelEntity.create(session, model, Pose.Identity).also {
                it.parent = session.scene.activitySpace
                it.setEnabled(false)
            }
            marker.setScale(0.1f)
        } catch (e: Exception) {
            Log.e(TAG, "marker load failed", e)
            onResult("マーカー読込失敗（テキスト表示のみ続行）: ${e.message}")
        }

        // 3) デバイスポーズ更新ごとにレイキャスト
        try {
            ArDevice.getInstance(session).state.collect { deviceState ->
                val devicePose: Pose = deviceState.devicePose // perception空間
                val forward = devicePose.rotation * Vector3(0f, 0f, -1f) // ローカル-Z=前方
                val ray = Ray(devicePose.translation, forward)

                // 最初に当たった平面
                val hit = hitTest(session, ray).firstOrNull { it.trackable is Plane }

                if (hit == null) {
                    marker?.setEnabled(false)
                    onResult("ヒットなし（平面を見回してください）")
                    return@collect
                }

                // perception空間 → activity空間へ変換して配置
                val poseInActivity = session.scene.perceptionSpace
                    .transformPoseTo(hit.hitPose, session.scene.activitySpace)
                marker?.setPose(poseInActivity)
                marker?.setEnabled(true)

                val label = (hit.trackable as Plane).state.value.label
                val p = hit.hitPose.translation
                onResult(
                    "HIT: $label / 距離 %.2f m / (%.2f, %.2f, %.2f)"
                        .format(hit.distance, p.x, p.y, p.z)
                )
            }
        } finally {
            marker?.parent = null
            marker = null
        }
    }
}