package com.example.oneplanetandroidxrsample261222imagetracking

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.xr.arcore.AugmentedImage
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
import androidx.xr.runtime.AugmentedImageDatabase
import androidx.xr.runtime.AugmentedImageDatabaseEntryMode
import androidx.xr.runtime.Config
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionConfigureSuccess
import androidx.xr.runtime.manifest.SCENE_UNDERSTANDING_COARSE
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Quaternion
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.GltfModel
import androidx.xr.scenecore.GltfModelEntity
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261222imagetracking.ui.theme.OnePlanetAndroidXRSample261222ImageTrackingTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.nio.file.Paths
import java.util.Locale

/*
 * ■ 元サンプルからの主な修正点
 *   A. 権限を SCENE_UNDERSTANDING_FINE から SCENE_UNDERSTANDING_COARSE に変更した。
 *      AugmentedImageDatabase のリファレンスが必要な権限として挙げているのは COARSE のため。
 *      権限の要求は Compose の launcher に統一し、拒否後に再要求できるボタンを付けた。
 *   B. 画像のデコードを Dispatchers.Default に移した。
 *      元はメインスレッドで BitmapFactory.decodeResource をしており、UI が止まる原因になる。
 *      デコードは1回だけ行い、モード変更のたびにやり直さない。
 *   C. 3D モデルの生成を、トラッキング設定の LaunchedEffect から分離し、Session ごとに1回だけ作る。
 *      終了時は parent を null にして外す。(元は設定が変わるたびに増える作りで、破棄もしていなかった)
 *   D. 画像の購読を collectLatest にした。
 *      元は collect の中でさらに state.collect をしており、内側が終わらず、画像の入れ替わりを処理できなかった。
 *   E. session.configure の結果を確認するようにした(元は結果を見ていなかった)。
 *   F. Config.Builder(session.config) から作るようにした(元は Config.Builder() で、既存の設定を捨てていた)。
 *   G. CancellationException を握りつぶさないようにした(元は Throwable を catch していた)。
 *   H. 3D モデルは Full Space(isContent3dEnabled)のときだけ生成する。
 *   I. 画面テキストの更新を約10Hzに間引き、Log と文字列整形を毎フレーム実行しない。Locale.US を指定した。
 *   J. 追跡モード(DYNAMIC / STATIC)を画面で切り替えられるようにした。
 *   K. 画像が TRACKING でないときはモデルを隠す。
 *   L. 画面の状態を ImageUiState 1つにまとめた。
 */

private const val TAG = "IMAGE_TRACKING"

// 追跡対象の画像(res/drawable)と、その実寸の幅(m)。実物を印刷するときは、この幅に合わせる。
// R.drawable.* は AGP 8 以降「定数」ではないため、const は付けられない(const にするとこのエラーになる)。
private val TARGET_IMAGE_RES: Int = R.drawable.marker
private const val TARGET_IMAGE_WIDTH_METERS = 0.12f

// 画像に重ねる 3D モデル(assets/models/)。
private const val MODEL_DIR = "models"
private const val MODEL_FILE = "model.glb"

/**
 * 3D モデルの見た目の調整値。モデルを差し替えたときは、ここだけ変えればよい。
 *
 * - positionOffsetMeters : 画像の中心からのずれ(m)。画像の座標系で指定する。
 *                          画像の面から浮かせたいときは、画像の法線方向(多くは Y)に値を入れる。
 * - rotationEulerDegrees : 回転(度)。x = X軸まわり(pitch)、y = Y軸まわり(yaw)、z = Z軸まわり(roll)。
 *                          内部では YXZ(yaw → pitch → roll)の順で合成される。
 * - scale                : 拡大率。
 */
data class ModelAdjustment(
    val positionOffsetMeters: Vector3 = Vector3(0f, 0f, 0f),
    val rotationEulerDegrees: Vector3 = Vector3(0f, 0f, 0f),
    val scale: Float = 1f,
)

// ★ モデルごとの調整はここ。
private val MODEL_ADJUSTMENT = ModelAdjustment(
    positionOffsetMeters = Vector3(0f, -0.01f, 0f),
    rotationEulerDegrees = Vector3(-90f, 0f, 0f),
    scale = 0.125f,
)

