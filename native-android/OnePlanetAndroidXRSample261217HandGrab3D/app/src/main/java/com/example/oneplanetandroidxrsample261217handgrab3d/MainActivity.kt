
package com.example.oneplanetandroidxrsample261217handgrab3d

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
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.xr.compose.subspace.layout.offset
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
import com.example.oneplanetandroidxrsample261217handgrab3d.ui.theme.OnePlanetAndroidXRSample261217HandGrab3DTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.nio.file.Paths
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAG = "HandGrab3D"
private const val MODEL_PATH = "models/Duck.glb"

// モデルの初期倍率
private const val INITIAL_SCALE = 0.1f
private const val MIN_SCALE = 0.03f
private const val MAX_SCALE = 0.5f

// ピンチ判定距離（m）
private const val PINCH_START_DISTANCE = 0.025f
private const val PINCH_END_DISTANCE = 0.045f

// つかめる範囲
private const val MIN_GRAB_RADIUS = 0.12f
private const val GRAB_RADIUS_PER_SCALE = 1.5f

// 片手でつかんでいる場合の、もう片方の手のつかめる範囲
private const val SECOND_HAND_REACH_FACTOR = 2f

// 両手間隔の最小値
private const val MIN_BASE_DISTANCE = 0.03f

// trueの場合、水平方向のみ回転
private const val ROTATE_YAW_ONLY = false

private enum class HandSide {
    LEFT, RIGHT
}

private class PinchState {
    var pinching = false
    var point = Vector3(0f, 0f, 0f)
}

private fun distance(a: Vector3, b: Vector3): Float {
    val dx = a.x - b.x
    val dy = a.y - b.y
    val dz = a.z - b.z
    return sqrt(dx * dx + dy * dy + dz * dz)
}

private fun midpoint(a: Vector3, b: Vector3) =
    Vector3(
        (a.x + b.x) / 2f,
        (a.y + b.y) / 2f,
        (a.z + b.z) / 2f
    )

private fun vecAdd(a: Vector3, b: Vector3) =
    Vector3(a.x + b.x, a.y + b.y, a.z + b.z)

private fun vecSub(a: Vector3, b: Vector3) =
    Vector3(a.x - b.x, a.y - b.y, a.z - b.z)

private fun vecScale(a: Vector3, k: Float) =
    Vector3(a.x * k, a.y * k, a.z * k)

private fun vecLength(a: Vector3) =
    sqrt(a.x * a.x + a.y * a.y + a.z * a.z)

private fun vecDot(a: Vector3, b: Vector3) =
    a.x * b.x + a.y * b.y + a.z * b.z

private fun vecCross(a: Vector3, b: Vector3) =
    Vector3(
        a.y * b.z - a.z * b.y,
        a.z * b.x - a.x * b.z,
        a.x * b.y - a.y * b.x
    )

private class AxisAngle(
    val axis: Vector3,
    val degrees: Float
)

private fun rotationBetween(
    from: Vector3,
    to: Vector3
): AxisAngle? {

    val lengthFrom = vecLength(from)
    val lengthTo = vecLength(to)

    if (lengthFrom < 1e-4f || lengthTo < 1e-4f) {
        return null
    }

    val a = vecScale(from, 1f / lengthFrom)
    val b = vecScale(to, 1f / lengthTo)

    val dot = vecDot(a, b).coerceIn(-1f, 1f)
    val cross = vecCross(a, b)
    val sinAngle = vecLength(cross)

    if (sinAngle >= 1e-5f) {
        val degrees = Math.toDegrees(
            atan2(sinAngle, dot).toDouble()
        ).toFloat()

        return AxisAngle(
            vecScale(cross, 1f / sinAngle),
            degrees
        )
    }

    if (dot > 0f) {
        return AxisAngle(Vector3(0f, 1f, 0f), 0f)
    }

    val axis = if (ROTATE_YAW_ONLY) {
        Vector3(0f, 1f, 0f)
    } else {
        val helper =
            if (abs(a.y) < 0.9f) {
                Vector3(0f, 1f, 0f)
            } else {
                Vector3(1f, 0f, 0f)
            }

        val perpendicular = vecCross(a, helper)

        vecScale(
            perpendicular,
            1f / vecLength(perpendicular)
        )
    }

    return AxisAngle(axis, 180f)
}

