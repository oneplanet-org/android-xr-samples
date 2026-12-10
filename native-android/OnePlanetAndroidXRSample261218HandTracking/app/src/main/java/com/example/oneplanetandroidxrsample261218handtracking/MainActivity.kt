
package com.example.oneplanetandroidxrsample261218handtracking

import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.xr.arcore.Hand
import androidx.xr.arcore.HandJointType
import androidx.xr.arcore.TrackingState
import androidx.xr.compose.platform.LocalSession
import androidx.xr.compose.platform.LocalSpatialCapabilities
import androidx.xr.compose.spatial.Orbiter
import androidx.xr.compose.spatial.OrbiterAnchorPoint
import androidx.xr.compose.spatial.Subspace
import androidx.xr.compose.subspace.SpatialPanel
import androidx.xr.compose.subspace.layout.SpatialRoundedCornerShape
import androidx.xr.compose.subspace.layout.SubspaceModifier
import androidx.xr.compose.subspace.layout.height
import androidx.xr.compose.subspace.layout.movable
import androidx.xr.compose.subspace.layout.resizable
import androidx.xr.compose.subspace.layout.width
import androidx.xr.compose.unit.DpVolumeOffset
import androidx.xr.runtime.Config
import androidx.xr.runtime.HandTrackingMode
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionConfigureSuccess
import androidx.xr.runtime.manifest.HAND_TRACKING
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Quaternion
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.GltfModel
import androidx.xr.scenecore.GltfModelEntity
import androidx.xr.scenecore.SpatialCapability
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261218handtracking.ui.theme.OnePlanetAndroidXRSample261218HandTrackingTheme
import kotlinx.coroutines.CancellationException
import java.nio.file.Paths

private const val TAG = "ARCoreHandTracking"

private const val HELMET_ASSET_PATH = "models/DamagedHelmet.glb"
private const val DUCK_ASSET_PATH = "models/Duck.glb"


class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261218HandTrackingTheme {

                val session = LocalSession.current

                if (LocalSpatialCapabilities.current.isSpatialUiEnabled) {

                    Subspace {
                        MySpatialContent(
                            session = session,
                            onRequestHomeSpace = {
                                session?.scene?.requestHomeSpace()
                            }
                        )
                    }

                } else {

                    My2DContent(
                        onRequestFullSpace = {
                            session?.scene?.requestFullSpace()
                        }
                    )
                }
            }
        }
    }
}


/**
 * Full Space側のコンテンツ。
 *
 * 1. HAND_TRACKING権限の取得
 * 2. HandTrackingMode.BOTHの設定
 * 3. 右手のPALMにDamagedHelmet.glbを配置
 * 4. 左手のPALMにDuck.glbを配置
 * 5. トラッキング状態の表示
 */
@Composable
fun MySpatialContent(
    session: Session?,
    onRequestHomeSpace: () -> Unit
) {

    var hasHandTrackingPermission by remember {
        mutableStateOf(false)
    }

    var isHandTrackingConfigured by remember {
        mutableStateOf(false)
    }

    var rightHandTrackingStatus by remember {
        mutableStateOf("Waiting for permission...")
    }

    var leftHandTrackingStatus by remember {
        mutableStateOf("Waiting for permission...")
    }

    val context = LocalContext.current

    // HAND_TRACKING権限の要求
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->

        hasHandTrackingPermission = granted

        if (!granted) {
            rightHandTrackingStatus = "HAND_TRACKING permission denied"
            leftHandTrackingStatus = "HAND_TRACKING permission denied"
        }
    }

    // Step 1: 権限確認
    LaunchedEffect(Unit) {

        val currentStatus = ContextCompat.checkSelfPermission(
            context,
            HAND_TRACKING
        )

        if (currentStatus == PackageManager.PERMISSION_GRANTED) {

            hasHandTrackingPermission = true

        } else {

            permissionLauncher.launch(HAND_TRACKING)
        }
    }

    // Step 2: 左右両手のトラッキングを有効化
    LaunchedEffect(session, hasHandTrackingPermission) {

        isHandTrackingConfigured = false

        if (session == null || !hasHandTrackingPermission) {
            return@LaunchedEffect
        }

        val newConfig = Config.Builder(session.config)
            .setHandTracking(HandTrackingMode.BOTH)
            .build()

        when (val result = session.configure(newConfig)) {

            is SessionConfigureSuccess -> {

                isHandTrackingConfigured = true

                rightHandTrackingStatus = "Hand tracking enabled"
                leftHandTrackingStatus = "Hand tracking enabled"
            }

            else -> {

                isHandTrackingConfigured = false

                rightHandTrackingStatus = "Session configure failed: $result"
                leftHandTrackingStatus = "Session configure failed: $result"

                Log.w(TAG, "Failed to configure hand tracking: $result")
            }
        }
    }

    // Step 3: 右手の手のひらにHelmetを追従表示
    RightHandDamagedHelmetTracker(
        session = session,
        enabled = hasHandTrackingPermission && isHandTrackingConfigured,
        onStatusChanged = {
            rightHandTrackingStatus = it
        }
    )

    // Step 4: 左手の手のひらにDuckを追従表示
    LeftHandDuckTracker(
        session = session,
        enabled = hasHandTrackingPermission && isHandTrackingConfigured,
        onStatusChanged = {
            leftHandTrackingStatus = it
        }
    )

    // Step 5: ステータス表示用SpatialPanel
    SpatialPanel(
        SubspaceModifier
            .width(1280.dp)
            .height(800.dp)
            .resizable()
            .movable()
    ) {

        Surface {

            MainContent(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(48.dp),
                rightHandStatus = rightHandTrackingStatus,
                leftHandStatus = leftHandTrackingStatus
            )
        }

        // Home Spaceへ戻るOrbiter
        Orbiter(
            anchorPoint = OrbiterAnchorPoint.TopEnd,
            offset = DpVolumeOffset(y = 20.dp),
            shape = SpatialRoundedCornerShape(CornerSize(28.dp))
        ) {

            HomeSpaceIconButton(
                onClick = onRequestHomeSpace,
                modifier = Modifier.size(56.dp)
            )
        }
    }
}