// 調整値から作る「画像に対するモデルの相対姿勢」。毎回作り直さないよう、1回だけ作る。
private val MODEL_LOCAL_POSE: Pose = Pose(
    MODEL_ADJUSTMENT.positionOffsetMeters,
    Quaternion.fromEulerAngles(
        pitch = MODEL_ADJUSTMENT.rotationEulerDegrees.x,
        yaw = MODEL_ADJUSTMENT.rotationEulerDegrees.y,
        roll = MODEL_ADJUSTMENT.rotationEulerDegrees.z,
    ),
)

/** 追跡している画像の姿勢に、モデルの調整(位置・回転)を掛けた、モデルに設定する姿勢を返す。 */
private fun adjustedModelPose(trackedPose: Pose): Pose = trackedPose.compose(MODEL_LOCAL_POSE)

// 画面テキストの更新間隔の下限(ns)。約10Hz。
private const val UI_UPDATE_INTERVAL_NS = 100_000_000L

/** 画面に出す画像追跡の状態。 */
data class ImageUiState(
    val trackingAvailability: String = "Tracking: Idle",
    val poseText: String = "Pose: 未検出",
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261222ImageTrackingTheme {
                val context = LocalContext.current
                val session = LocalSession.current
                val capabilities = LocalSpatialCapabilities.current
                val isSpatialUiEnabled = capabilities.isSpatialUiEnabled
                val isContent3dEnabled = capabilities.isContent3dEnabled

                // --- 権限 ---
                var hasPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(context, SCENE_UNDERSTANDING_COARSE) ==
                                PackageManager.PERMISSION_GRANTED
                    )
                }
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    Log.d(TAG, "Permission result: granted=$granted")
                    hasPermission = granted
                }
                LaunchedEffect(Unit) {
                    if (!hasPermission) permissionLauncher.launch(SCENE_UNDERSTANDING_COARSE)
                }

                var trackingMode by remember {
                    mutableStateOf(AugmentedImageDatabaseEntryMode.DYNAMIC)
                }
                var uiState by remember { mutableStateOf(ImageUiState()) }
                var targetBitmap by remember { mutableStateOf<Bitmap?>(null) }
                var modelEntity by remember { mutableStateOf<GltfModelEntity?>(null) }

                // Effect A: 追跡対象の画像を、バックグラウンドで1回だけデコードする。
                LaunchedEffect(Unit) {
                    try {
                        targetBitmap = loadTargetBitmap(context)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to decode target image", e)
                        uiState = ImageUiState(trackingAvailability = "Image Err: ${e.message}")
                    }
                }

                // Effect B: 3D モデルを Session ごとに1回だけ作り、終了時に外す。
                LaunchedEffect(session, isContent3dEnabled) {
                    if (session == null || !isContent3dEnabled) return@LaunchedEffect
                    var entity: GltfModelEntity? = null
                    try {
                        val gltfModel = GltfModel.create(session, Paths.get(MODEL_DIR, MODEL_FILE))
                        entity = GltfModelEntity.create(session, gltfModel, Pose.Identity).apply {
                            parent = session.scene.activitySpace
                            setScale(MODEL_ADJUSTMENT.scale)
                            setEnabled(false)
                        }
                        modelEntity = entity
                        awaitCancellation() // Effect が破棄されるまで保持する
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to load model", e)
                        uiState = uiState.copy(
                            trackingAvailability = "Model Err: ${e.javaClass.simpleName}: ${e.message}"
                        )
                    } finally {
                        modelEntity = null
                        entity?.setEnabled(false)
                        entity?.parent = null
                    }
                }

                // Effect C: 画像データベースを構成し、追跡中の画像を購読する。
                LaunchedEffect(session, hasPermission, targetBitmap, trackingMode) {
                    if (session == null) return@LaunchedEffect
                    if (!hasPermission) {
                        uiState = ImageUiState(trackingAvailability = "SCENE_UNDERSTANDING_COARSE 権限が必要です")
                        return@LaunchedEffect
                    }
                    val bitmap = targetBitmap ?: return@LaunchedEffect // デコード完了を待つ
                    try {
                        val database = AugmentedImageDatabase().apply {
                            addAugmentedImageDatabaseEntry(
                                mode = trackingMode,
                                bitmap = bitmap,
                                widthInMeters = TARGET_IMAGE_WIDTH_METERS,
                            )
                        }
                        val config = Config.Builder(session.config)
                            .setAugmentedImageDatabase(database)
                            .build()
                        Log.d(TAG, "configure: mode=$trackingMode")
                        if (session.configure(config) !is SessionConfigureSuccess) {
                            uiState = ImageUiState(trackingAvailability = "Tracking Err: 構成に失敗しました")
                            return@LaunchedEffect
                        }
                        uiState = ImageUiState(trackingAvailability = "Tracking: Configured ($trackingMode)")

                        var lastUiNs = 0L

                        // collectLatest: 新しい画像一覧が来たら、前の state の購読を打ち切る。
                        AugmentedImage.subscribe(session).collectLatest { images ->
                            val target = images.firstOrNull()
                            if (target == null) {
                                modelEntity?.setEnabled(false)
                                uiState = ImageUiState(trackingAvailability = "Tracking: 対象なし")
                                return@collectLatest
                            }
                            target.state.collect { state ->
                                val pose = session.scene.perceptionSpace
                                    .transformPoseTo(state.centerPose, session.scene.activitySpace)
                                modelEntity?.apply {
                                    setPose(adjustedModelPose(pose))
                                    setEnabled(state.trackingState == TrackingState.TRACKING)
                                }

                                // 画面テキストは間引く。
                                val now = System.nanoTime()
                                if (now - lastUiNs < UI_UPDATE_INTERVAL_NS) return@collect
                                lastUiNs = now

                                val t = pose.translation
                                val r = pose.rotation
                                uiState = ImageUiState(
                                    trackingAvailability = "Tracking: 検出中 (${images.size}件, state=${state.trackingState})",
                                    poseText = String.format(
                                        Locale.US,
                                        "Pos: x=%.3f, y=%.3f, z=%.3f | Rot: x=%.2f, y=%.2f, z=%.2f, w=%.2f",
                                        t.x, t.y, t.z, r.x, r.y, r.z, r.w
                                    ),
                                )
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "configure or subscribe failed", e)
                        uiState = ImageUiState(
                            trackingAvailability = "Tracking Err: ${e.javaClass.simpleName}: ${e.message}"
                        )
                    } finally {
                        modelEntity?.setEnabled(false)
                    }
                }

                if (isSpatialUiEnabled) {
                    Subspace {
                        MySpatialContent(
                            session = session,
                            trackingMode = trackingMode,
                            hasPermission = hasPermission,
                            uiState = uiState,
                            onSelectTrackingMode = { trackingMode = it },
                            onRequestPermission = { permissionLauncher.launch(SCENE_UNDERSTANDING_COARSE) },
                            onRequestHomeSpace = { session?.scene?.requestHomeSpace() },
                        )
                    }
                } else {
                    My2DContent(
                        session = session,
                        trackingMode = trackingMode,
                        hasPermission = hasPermission,
                        uiState = uiState,
                        onSelectTrackingMode = { trackingMode = it },
                        onRequestPermission = { permissionLauncher.launch(SCENE_UNDERSTANDING_COARSE) },
                        onRequestFullSpace = { session?.scene?.requestFullSpace() },
                    )
                }
            }
        }
    }
}