private fun rotateVector(
    v: Vector3,
    axis: Vector3,
    degrees: Float
): Vector3 {

    val radians = Math.toRadians(degrees.toDouble()).toFloat()
    val c = cos(radians)
    val s = sin(radians)
    val cross = vecCross(axis, v)
    val dot = vecDot(axis, v)

    return Vector3(
        v.x * c + cross.x * s + axis.x * dot * (1f - c),
        v.y * c + cross.y * s + axis.y * dot * (1f - c),
        v.z * c + cross.z * s + axis.z * dot * (1f - c)
    )
}

/**
 * 手のつまむ動作でモデルを移動・拡大縮小・回転する。
 */
private class GrabController(
    private val session: Session,
    private val entity: GltfModelEntity
) {

    var scale by mutableFloatStateOf(INITIAL_SCALE)
        private set

    var leftHolding by mutableStateOf(false)
        private set

    var rightHolding by mutableStateOf(false)
        private set

    private var position = Vector3(0f, 0f, 0f)
    private var rotation = Quaternion.Identity

    private var recallRequested = true

    private val left = PinchState()
    private val right = PinchState()

    private val holding = mutableSetOf<HandSide>()

    private var baseScale = INITIAL_SCALE
    private var baseDistance = 0f
    private var baseRotation = Quaternion.Identity
    private var baseVector = Vector3(0f, 0f, 0f)
    private var offset = Vector3(0f, 0f, 0f)

    init {
        entity.setEnabled(false)
        applyToEntity()
    }

    fun onHandUpdated(
        side: HandSide,
        tracked: Boolean,
        thumbTip: Pose?,
        indexTip: Pose?
    ) {

        val state = pinchOf(side)

        if (!tracked || thumbTip == null || indexTip == null) {
            state.pinching = false
            releaseGrab(side)
            return
        }

        val activitySpace = session.scene.activitySpace

        val thumb = session.scene.perceptionSpace
            .transformPoseTo(thumbTip, activitySpace)
            .translation

        val index = session.scene.perceptionSpace
            .transformPoseTo(indexTip, activitySpace)
            .translation

        val gap = distance(thumb, index)
        val wasPinching = state.pinching

        state.pinching =
            if (wasPinching) {
                gap < PINCH_END_DISTANCE
            } else {
                gap < PINCH_START_DISTANCE
            }

        state.point = midpoint(thumb, index)

        // 最初に手が見えたとき、モデルを手元に表示
        if (recallRequested && holding.isEmpty()) {
            position = state.point
            recallRequested = false
            entity.setEnabled(true)
            applyToEntity()
        }

        when {
            state.pinching && !wasPinching -> beginGrab(side)
            !state.pinching && wasPinching -> releaseGrab(side)
            state.pinching && side in holding -> updateGrab()
        }
    }

    fun reset() {
        holding.clear()
        scale = INITIAL_SCALE
        rotation = Quaternion.Identity
        recallRequested = true
        updateUiState()
        applyToEntity()
    }

    private fun pinchOf(side: HandSide) =
        if (side == HandSide.LEFT) left else right

    private fun grabRadius() =
        maxOf(MIN_GRAB_RADIUS, GRAB_RADIUS_PER_SCALE * scale)

    private fun beginGrab(side: HandSide) {

        val reach = grabRadius() *
                if (holding.isNotEmpty()) SECOND_HAND_REACH_FACTOR else 1f

        if (distance(pinchOf(side).point, position) > reach) {
            return
        }

        holding.add(side)
        rebaseline()
        updateUiState()
    }

    private fun releaseGrab(side: HandSide) {

        if (!holding.remove(side)) return

        if (holding.isNotEmpty()) {
            rebaseline()
        }

        updateUiState()
    }

    private fun rebaseline() {

        baseScale = scale

        baseDistance =
            if (holding.size == 2) {
                distance(left.point, right.point)
            } else {
                0f
            }

        baseRotation = rotation

        baseVector =
            if (holding.size == 2) {
                handVector()
            } else {
                Vector3(0f, 0f, 0f)
            }

        offset = vecSub(position, anchor())
    }

    private fun handVector(): Vector3 {

        val v = vecSub(right.point, left.point)

        return if (ROTATE_YAW_ONLY) {
            Vector3(v.x, 0f, v.z)
        } else {
            v
        }
    }

    private fun anchor(): Vector3 =
        if (holding.size == 2) {
            midpoint(left.point, right.point)
        } else {
            pinchOf(holding.first()).point
        }

    private fun updateGrab() {

        if (holding.isEmpty()) return

        var rotatedOffset = offset

        if (holding.size == 2 && baseDistance > MIN_BASE_DISTANCE) {

            val ratio = distance(left.point, right.point) / baseDistance

            scale = (baseScale * ratio)
                .coerceIn(MIN_SCALE, MAX_SCALE)

            rotationBetween(baseVector, handVector())?.let { turn ->

                rotation =
                    Quaternion.fromAxisAngle(
                        turn.axis,
                        turn.degrees
                    ) * baseRotation

                rotatedOffset = rotateVector(
                    offset,
                    turn.axis,
                    turn.degrees
                )
            }
        }

        val offsetScale =
            if (baseScale > 0f) scale / baseScale else 1f

        position = vecAdd(
            anchor(),
            vecScale(rotatedOffset, offsetScale)
        )

        applyToEntity()
    }

    private fun applyToEntity() {
        entity.setPose(Pose(position, rotation))
        entity.setScale(scale)
    }

    private fun updateUiState() {
        leftHolding = HandSide.LEFT in holding
        rightHolding = HandSide.RIGHT in holding
    }
}