/**
 * 左手のPALMにDuck.glbを追従表示する。
 */
@Composable
private fun LeftHandDuckTracker(
    session: Session?,
    enabled: Boolean,
    onStatusChanged: (String) -> Unit
) {

    LaunchedEffect(session, enabled) {

        if (session == null || !enabled) {
            return@LaunchedEffect
        }

        // 3Dコンテンツ描画能力の確認
        if (!session.scene.spatialCapabilities.contains(
                SpatialCapability.SPATIAL_3D_CONTENT
            )
        ) {

            onStatusChanged("SPATIAL_3D_CONTENT not available")
            return@LaunchedEffect
        }

        try {

            // Duck.glbを読み込む
            val duckModel = GltfModel.create(
                session,
                Paths.get(DUCK_ASSET_PATH)
            )

            // SceneCore Entityを生成
            val duckEntity = GltfModelEntity.create(
                session,
                duckModel
            ).apply {

                parent = session.scene.activitySpace

                setScale(0.05f)

                setEnabled(false)
            }

            // モデルの向きを補正
            val flipPitch = Quaternion.fromAxisAngle(
                Vector3(1f, 0f, 0f),
                180f
            )

            val flipYaw = Quaternion.fromAxisAngle(
                Vector3(0f, 1f, 0f),
                180f
            )

            val rotateClockwise90 = Quaternion.fromAxisAngle(
                Vector3(0f, 1f, 0f),
                -90f
            )

            val orientationFix =
                flipPitch * flipYaw * rotateClockwise90

            try {

                // 左手のトラッキング状態を購読
                Hand.left(session).state.collect { leftHandState ->

                    // トラッキング状態の確認
                    if (leftHandState.trackingState != TrackingState.TRACKING) {

                        duckEntity.setEnabled(false)

                        onStatusChanged("Left hand not tracked")

                        return@collect
                    }

                    // PALM関節のPoseを取得
                    val palmPose = leftHandState.handJoints[
                        HandJointType.PALM
                    ]

                    if (palmPose == null) {

                        duckEntity.setEnabled(false)

                        onStatusChanged("Left PALM joint unavailable")

                        return@collect
                    }

                    // Perception SpaceからActivity Spaceへ座標変換
                    val transformedPalmPose =
                        session.scene.perceptionSpace.transformPoseTo(
                            palmPose,
                            session.scene.activitySpace
                        )

                    // 手のひら方向へ8cmオフセット
                    val onPalmPosition =
                        transformedPalmPose.translation +
                                transformedPalmPose.down * 0.08f

                    // 回転補正
                    val adjustedRotation =
                        transformedPalmPose.rotation * orientationFix

                    // Duckの位置・回転を更新
                    duckEntity.apply {

                        setPose(
                            Pose(
                                onPalmPosition,
                                adjustedRotation
                            )
                        )

                        setEnabled(true)
                    }

                    onStatusChanged(
                        "Tracking left hand palm -> Duck active"
                    )
                }

            } finally {

                duckEntity.setEnabled(false)
                duckEntity.parent = null
            }

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            Log.e(TAG, "Failed to load or update Duck.glb", e)

            onStatusChanged("Duck error: ${e.message}")
        }
    }
}


/**
 * 右手のPALMにDamagedHelmet.glbを追従表示する。
 */