/**
 * 追跡対象の画像を ARGB_8888 の Bitmap として読み込む。
 * AugmentedImageDatabase は ARGB_8888 以外の Bitmap を受け付けない(IllegalArgumentException)。
 * inScaled = false にして、画面密度による拡大縮小を防ぐ。重い処理なので Default ディスパッチャで実行する。
 */
private suspend fun loadTargetBitmap(context: Context): Bitmap = withContext(Dispatchers.Default) {
    val options = BitmapFactory.Options().apply {
        inScaled = false
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val raw = BitmapFactory.decodeResource(context.resources, TARGET_IMAGE_RES, options)
        ?: error("Bitmap decode failed")
    if (raw.config == Bitmap.Config.ARGB_8888) {
        raw
    } else {
        val converted = raw.copy(Bitmap.Config.ARGB_8888, false) ?: error("Bitmap convert failed")
        raw.recycle()
        converted
    }
}

@Composable
fun MySpatialContent(
    session: Session?,
    trackingMode: AugmentedImageDatabaseEntryMode,
    hasPermission: Boolean,
    uiState: ImageUiState,
    onSelectTrackingMode: (AugmentedImageDatabaseEntryMode) -> Unit,
    onRequestPermission: () -> Unit,
    onRequestHomeSpace: () -> Unit,
) {
    SpatialPanel(SubspaceModifier.width(1280.dp).height(800.dp).resizable().movable()) {
        Surface {
            MainContent(
                session = session,
                trackingMode = trackingMode,
                hasPermission = hasPermission,
                uiState = uiState,
                onSelectTrackingMode = onSelectTrackingMode,
                onRequestPermission = onRequestPermission,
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
                modifier = Modifier.size(56.dp)
            )
        }
    }
}

@Composable
fun My2DContent(
    session: Session? = LocalSession.current,
    trackingMode: AugmentedImageDatabaseEntryMode = AugmentedImageDatabaseEntryMode.DYNAMIC,
    hasPermission: Boolean = true,
    uiState: ImageUiState = ImageUiState(trackingAvailability = "Tracking: Preview"),
    onSelectTrackingMode: (AugmentedImageDatabaseEntryMode) -> Unit = {},
    onRequestPermission: () -> Unit = {},
    onRequestFullSpace: () -> Unit,
) {
    Surface {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MainContent(
                session = session,
                trackingMode = trackingMode,
                hasPermission = hasPermission,
                uiState = uiState,
                onSelectTrackingMode = onSelectTrackingMode,
                onRequestPermission = onRequestPermission,
                modifier = Modifier
                    .weight(1f)
                    .padding(48.dp),
            )
            // Preview は XR セッションを持たないので出さない。
            if (session != null) {
                FullSpaceIconButton(
                    onClick = onRequestFullSpace,
                    modifier = Modifier.padding(32.dp)
                )
            }
        }
    }
}

