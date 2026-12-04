package com.example.oneplanetandroidxrsample261212anchorspace

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.widget.TextView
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
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.xr.arcore.Anchor
import androidx.xr.arcore.AnchorCreateResourcesExhausted
import androidx.xr.arcore.AnchorCreateSuccess
import androidx.xr.arcore.AnchorCreateTrackingUnavailable
import androidx.xr.arcore.ArDevice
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
import androidx.xr.runtime.DeviceTrackingMode
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionConfigureSuccess
import androidx.xr.runtime.math.IntSize2d
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.AnchorSpace
import androidx.xr.scenecore.GltfModel
import androidx.xr.scenecore.GltfModelEntity
import androidx.xr.scenecore.PanelEntity
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261212anchorspace.ui.theme.OnePlanetAndroidXRSample261212AnchorSpaceTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.nio.file.Paths

private const val TAG = "AnchorSpaceSample"

private const val HEAD_TRACKING_PERMISSION =
    "android.permission.HEAD_TRACKING"

private const val SCENE_UNDERSTANDING_PERMISSION =
    "android.permission.SCENE_UNDERSTANDING_COARSE"

// デバイスのトラッキング開始を待つ時間
private const val DEVICE_TRACKING_TIMEOUT_MS = 10_000L

// トラッキング状態を確認する間隔
private const val DEVICE_TRACKING_INTERVAL_MS = 100L