@Composable
private fun RightHandDamagedHelmetTracker(
    session: Session?,
    enabled: Boolean,
    onStatusChanged: (String) -> Unit
) {

    LaunchedEffect(session, enabled) {

        if (session == null || !enabled) {
            return@LaunchedEffect
        }

        // 3Dコンテンツ描画能力の確認
        if (!session.scene.spatialCapabilities.contains(
                SpatialCapability.SPATIAL_3D_CONTENT
            )
        ) {

            onStatusChanged("SPATIAL_3D_CONTENT not available")
            return@LaunchedEffect
        }

        try {

            // DamagedHelmet.glbを読み込む
            val helmetModel = GltfModel.create(
                session,
                Paths.get(HELMET_ASSET_PATH)
            )

            // SceneCore Entityを生成
            val helmetEntity = GltfModelEntity.create(
                session,
                helmetModel
            ).apply {

                parent = session.scene.activitySpace

                setScale(0.05f)

                setEnabled(false)
            }

            // モデルの向きを補正
            val flipPitch = Quaternion.fromAxisAngle(
                Vector3(1f, 0f, 0f),
                180f
            )

            val flipYaw = Quaternion.fromAxisAngle(
                Vector3(0f, 1f, 0f),
                180f
            )

            val orientationFix = flipPitch * flipYaw

            try {

                // 右手のトラッキング状態を購読
                Hand.right(session).state.collect { rightHandState ->

                    // トラッキング状態の確認
                    if (rightHandState.trackingState != TrackingState.TRACKING) {

                        helmetEntity.setEnabled(false)

                        onStatusChanged("Right hand not tracked")

                        return@collect
                    }

                    // PALM関節のPoseを取得
                    val palmPose = rightHandState.handJoints[
                        HandJointType.PALM
                    ]

                    if (palmPose == null) {

                        helmetEntity.setEnabled(false)

                        onStatusChanged("Right PALM joint unavailable")

                        return@collect
                    }

                    // Perception SpaceからActivity Spaceへ座標変換
                    val transformedPalmPose =
                        session.scene.perceptionSpace.transformPoseTo(
                            palmPose,
                            session.scene.activitySpace
                        )

                    // 手のひら方向へ8cmオフセット
                    val onPalmPosition =
                        transformedPalmPose.translation +
                                transformedPalmPose.down * 0.08f

                    // 回転補正
                    val adjustedRotation =
                        transformedPalmPose.rotation * orientationFix

                    // Helmetの位置・回転を更新
                    helmetEntity.apply {

                        setPose(
                            Pose(
                                onPalmPosition,
                                adjustedRotation
                            )
                        )

                        setEnabled(true)
                    }

                    onStatusChanged(
                        "Tracking right hand palm -> Helmet active"
                    )
                }

            } finally {

                helmetEntity.setEnabled(false)
                helmetEntity.parent = null
            }

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            Log.e(TAG, "Failed to load or update DamagedHelmet.glb", e)

            onStatusChanged("Helmet error: ${e.message}")
        }
    }
}


/**
 * Home Space側の2D UI。
 */
@Composable
fun My2DContent(
    onRequestFullSpace: () -> Unit
) {

    Surface {

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {

            MainContent(
                modifier = Modifier.padding(48.dp)
            )

            if (LocalSession.current != null) {

                FullSpaceIconButton(
                    onClick = onRequestFullSpace,
                    modifier = Modifier.padding(32.dp)
                )
            }
        }
    }
}


/**
 * タイトルと左右のハンドトラッキング状態を表示する。
 */
@Composable
fun MainContent(
    modifier: Modifier = Modifier,
    rightHandStatus: String = "",
    leftHandStatus: String = ""
) {

    Column(modifier = modifier) {

        Text(
            text = stringResource(R.string.hello_android_xr),
            style = MaterialTheme.typography.headlineMedium
        )

        if (rightHandStatus.isNotEmpty()) {

            Text(
                text = "Right hand: $rightHandStatus",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 16.dp)
            )
        }

        if (leftHandStatus.isNotEmpty()) {

            Text(
                text = "Left hand: $leftHandStatus",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}


/**
 * Full Spaceへ切り替えるボタン。
 */
@Composable
fun FullSpaceIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {

    IconButton(
        onClick = onClick,
        modifier = modifier
    ) {

        Icon(
            painter = painterResource(
                id = R.drawable.ic_full_space_switch
            ),
            contentDescription = stringResource(
                R.string.switch_to_full_space
            )
        )
    }
}


/**
 * Home Spaceへ戻るボタン。
 */
@Composable
fun HomeSpaceIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {

    FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier
    ) {

        Icon(
            painter = painterResource(
                id = R.drawable.ic_home_space_switch
            ),
            contentDescription = stringResource(
                R.string.switch_to_home_space
            )
        )
    }
}


@PreviewLightDark
@Composable
fun My2dContentPreview() {

    OnePlanetAndroidXRSample261218HandTrackingTheme {

        My2DContent {}
    }
}


@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {

    OnePlanetAndroidXRSample261218HandTrackingTheme {

        FullSpaceIconButton(
            onClick = {}
        )
    }
}


@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {

    OnePlanetAndroidXRSample261218HandTrackingTheme {

        HomeSpaceIconButton(
            onClick = {}
        )
    }
}