@Composable
fun MainContent(
    modifier: Modifier = Modifier,
    session: Session? = null,
    trackingMode: AugmentedImageDatabaseEntryMode = AugmentedImageDatabaseEntryMode.DYNAMIC,
    hasPermission: Boolean = true,
    uiState: ImageUiState = ImageUiState(),
    onSelectTrackingMode: (AugmentedImageDatabaseEntryMode) -> Unit = {},
    onRequestPermission: () -> Unit = {},
) {
    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
        Text(text = stringResource(R.string.hello_android_xr))
        Text(
            text = if (session != null) "XR Session: Available" else "XR Session: null",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 12.dp)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Text("Mode:", style = MaterialTheme.typography.bodyMedium)
            FilterChip(
                selected = trackingMode == AugmentedImageDatabaseEntryMode.DYNAMIC,
                onClick = { onSelectTrackingMode(AugmentedImageDatabaseEntryMode.DYNAMIC) },
                label = { Text("DYNAMIC") },
            )
            FilterChip(
                selected = trackingMode == AugmentedImageDatabaseEntryMode.STATIC,
                onClick = { onSelectTrackingMode(AugmentedImageDatabaseEntryMode.STATIC) },
                label = { Text("STATIC") },
            )
        }

        // 権限が拒否されたとき、再要求できる導線。
        if (!hasPermission) {
            Button(onClick = onRequestPermission, modifier = Modifier.padding(top = 12.dp)) {
                Text("権限を許可する")
            }
        }

        Text(
            text = uiState.trackingAvailability,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 12.dp)
        )
        Text(
            text = uiState.poseText,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
fun FullSpaceIconButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            painter = painterResource(id = R.drawable.ic_full_space_switch),
            contentDescription = stringResource(R.string.switch_to_full_space),
        )
    }
}

@Composable
fun HomeSpaceIconButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalIconButton(onClick = onClick, modifier = modifier) {
        Icon(
            painter = painterResource(id = R.drawable.ic_home_space_switch),
            contentDescription = stringResource(R.string.switch_to_home_space),
        )
    }
}

@PreviewLightDark
@Composable
fun My2dContentPreview() {
    OnePlanetAndroidXRSample261222ImageTrackingTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261222ImageTrackingTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261222ImageTrackingTheme {
        HomeSpaceIconButton(onClick = {})
    }
}