// デバイス正面に配置する距離
private const val ANCHOR_DISTANCE = 0.8f

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261212AnchorSpaceTheme {
                val session = LocalSession.current

                if (LocalSpatialCapabilities.current.isSpatialUiEnabled) {
                    Subspace {
                        MySpatialContent(
                            session = session,
                            onRequestHomeSpace = {
                                session?.scene?.requestHomeSpace()
                            },
                        )
                    }
                } else {
                    My2DContent(
                        onRequestFullSpace = {
                            session?.scene?.requestFullSpace()
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun MySpatialContent(
    session: Session?,
    onRequestHomeSpace: () -> Unit,
) {
    SpatialPanel(
        SubspaceModifier
            .width(1280.dp)
            .height(800.dp)
            .resizable()
            .movable(),
    ) {
        Surface {
            MainContent(
                session = session,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(48.dp),
            )
        }

        Orbiter(
            anchorPoint = OrbiterAnchorPoint.TopEnd,
            offset = DpVolumeOffset(y = 20.dp),
            shape = SpatialRoundedCornerShape(CornerSize(28.dp)),
        ) {
            HomeSpaceIconButton(
                onClick = onRequestHomeSpace,
                modifier = Modifier,
            )
        }
    }
}

@Composable
fun My2DContent(
    onRequestFullSpace: () -> Unit,
) {
    Surface {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MainContent(
                session = null,
                modifier = Modifier.padding(48.dp),
            )

            if (LocalSession.current != null) {
                FullSpaceIconButton(
                    onClick = onRequestFullSpace,
                    modifier = Modifier.padding(32.dp),
                )
            }
        }
    }
}

@Composable
fun MainContent(
    session: Session?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var anchorState by remember {
        mutableStateOf<Anchor?>(null)
    }

    var anchorSpaceState by remember {
        mutableStateOf<AnchorSpace?>(null)
    }

    var panelEntityState by remember {
        mutableStateOf<PanelEntity?>(null)
    }

    var gltfEntityState by remember {
        mutableStateOf<GltfModelEntity?>(null)
    }

    var gltfModelState by remember {
        mutableStateOf<GltfModel?>(null)
    }

    var isCreating by remember {
        mutableStateOf(false)
    }

    var status by remember {
        mutableStateOf("準備完了")
    }

    // 権限確認
    var hasPermissions by remember {
        mutableStateOf(
            context.checkSelfPermission(HEAD_TRACKING_PERMISSION) ==
                    PackageManager.PERMISSION_GRANTED &&
                    context.checkSelfPermission(SCENE_UNDERSTANDING_PERMISSION) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { results ->
            hasPermissions =
                results[HEAD_TRACKING_PERMISSION] == true &&
                        results[SCENE_UNDERSTANDING_PERMISSION] == true

            status = if (hasPermissions) {
                "権限が許可されました"
            } else {
                "必要な権限を許可してください"
            }
        }

    // XR セッションの DeviceTracking を有効にする
    fun configureXRSession(activeSession: Session): Boolean {
        return try {
            val config = Config.Builder(activeSession.config)
                .setDeviceTracking(DeviceTrackingMode.SPATIAL)
                .build()

            val result = activeSession.configure(config)

            Log.d(TAG, "configureResult = $result")
            Log.d(TAG, "session.config = ${activeSession.config}")

            if (result is SessionConfigureSuccess) {
                Log.d(TAG, "DeviceTrackingMode.SPATIAL enabled")
                true
            } else {
                status = "XR セッション設定に失敗しました: $result"
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "configureXRSession failed", e)
            status = "XR セッション設定エラー: ${e.message}"
            false
        }
    }

    // ArDevice が TRACKING になるまで待つ
    suspend fun waitForDeviceTracking(
        activeSession: Session,
    ): androidx.xr.arcore.ArDevice.State? {

        val arDevice = ArDevice.getInstance(activeSession)

        val startTime = System.currentTimeMillis()

        while (
            System.currentTimeMillis() - startTime <
            DEVICE_TRACKING_TIMEOUT_MS
        ) {
            val deviceState = arDevice.state.value

            Log.d(
                TAG,
                "Device trackingState = ${deviceState.trackingState}",
            )

            Log.d(
                TAG,
                "Device pose = ${deviceState.devicePose}",
            )

            if (deviceState.trackingState == TrackingState.TRACKING) {
                Log.d(TAG, "Device tracking started")
                return deviceState
            }

            delay(DEVICE_TRACKING_INTERVAL_MS)
        }

        Log.w(TAG, "Device tracking timeout")

        return null
    }

    // AnchorSpace を作成する
    fun createAnchorSpace() {
        val activeSession = session

        if (activeSession == null) {
            status = "XR Session が利用できません"
            return
        }

        if (!hasPermissions) {
            status = "必要な権限を許可してください"

            permissionLauncher.launch(
                arrayOf(
                    HEAD_TRACKING_PERMISSION,
                    SCENE_UNDERSTANDING_PERMISSION,
                ),
            )
            return
        }

        if (anchorSpaceState != null) {
            status = "AnchorSpace はすでに作成されています"
            return
        }

        if (isCreating) {
            return
        }

        isCreating = true

        scope.launch {
            try {
                status = "XR セッションを設定しています..."

                // DeviceTrackingMode.SPATIAL を設定
                if (!configureXRSession(activeSession)) {
                    return@launch
                }

                // TRACKING になるまで待機
                status = "デバイスのトラッキング開始を待っています..."

                val deviceState = waitForDeviceTracking(activeSession)

                if (deviceState == null) {
                    status =
                        "デバイスのトラッキングが開始されませんでした。周囲を確認して再試行してください"

                    return@launch
                }

                // TRACKING が確立した時点の Pose を使用
                val devicePose = deviceState.devicePose

                Log.d(TAG, "Anchor base devicePose = $devicePose")

                // デバイスの正面 0.8m に Anchor を作成
                val anchorPose = devicePose compose Pose(
                    translation = Vector3(
                        0f,
                        0f,
                        -ANCHOR_DISTANCE,
                    ),
                )

                Log.d(TAG, "Anchor pose = $anchorPose")

                status = "アンカーを作成しています..."

                when (
                    val result = Anchor.create(
                        activeSession,
                        anchorPose,
                    )
                ) {
                    is AnchorCreateSuccess -> {
                        val anchor = result.anchor

                        anchorState = anchor

                        // Anchor を親とする AnchorSpace を作成
                        val anchorSpace = AnchorSpace.create(
                            activeSession,
                            anchor,
                        )

                        anchorSpaceState = anchorSpace

                        Log.d(TAG, "AnchorSpace created")

                        // AnchorSpace 内にテキストパネルを作成
                        val textView = TextView(context).apply {
                            text = "Avocado Anchor Space"
                            textSize = 28f
                            setTextColor(Color.WHITE)
                            gravity = Gravity.CENTER
                            setBackgroundColor(Color.DKGRAY)
                        }

                        val panel = PanelEntity.create(
                            session = activeSession,
                            view = textView,
                            pixelDimensions = IntSize2d(
                                640,
                                360,
                            ),
                            name = "AnchorSpacePanel",
                            pose = Pose(
                                translation = Vector3(
                                    -0.05f,
                                    0f,
                                    0f,
                                ),
                            ),
                            parent = null,
                        )

                        anchorSpace.addChild(panel)
                        panelEntityState = panel

                        // Avocado.glb を読み込む
                        status = "Avocado.glb を読み込んでいます..."

                        val model = GltfModel.create(
                            activeSession,
                            Paths.get("models/Avocado.glb"),
                        )

                        gltfModelState = model

                        val gltfEntity = GltfModelEntity.create(
                            session = activeSession,
                            model = model,
                            pose = Pose(
                                translation = Vector3(
                                    0.05f,
                                    0f,
                                    0f,
                                ),
                            ),
                            parent = null,
                        )

                        gltfEntity.setScale(1.5f)
                        gltfEntity.setEnabled(true)

                        anchorSpace.addChild(gltfEntity)
                        gltfEntityState = gltfEntity

                        status = "AnchorSpace を作成しました"

                        Log.d(TAG, "Avocado model attached")
                    }

                    is AnchorCreateTrackingUnavailable -> {
                        status =
                            "アンカーを作成できませんでした。トラッキングが利用できません"

                        Log.w(TAG, "AnchorCreateTrackingUnavailable")
                    }

                    is AnchorCreateResourcesExhausted -> {
                        status = "アンカーリソースの上限に達しました"

                        Log.w(TAG, "AnchorCreateResourcesExhausted")
                    }

                    else -> {
                        status =
                            "アンカー作成に失敗しました: ${result::class.simpleName}"

                        Log.e(TAG, "Anchor creation failed: $result")
                    }
                }
            } catch (e: Throwable) {
                Log.e(TAG, "createAnchorSpace failed", e)

                status =
                    "作成エラー: ${e::class.simpleName}: ${e.message}"

                // 作成途中で例外が発生した場合も後始末
                runCatching {
                    gltfEntityState?.parent = null
                    panelEntityState?.parent = null
                    gltfModelState?.close()
                    anchorState?.detach()
                }

                gltfEntityState = null
                panelEntityState = null
                gltfModelState = null
                anchorSpaceState = null
                anchorState = null
            } finally {
                isCreating = false
            }
        }
    }

    // AnchorSpace を解除する
    fun releaseAnchorSpace() {
        if (isCreating) {
            status = "作成処理中は解除できません"
            return
        }

        try {
            // GLTF Entity を切り離す
            gltfEntityState?.let { entity ->
                entity.parent = null
                entity.setEnabled(false)
            }

            // Panel Entity を切り離す
            panelEntityState?.let { panel ->
                panel.parent = null
                panel.setEnabled(false)
            }

            // GLTF Model を解放
            gltfModelState?.close()

            // Anchor を解除
            anchorState?.detach()

            gltfEntityState = null
            panelEntityState = null
            gltfModelState = null
            anchorSpaceState = null
            anchorState = null

            status = "AnchorSpace を解除しました"

            Log.d(TAG, "AnchorSpace released")
        } catch (e: Throwable) {
            Log.e(TAG, "releaseAnchorSpace failed", e)

            status =
                "解除エラー: ${e::class.simpleName}: ${e.message}"
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.hello_android_xr),
            style = MaterialTheme.typography.headlineSmall,
        )

        Text(
            text = "状態: $status",
            style = MaterialTheme.typography.bodyMedium,
        )

        if (!hasPermissions) {
            Button(
                onClick = {
                    permissionLauncher.launch(
                        arrayOf(
                            HEAD_TRACKING_PERMISSION,
                            SCENE_UNDERSTANDING_PERMISSION,
                        ),
                    )
                },
            ) {
                Text("必要な権限を許可")
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = ::createAnchorSpace,
                enabled = session != null &&
                        anchorSpaceState == null &&
                        !isCreating,
            ) {
                Text(
                    if (isCreating) {
                        "作成中..."
                    } else {
                        "AnchorSpaceを作成"
                    },
                )
            }

            Button(
                onClick = ::releaseAnchorSpace,
                enabled = anchorSpaceState != null && !isCreating,
            ) {
                Text("AnchorSpaceを解除")
            }
        }
    }
}

@Composable
fun FullSpaceIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.material3.IconButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        androidx.compose.material3.Icon(
            painter = painterResource(
                id = R.drawable.ic_full_space_switch,
            ),
            contentDescription = stringResource(
                R.string.switch_to_full_space,
            ),
        )
    }
}

@Composable
fun HomeSpaceIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.material3.FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        androidx.compose.material3.Icon(
            painter = painterResource(
                id = R.drawable.ic_home_space_switch,
            ),
            contentDescription = stringResource(
                R.string.switch_to_home_space,
            ),
        )
    }
}

@PreviewLightDark
@Composable
fun My2dContentPreview() {
    OnePlanetAndroidXRSample261212AnchorSpaceTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261212AnchorSpaceTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261212AnchorSpaceTheme {
        HomeSpaceIconButton(onClick = {})
    }
}