/**
 * 左右の手の状態を購読する。
 */
private suspend fun runHandGrab(
    session: Session,
    controller: GrabController
) = coroutineScope {

    launch {
        Hand.left(session).state.collect { state ->

            controller.onHandUpdated(
                HandSide.LEFT,
                state.trackingState == TrackingState.TRACKING,
                state.handJoints[HandJointType.THUMB_TIP],
                state.handJoints[HandJointType.INDEX_TIP]
            )
        }
    }

    launch {
        Hand.right(session).state.collect { state ->

            controller.onHandUpdated(
                HandSide.RIGHT,
                state.trackingState == TrackingState.TRACKING,
                state.handJoints[HandJointType.THUMB_TIP],
                state.handJoints[HandJointType.INDEX_TIP]
            )
        }
    }
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261217HandGrab3DTheme {

                val session = LocalSession.current

                if (LocalSpatialCapabilities.current.isSpatialUiEnabled) {

                    Subspace {
                        MySpatialContent(session) {
                            session?.scene?.requestHomeSpace()
                        }
                    }

                } else {

                    My2DContent {
                        session?.scene?.requestFullSpace()
                    }
                }
            }
        }
    }
}

/**
 * Full Space 側。
 */
@Composable
fun MySpatialContent(
    session: Session?,
    onRequestHomeSpace: () -> Unit
) {

    val context = LocalContext.current

    var hasPermission by remember { mutableStateOf(false) }
    var isConfigured by remember { mutableStateOf(false) }

    var status by remember {
        mutableStateOf("手のトラッキングの許可を待っています")
    }

    var controller by remember {
        mutableStateOf<GrabController?>(null)
    }

    // 1. HAND_TRACKING の実行時権限
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->

        hasPermission = granted

        if (!granted) {
            status = "HAND_TRACKING の権限が許可されませんでした"
        }
    }

    LaunchedEffect(Unit) {

        val current = ContextCompat.checkSelfPermission(
            context,
            HAND_TRACKING
        )

        if (current == PackageManager.PERMISSION_GRANTED) {
            hasPermission = true
        } else {
            permissionLauncher.launch(HAND_TRACKING)
        }
    }

    // 2. 両手のハンドトラッキングを有効化
    LaunchedEffect(session, hasPermission) {

        isConfigured = false

        if (session == null || !hasPermission) {
            return@LaunchedEffect
        }

        val newConfig = Config.Builder(session.config)
            .setHandTracking(HandTrackingMode.BOTH)
            .build()

        when (val result = session.configure(newConfig)) {

            is SessionConfigureSuccess -> {
                isConfigured = true
            }

            else -> {
                Log.w(TAG, "Failed to configure hand tracking: $result")
                status = "ハンドトラッキングを有効にできませんでした: $result"
            }
        }
    }

    // 3. 3Dモデルの読み込みとハンドトラッキング
    LaunchedEffect(session, isConfigured) {

        if (session == null || !isConfigured) {
            return@LaunchedEffect
        }

        if (!session.scene.spatialCapabilities.contains(
                SpatialCapability.SPATIAL_3D_CONTENT
            )
        ) {
            status = "SPATIAL_3D_CONTENT が使えません"
            return@LaunchedEffect
        }

        var duck: GltfModelEntity? = null

        try {

            val model = GltfModel.create(
                session,
                Paths.get(MODEL_PATH)
            )

            val entity = GltfModelEntity.create(
                session,
                model
            ).apply {
                parent = session.scene.activitySpace
            }

            duck = entity

            val grabController = GrabController(
                session,
                entity
            )

            controller = grabController

            status =
                "手を視界に入れると、手元にダックが出ます。" +
                        "つまんで移動、両手でつまんで広げると拡大、" +
                        "ひねると回転します"

            runHandGrab(session, grabController)

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            Log.e(TAG, "モデルの準備に失敗", e)
            status = "エラー: ${e.message}"

        } finally {

            duck?.setEnabled(false)
            duck?.parent = null
            controller = null
        }
    }

    // 4. 操作状態の表示とリセット
    SpatialPanel(
        SubspaceModifier
            .offset(x = (-420).dp)
            .width(480.dp)
            .height(420.dp)
            .resizable()
            .movable()
    ) {

        Surface {

            MainContent(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                status = status,
                rightHolding = controller?.rightHolding == true,
                leftHolding = controller?.leftHolding == true,
                scale = controller?.scale ?: INITIAL_SCALE,
                onReset = {
                    controller?.reset()
                }
            )
        }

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
 * Home Space 側の2D UI。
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
 * 状態表示とリセットボタン。
 */
@Composable
fun MainContent(
    modifier: Modifier = Modifier,
    status: String = "",
    rightHolding: Boolean = false,
    leftHolding: Boolean = false,
    scale: Float = INITIAL_SCALE,
    onReset: (() -> Unit)? = null
) {

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Text(
            text = stringResource(R.string.hello_android_xr)
        )

        if (status.isNotEmpty()) {

            Text(status)

            Text(
                "右手: ${if (rightHolding) "つかみ中" else "待機"}"
            )

            Text(
                "左手: ${if (leftHolding) "つかみ中" else "待機"}"
            )

            Text(
                "倍率: ${String.format(Locale.ROOT, "%.2f", scale)}"
            )
        }

        if (onReset != null) {

            Button(onClick = onReset) {

                Text("リセット（手元に呼ぶ）")
            }
        }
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

    OnePlanetAndroidXRSample261217HandGrab3DTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {

    OnePlanetAndroidXRSample261217HandGrab3DTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {

    OnePlanetAndroidXRSample261217HandGrab3DTheme {
        HomeSpaceIconButton(onClick = {})
    }
}
