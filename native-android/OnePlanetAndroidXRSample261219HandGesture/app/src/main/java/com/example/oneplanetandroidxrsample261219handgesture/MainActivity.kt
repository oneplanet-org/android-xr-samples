
package com.example.oneplanetandroidxrsample261219handgesture

import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.xr.arcore.Hand
import androidx.xr.arcore.HandJointType
import androidx.xr.arcore.HandSide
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
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Vector3
import androidx.xr.runtime.manifest.HAND_TRACKING
import androidx.xr.scenecore.GltfModel
import androidx.xr.scenecore.GltfModelEntity
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261219handgesture.ui.theme.OnePlanetAndroidXRSample261219HandGestureTheme
import kotlinx.coroutines.flow.collect
import java.nio.file.Paths

class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "HandGesture"
    }

    private val handTrackingPermissionGranted =
        mutableStateOf(false)

    // Android XRから取得した利き手
    private val primaryHandSide =
        mutableStateOf(HandSide.UNKNOWN)

    private lateinit var permissionLauncher:
            ActivityResultLauncher<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        permissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            handTrackingPermissionGranted.value = granted

            Log.e(
                TAG,
                "HAND_TRACKING permission = $granted"
            )
        }

        handTrackingPermissionGranted.value =
            checkSelfPermission(HAND_TRACKING) ==
                    PackageManager.PERMISSION_GRANTED

        if (!handTrackingPermissionGranted.value) {
            permissionLauncher.launch(HAND_TRACKING)
        }

        updatePrimaryHandSide()

        setContent {
            OnePlanetAndroidXRSample261219HandGestureTheme {

                val session = LocalSession.current
                val spatialCapabilities =
                    LocalSpatialCapabilities.current

                if (spatialCapabilities.isSpatialUiEnabled) {

                    Subspace {
                        MySpatialContent(
                            session = session,
                            primaryHandSide = primaryHandSide.value,
                            permissionGranted =
                                handTrackingPermissionGranted.value,
                            content3dEnabled =
                                spatialCapabilities.isContent3dEnabled,
                            onRequestFullSpace = {
                                session?.scene?.requestFullSpace()
                            },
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

    override fun onResume() {
        super.onResume()
        updatePrimaryHandSide()
    }

    // Android XRから利き手を取得
    private fun updatePrimaryHandSide() {

        try {
            val side =
                Hand.getPrimaryHandSide(contentResolver)

            primaryHandSide.value = side

            Log.e(
                TAG,
                "Hand.getPrimaryHandSide() = $side"
            )

        } catch (e: Exception) {

            primaryHandSide.value = HandSide.UNKNOWN

            Log.e(
                TAG,
                "Failed to get primary hand side",
                e
            )
        }
    }
}

@Composable
fun MySpatialContent(
    session: Session?,
    primaryHandSide: HandSide,
    permissionGranted: Boolean,
    content3dEnabled: Boolean,
    onRequestFullSpace: () -> Unit,
    onRequestHomeSpace: () -> Unit
) {

    val gestureStatus = remember {
        mutableStateOf("Full Spaceに切り替えてください")
    }

    // 利き手と反対側の手をジェスチャー操作に使用
    // UNKNOWNの場合は左手を使用
    val gestureHandLabel = when (primaryHandSide) {

        HandSide.LEFT ->
            "右手でジェスチャー操作"

        HandSide.RIGHT ->
            "左手でジェスチャー操作"

        HandSide.UNKNOWN ->
            "利き手未設定：左手でジェスチャー操作"
    }

    if (content3dEnabled) {

        HandGestureController(
            session = session,
            primaryHandSide = primaryHandSide,
            permissionGranted = permissionGranted,
            onStatusChanged = {
                gestureStatus.value = it
            }
        )
    }

    LaunchedEffect(content3dEnabled) {
        if (!content3dEnabled) {
            gestureStatus.value =
                "Full Spaceに切り替えてください"
        }
    }

    SpatialPanel(
        SubspaceModifier
            .width(1280.dp)
            .height(800.dp)
            .resizable()
            .movable()
    ) {

        Surface(
            modifier = Modifier.fillMaxSize()
        ) {

            Box(
                modifier = Modifier.fillMaxSize()
            ) {

                MainContent(
                    gestureStatus = gestureStatus.value,
                    primaryHandLabel = when (primaryHandSide) {
                        HandSide.RIGHT -> "RIGHT（右手）"
                        HandSide.LEFT -> "LEFT（左手）"
                        HandSide.UNKNOWN -> "UNKNOWN（未設定）"
                    },
                    gestureHandLabel = gestureHandLabel,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(48.dp)
                )
            }
        }

        // Home Space / Full Space切り替えボタン
        Orbiter(
            anchorPoint = OrbiterAnchorPoint.TopEnd,
            offset = DpVolumeOffset(y = 20.dp),
            shape = SpatialRoundedCornerShape(
                androidx.compose.foundation.shape.CornerSize(28.dp)
            )
        ) {

            if (content3dEnabled) {

                HomeSpaceIconButton(
                    onClick = onRequestHomeSpace,
                    modifier = Modifier.size(56.dp)
                )

            } else {

                FullSpaceIconButton(
                    onClick = onRequestFullSpace,
                    modifier = Modifier.size(56.dp)
                )
            }
        }
    }
}

@Composable
fun HandGestureController(
    session: Session?,
    primaryHandSide: HandSide,
    permissionGranted: Boolean,
    onStatusChanged: (String) -> Unit
) {

    LaunchedEffect(
        session,
        primaryHandSide,
        permissionGranted
    ) {

        if (session == null) {
            onStatusChanged("XRセッション待機中")
            return@LaunchedEffect
        }

        if (!permissionGranted) {
            onStatusChanged("HAND_TRACKING権限が必要です")
            return@LaunchedEffect
        }

        try {

            // ハンドトラッキングを有効化
            val config = Config.Builder(session.config)
                .setHandTracking(HandTrackingMode.BOTH)
                .build()

            val configureResult = session.configure(config)

            if (configureResult !is SessionConfigureSuccess) {
                onStatusChanged("ハンドトラッキング初期化失敗")
                return@LaunchedEffect
            }

            onStatusChanged("3Dモデル読み込み中")

            // GLBモデルを読み込む
            val duckModel = GltfModel.create(
                session,
                Paths.get("models", "Duck.glb")
            )

            val helmetModel = GltfModel.create(
                session,
                Paths.get("models", "DamagedHelmet.glb")
            )

            val foxModel = GltfModel.create(
                session,
                Paths.get("models", "Fox.glb")
            )

            // ActivitySpaceにモデルを配置
            val duckEntity = GltfModelEntity.create(
                session = session,
                model = duckModel,
                parent = session.scene.activitySpace
            )

            val helmetEntity = GltfModelEntity.create(
                session = session,
                model = helmetModel,
                parent = session.scene.activitySpace
            )

            val foxEntity = GltfModelEntity.create(
                session = session,
                model = foxModel,
                parent = session.scene.activitySpace
            )

            // モデルのスケール
            duckEntity.setScale(0.05f)
            helmetEntity.setScale(0.05f)
            foxEntity.setScale(0.001f)

            // 初期状態ではすべて非表示
            duckEntity.setEnabled(false)
            helmetEntity.setEnabled(false)
            foxEntity.setEnabled(false)

            // 利き手と反対側の手をジェスチャー認識に使用
            // 利き手が不明の場合は左手を使用
            val gestureHand = when (primaryHandSide) {

                HandSide.LEFT ->
                    Hand.right(session)

                HandSide.RIGHT ->
                    Hand.left(session)

                HandSide.UNKNOWN ->
                    Hand.left(session)
            }

            onStatusChanged("手を認識しています")

            // 選択した手の状態を継続的に取得
            gestureHand.state.collect { handState ->

                if (handState.trackingState != TrackingState.TRACKING) {

                    duckEntity.setEnabled(false)
                    helmetEntity.setEnabled(false)
                    foxEntity.setEnabled(false)

                    onStatusChanged(
                        "ジェスチャー操作に使う手を認識していません"
                    )

                    return@collect
                }

                // ジェスチャー判定
                // FISTは内部判定のみで、画面には表示しない
                val gesture = when {

                    detectFist(handState) ->
                        Gesture.FIST

                    detectThumbsUp(handState) ->
                        Gesture.THUMBS_UP

                    detectPinch(session, handState) ->
                        Gesture.PINCH

                    detectOpenPalm(handState) ->
                        Gesture.OPEN_PALM

                    else ->
                        Gesture.NONE
                }

                // ジェスチャーに応じてモデルを切り替える
                duckEntity.setEnabled(
                    gesture == Gesture.PINCH
                )

                helmetEntity.setEnabled(
                    gesture == Gesture.OPEN_PALM
                )

                foxEntity.setEnabled(
                    gesture == Gesture.THUMBS_UP
                )

                // 手のひらの位置を取得
                val palmPose =
                    handState.handJoints[HandJointType.PALM]

                if (palmPose != null) {

                    // perceptionSpaceからactivitySpaceへ変換
                    val transformedPose =
                        session.scene.perceptionSpace.transformPoseTo(
                            palmPose,
                            session.scene.activitySpace
                        )

                    // DamagedHelmetだけ6cm上に配置
                    val offsetY =
                        if (gesture == Gesture.OPEN_PALM) {
                            0.06f
                        } else {
                            0.0f
                        }

                    val modelPose = Pose(
                        Vector3(
                            transformedPose.translation.x,
                            transformedPose.translation.y + offsetY,
                            transformedPose.translation.z
                        ),
                        transformedPose.rotation
                    )

                    // 3モデルを手のひらに追従させる
                    duckEntity.setPose(modelPose)
                    helmetEntity.setPose(modelPose)
                    foxEntity.setPose(modelPose)
                }

                // ジェスチャー状態を表示
                // FISTは待機状態として扱い、情報を表示しない
                onStatusChanged(
                    when (gesture) {

                        Gesture.FIST ->
                            "ジェスチャー待機中"

                        Gesture.PINCH ->
                            "🤏 PINCH\nDuck.glb"

                        Gesture.OPEN_PALM ->
                            "✋ OPEN PALM\nDamagedHelmet.glb"

                        Gesture.THUMBS_UP ->
                            "👍 THUMBS UP\nFox.glb"

                        Gesture.NONE ->
                            "ジェスチャー待機中"
                    }
                )
            }

        } catch (e: Exception) {

            onStatusChanged(
                "エラー: ${e.message ?: "初期化に失敗しました"}"
            )

            Log.e(
                "HandGesture",
                "Hand gesture controller error",
                e
            )
        }
    }
}

private enum class Gesture {
    NONE,
    FIST,
    PINCH,
    OPEN_PALM,
    THUMBS_UP
}

// FIST：4本の指を曲げ、親指も手のひら側にある
// 内部判定専用
private fun detectFist(
    handState: Hand.State
): Boolean {

    val palm =
        handState.handJoints[HandJointType.PALM]
            ?: return false

    val thumbTip =
        handState.handJoints[HandJointType.THUMB_TIP]
            ?: return false

    val thumbDistance = Vector3.distance(
        thumbTip.translation,
        palm.translation
    )

    val fingerTips = listOf(
        HandJointType.INDEX_TIP,
        HandJointType.MIDDLE_TIP,
        HandJointType.RING_TIP,
        HandJointType.LITTLE_TIP
    )

    val fingersCurled = fingerTips.all { jointType ->

        val tip =
            handState.handJoints[jointType]
                ?: return@all false

        Vector3.distance(
            tip.translation,
            palm.translation
        ) < 0.065f
    }

    return fingersCurled && thumbDistance < 0.075f
}

// PINCH：親指と人差し指の先端を近づける
private fun detectPinch(
    session: Session,
    handState: Hand.State
): Boolean {

    val thumbTip =
        handState.handJoints[HandJointType.THUMB_TIP]
            ?: return false

    val indexTip =
        handState.handJoints[HandJointType.INDEX_TIP]
            ?: return false

    val thumbTipPose =
        session.scene.perceptionSpace.transformPoseTo(
            thumbTip,
            session.scene.activitySpace
        )

    val indexTipPose =
        session.scene.perceptionSpace.transformPoseTo(
            indexTip,
            session.scene.activitySpace
        )

    val pinchDistance = Vector3.distance(
        thumbTipPose.translation,
        indexTipPose.translation
    )

    // 親指と人差し指の先端が2.5cm以内
    if (pinchDistance >= 0.025f) {
        return false
    }

    // 中指・薬指・小指がすべて曲がっている場合は
    // PINCHとして判定しない
    val palm =
        handState.handJoints[HandJointType.PALM]
            ?: return false

    val otherFingerTips = listOf(
        HandJointType.MIDDLE_TIP,
        HandJointType.RING_TIP,
        HandJointType.LITTLE_TIP
    )

    val allOtherFingersCurled =
        otherFingerTips.all { jointType ->

            val tip =
                handState.handJoints[jointType]
                    ?: return@all false

            Vector3.distance(
                tip.translation,
                palm.translation
            ) < 0.065f
        }

    return !allOtherFingersCurled
}

// OPEN PALM：5本の指が十分に伸びている場合だけ判定
private fun detectOpenPalm(
    handState: Hand.State
): Boolean {

    val palm =
        handState.handJoints[HandJointType.PALM]
            ?: return false

    // 親指も伸びていることを確認
    val thumbExtended = isFingerStraight(
        handState = handState,
        palm = palm,
        proximalType = HandJointType.THUMB_METACARPAL,
        intermediateType = HandJointType.THUMB_PROXIMAL,
        distalType = HandJointType.THUMB_DISTAL,
        tipType = HandJointType.THUMB_TIP,
        minimumTipDistance = 0.08f,
        minimumExtension = 0.025f,
        minimumStraightness = 0.85f
    )

    if (!thumbExtended) {
        return false
    }

    // 人差し指
    val indexExtended = isFingerStraight(
        handState = handState,
        palm = palm,
        proximalType = HandJointType.INDEX_PROXIMAL,
        intermediateType = HandJointType.INDEX_INTERMEDIATE,
        distalType = HandJointType.INDEX_DISTAL,
        tipType = HandJointType.INDEX_TIP,
        minimumTipDistance = 0.10f,
        minimumExtension = 0.045f,
        minimumStraightness = 0.92f
    )

    // 中指
    val middleExtended = isFingerStraight(
        handState = handState,
        palm = palm,
        proximalType = HandJointType.MIDDLE_PROXIMAL,
        intermediateType = HandJointType.MIDDLE_INTERMEDIATE,
        distalType = HandJointType.MIDDLE_DISTAL,
        tipType = HandJointType.MIDDLE_TIP,
        minimumTipDistance = 0.10f,
        minimumExtension = 0.045f,
        minimumStraightness = 0.92f
    )

    // 薬指
    val ringExtended = isFingerStraight(
        handState = handState,
        palm = palm,
        proximalType = HandJointType.RING_PROXIMAL,
        intermediateType = HandJointType.RING_INTERMEDIATE,
        distalType = HandJointType.RING_DISTAL,
        tipType = HandJointType.RING_TIP,
        minimumTipDistance = 0.095f,
        minimumExtension = 0.04f,
        minimumStraightness = 0.92f
    )

    // 小指
    val littleExtended = isFingerStraight(
        handState = handState,
        palm = palm,
        proximalType = HandJointType.LITTLE_PROXIMAL,
        intermediateType = HandJointType.LITTLE_INTERMEDIATE,
        distalType = HandJointType.LITTLE_DISTAL,
        tipType = HandJointType.LITTLE_TIP,
        minimumTipDistance = 0.08f,
        minimumExtension = 0.035f,
        minimumStraightness = 0.90f
    )

    return thumbExtended &&
            indexExtended &&
            middleExtended &&
            ringExtended &&
            littleExtended
}

// 指の各関節が一直線に近いかを判定
private fun isFingerStraight(
    handState: Hand.State,
    palm: Pose,
    proximalType: HandJointType,
    intermediateType: HandJointType,
    distalType: HandJointType,
    tipType: HandJointType,
    minimumTipDistance: Float,
    minimumExtension: Float,
    minimumStraightness: Float
): Boolean {

    val proximal =
        handState.handJoints[proximalType]
            ?: return false

    val intermediate =
        handState.handJoints[intermediateType]
            ?: return false

    val distal =
        handState.handJoints[distalType]
            ?: return false

    val tip =
        handState.handJoints[tipType]
            ?: return false

    // 各関節間の距離
    val segment1 = Vector3.distance(
        proximal.translation,
        intermediate.translation
    )

    val segment2 = Vector3.distance(
        intermediate.translation,
        distal.translation
    )

    val segment3 = Vector3.distance(
        distal.translation,
        tip.translation
    )

    // 指の関節間の全長
    val totalLength =
        segment1 + segment2 + segment3

    if (totalLength <= 0.0001f) {
        return false
    }

    // 付け根から指先までの直線距離
    val directLength = Vector3.distance(
        proximal.translation,
        tip.translation
    )

    // 直線距離と全長の比率
    val straightness =
        directLength / totalLength

    // 指先と手のひらの距離
    val tipDistance = Vector3.distance(
        tip.translation,
        palm.translation
    )

    // 指の付け根と手のひらの距離
    val proximalDistance = Vector3.distance(
        proximal.translation,
        palm.translation
    )

    // 3つの条件をすべて満たす必要がある
    val enoughDistance =
        tipDistance > minimumTipDistance

    val enoughExtension =
        tipDistance > proximalDistance + minimumExtension

    val enoughStraightness =
        straightness >= minimumStraightness

    return enoughDistance &&
            enoughExtension &&
            enoughStraightness
}

// THUMBS UP：親指が伸び、ほかの4本が曲がっている
private fun detectThumbsUp(
    handState: Hand.State
): Boolean {

    val thumbTip =
        handState.handJoints[HandJointType.THUMB_TIP]
            ?: return false

    val palm =
        handState.handJoints[HandJointType.PALM]
            ?: return false

    // 親指が十分に伸びているか
    val thumbExtended =
        Vector3.distance(
            thumbTip.translation,
            palm.translation
        ) > 0.09f

    // ほかの4本の指が曲がっているか
    val fingersCurled = listOf(
        HandJointType.INDEX_TIP,
        HandJointType.MIDDLE_TIP,
        HandJointType.RING_TIP,
        HandJointType.LITTLE_TIP
    ).all { jointType ->

        val tip =
            handState.handJoints[jointType]
                ?: return@all false

        Vector3.distance(
            tip.translation,
            palm.translation
        ) < 0.065f
    }

    return thumbExtended && fingersCurled
}

@Composable
fun My2DContent(
    onRequestFullSpace: () -> Unit
) {

    Surface {

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {

            MainContent(
                gestureStatus = "Full Spaceに切り替えてください",
                primaryHandLabel = "不明",
                gestureHandLabel =
                    "Full Spaceでジェスチャー操作できます",
                modifier = Modifier
                    .weight(1f)
                    .padding(48.dp)
            )

            FullSpaceIconButton(
                onClick = onRequestFullSpace,
                modifier = Modifier
                    .padding(32.dp)
                    .size(64.dp)
            )
        }
    }
}

@Composable
fun MainContent(
    gestureStatus: String,
    primaryHandLabel: String = "不明",
    gestureHandLabel: String = "不明",
    modifier: Modifier = Modifier
) {

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Text(
            text = "HAND GESTURE RECOGNITION",
            fontSize = 28.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(24.dp))

        // 現在の利き手
        Text(
            text = "利き手：$primaryHandLabel",
            fontSize = 28.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(12.dp))

        // ジェスチャー操作に使用する手
        Text(
            text = gestureHandLabel,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(48.dp))

        Text(
            text = gestureStatus,
            fontSize = 64.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            lineHeight = 76.sp
        )

        Spacer(modifier = Modifier.height(56.dp))

        Text(
            text = "🤏 PINCH：親指と人差し指をくっつける",
            fontSize = 24.sp
        )

        Text(
            text = "✋ OPEN PALM：5本の指を伸ばして手を開く",
            fontSize = 24.sp
        )

        Text(
            text = "👍 THUMBS UP：親指を立てて他の4本を曲げる",
            fontSize = 24.sp
        )
    }
}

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

    OnePlanetAndroidXRSample261219HandGestureTheme {

        My2DContent(
            onRequestFullSpace = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {

    OnePlanetAndroidXRSample261219HandGestureTheme {

        FullSpaceIconButton(
            onClick = {}
        )
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {

    OnePlanetAndroidXRSample261219HandGestureTheme {

        HomeSpaceIconButton(
            onClick = {}
        )
    }
}
