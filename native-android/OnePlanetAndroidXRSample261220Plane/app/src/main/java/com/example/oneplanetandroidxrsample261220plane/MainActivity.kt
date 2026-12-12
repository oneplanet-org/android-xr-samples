package com.example.oneplanetandroidxrsample261220plane

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.xr.arcore.Plane
import androidx.xr.arcore.PlaneLabel
import androidx.xr.compose.platform.LocalSession
import androidx.xr.compose.platform.LocalSpatialCapabilities
import androidx.xr.compose.spatial.Orbiter
import androidx.xr.compose.spatial.OrbiterAnchorPoint
import androidx.xr.compose.spatial.Subspace
import androidx.xr.compose.subspace.SpatialPanel
import androidx.xr.compose.subspace.layout.SpatialRoundedCornerShape
import androidx.xr.compose.subspace.layout.SubspaceModifier
import androidx.xr.compose.subspace.layout.height as subspaceHeight
import androidx.xr.compose.subspace.layout.movable
import androidx.xr.compose.subspace.layout.resizable
import androidx.xr.compose.subspace.layout.width
import androidx.xr.compose.unit.DpVolumeOffset
import androidx.xr.runtime.Config
import androidx.xr.runtime.PlaneTrackingMode
import androidx.xr.runtime.SessionConfigureSuccess
import androidx.xr.runtime.math.FloatSize2d
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Quaternion
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.PanelEntity
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261220plane.ui.theme.OnePlanetAndroidXRSample261220PlaneTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * ■ 処理順(各ステップは前のステップに依存するため入れ替え不可)
 *   1. 権限を取る
 *   2. セッションで平面検出を有効化
 *   3. 平面を購読
 *   4. 平面ごとにパネルを作り、平面の位置へ追従させる
 *
 * ■ 落ちる原因の修正点(元サンプルからの変更)
 *   A. パネルのサイズに上限を設けた(最大の原因)。
 *      PanelEntity は寸法(m)に比例した大きさの描画バッファを確保する。
 *      広い床や壁(数m〜十数m)をそのまま渡すと巨大バッファになりメモリ逼迫 → signal 9 で落ちる。
 *   B. 可視化対象の入れ替わりを抑えた。
 *      面積順で毎回選び直すと、順位が揺れるたびにパネルの生成・破棄が繰り返され、
 *      解放が追いつかずメモリが増える。表示中の平面を優先して残す方式に変更。
 *   C. ComposeView の composition を破棄時に dispose するようにした(リーク対策)。
 *   D. remember 内での副作用(エンティティ生成)をやめ、DisposableEffect で生成・破棄を対にした。
 *   E. 平面の姿勢が毎フレーム変わるたびに PlaneVisualizer が再コンポーズされていたのを、
 *      「量子化したサイズが変わったときだけ」反応するように変更した。
 *   F. 数値フォーマットに Locale.US を指定(端末ロケールによる小数点の揺れ防止)。
 */

private const val SCENE_UNDERSTANDING_COARSE_PERMISSION =
    "android.permission.SCENE_UNDERSTANDING_COARSE"

// 可視化する平面数の上限。
private const val MAX_VISUALIZED_PLANES = 12

// 平面パネルの文字サイズ(sp)。見づらければここだけ変える。
private const val PANEL_FONT_TITLE_SP = 40f
private const val PANEL_FONT_BODY_SP = 32f
private const val PANEL_FONT_DEBUG_SP = 22f

// 1枚のパネルの寸法の下限・上限(m)。上限が OOM 対策の要。
private const val MIN_PANEL_METERS = 0.1f
private const val MAX_PANEL_METERS = 2.0f

// ポーズ更新の閾値と間隔(約30Hz)。
private const val MIN_MOVE_METERS = 0.02f
private const val MIN_ROT_DOT_DIFF = 0.002f
private const val MIN_POSE_UPDATE_INTERVAL_NS = 33_000_000L

// 比較用の固定パネルを出すか。不要なら false のままでよい。
private const val SHOW_DEBUG_FRONT_PANEL = false

// パネル(XY 面・法線 +Z)を平面(XZ 面・法線 +Y)に合わせる回転。X 軸まわり -90°。
// [未検証] 平面の法線が Y 軸という前提は ARCore の慣習。見た目がおかしければこの1行を差し替える。
private val PANEL_TO_PLANE_ROTATION = Quaternion(-0.70710678f, 0f, 0f, 0.70710678f)

/** 一覧表示用の平面スナップショット。 */
data class DetectedPlaneUiModel(
    val id: String,
    val label: PlaneLabel,
    val widthMeters: Float,
    val heightMeters: Float,
    val centerPose: Pose? = null,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261220PlaneTheme {
                val context = LocalContext.current
                val session = LocalSession.current

                var hasPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(
                            context,
                            SCENE_UNDERSTANDING_COARSE_PERMISSION
                        ) == PackageManager.PERMISSION_GRANTED
                    )
                }
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted -> hasPermission = granted }

                var isPlaneTrackingEnabled by remember { mutableStateOf(false) }
                var statusMessage by remember { mutableStateOf("初期化中...") }
                var detectedPlanes by remember {
                    mutableStateOf<List<DetectedPlaneUiModel>>(emptyList())
                }
                var rawPlanes by remember { mutableStateOf<List<Plane>>(emptyList()) }

                // 1. 権限要求
                LaunchedEffect(Unit) {
                    if (!hasPermission) {
                        permissionLauncher.launch(SCENE_UNDERSTANDING_COARSE_PERMISSION)
                    }
                }

                // 2. 平面検出を有効化
                LaunchedEffect(session, hasPermission) {
                    if (!hasPermission) {
                        isPlaneTrackingEnabled = false
                        statusMessage = "SCENE_UNDERSTANDING_COARSE 権限が必要です"
                        return@LaunchedEffect
                    }
                    if (session == null) {
                        isPlaneTrackingEnabled = false
                        statusMessage = "XR セッションが利用できません"
                        return@LaunchedEffect
                    }
                    val newConfig = Config.Builder(session.config)
                        .setPlaneTracking(PlaneTrackingMode.HORIZONTAL_AND_VERTICAL)
                        .build()
                    when (session.configure(newConfig)) {
                        is SessionConfigureSuccess -> {
                            isPlaneTrackingEnabled = true
                            statusMessage = "平面トラッキング有効(水平・垂直)"
                        }
                        else -> {
                            isPlaneTrackingEnabled = false
                            statusMessage = "平面トラッキングの構成に失敗しました"
                        }
                    }
                }

                // 3. 平面を購読
                LaunchedEffect(session, isPlaneTrackingEnabled) {
                    if (session != null && isPlaneTrackingEnabled) {
                        Plane.subscribe(session).collect { planes ->
                            // 面積を1回ずつだけ計算して並べ替える。
                            val withArea = planes.map { plane ->
                                val ext = plane.state.value.extents
                                plane to (ext.width * ext.height)
                            }.sortedByDescending { it.second }

                            // [修正B] 表示中の平面を優先して残し、空き枠だけ大きい順に埋める。
                            rawPlanes = selectVisualizedPlanes(
                                current = rawPlanes,
                                candidates = withArea,
                            )

                            detectedPlanes = withArea.mapIndexed { idx, (plane, _) ->
                                val state = plane.state.value
                                DetectedPlaneUiModel(
                                    id = "${plane.hashCode()}_$idx",
                                    label = state.label,
                                    widthMeters = state.extents.width,
                                    heightMeters = state.extents.height,
                                    centerPose = state.centerPose,
                                )
                            }
                        }
                    }
                }

                if (LocalSpatialCapabilities.current.isSpatialUiEnabled) {
                    Subspace {
                        MySpatialContent(
                            statusMessage = statusMessage,
                            planes = detectedPlanes,
                            hasPermission = hasPermission,
                            onRequestPermission = {
                                permissionLauncher.launch(SCENE_UNDERSTANDING_COARSE_PERMISSION)
                            },
                            onRequestHomeSpace = { session?.scene?.requestHomeSpace() }
                        )
                    }

                    if (SHOW_DEBUG_FRONT_PANEL) {
                        DebugFrontPanel(planeCount = detectedPlanes.size)
                    }

                    // 4. 平面ごとの可視化(Subspace の外に置く)
                    rawPlanes.forEach { plane ->
                        key(plane) { PlaneVisualizer(plane) }
                    }
                } else {
                    My2DContent(
                        statusMessage = statusMessage,
                        planes = detectedPlanes,
                        hasPermission = hasPermission,
                        onRequestPermission = {
                            permissionLauncher.launch(SCENE_UNDERSTANDING_COARSE_PERMISSION)
                        },
                        onRequestFullSpace = { session?.scene?.requestFullSpace() }
                    )
                }
            }
        }
    }
}

/**
 * 可視化対象の選定。
 * 現在表示中で、まだ存在する平面を先に残し、空き枠を面積の大きい順で埋める。
 */
private fun selectVisualizedPlanes(
    current: List<Plane>,
    candidates: List<Pair<Plane, Float>>,
): List<Plane> {
    val areaOf = candidates.associate { it.first to it.second }
    val result = current.filter { it in areaOf }.take(MAX_VISUALIZED_PLANES).toMutableList()

    // 空き枠は面積の大きい順に埋める。
    for ((plane, _) in candidates) {
        if (result.size >= MAX_VISUALIZED_PLANES) break
        if (plane !in result) result.add(plane)
    }

    // 枠が満杯でも、表示中の最小の平面より明らかに大きい(1.5倍超)新規平面があれば入れ替える。
    // 初期に検出された小さな断片で枠が埋まり、机などが出なくなるのを防ぐ。
    for ((plane, area) in candidates) {
        if (plane in result) continue
        val smallest = result.minByOrNull { areaOf[it] ?: 0f } ?: break
        if (area > (areaOf[smallest] ?: 0f) * 1.5f) {
            result[result.indexOf(smallest)] = plane
        } else {
            break // candidates は面積降順なので、以降も条件を満たさない
        }
    }
    return result
}

/** ComposeView を作る。Activity 外で使うため ViewTreeOwner を手動設定する。 */
private fun createComposeView(
    activity: ComponentActivity,
    content: @Composable () -> Unit,
): ComposeView = ComposeView(activity).apply {
    setViewTreeLifecycleOwner(activity)
    setViewTreeSavedStateRegistryOwner(activity)
    setViewTreeViewModelStoreOwner(activity)
    setContent(content)
}

/** パネルの後始末。親から外し、composition も破棄する。 */
private fun releasePanel(entity: PanelEntity, view: ComposeView) {
    entity.parent = null
    view.disposeComposition()
}

/** 目の前 1.2m に出す比較用パネル(SHOW_DEBUG_FRONT_PANEL = true のときだけ使う)。 */
@Composable
private fun DebugFrontPanel(planeCount: Int) {
    val session = LocalSession.current ?: return
    val activity = LocalActivity.current as? ComponentActivity ?: return
    val countState = remember { mutableStateOf(planeCount) }
    countState.value = planeCount

    DisposableEffect(session) {
        val composeView = createComposeView(activity) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xCC00E5FF)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "DEBUG 平面数: ${countState.value}",
                    color = Color.Black,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        val entity = PanelEntity.create(
            session = session,
            view = composeView,
            dimensions = FloatSize2d(width = 0.6f, height = 0.3f),
            name = "DebugFrontPanel",
            pose = Pose(Vector3(0f, 0f, -1.2f), Quaternion.Identity),
        )
        entity.parent = session.scene.activitySpace
        onDispose { releasePanel(entity, composeView) }
    }
}

/** 0.1m 刻みに丸め、[MIN_PANEL_METERS, MAX_PANEL_METERS] に収める。NaN/Inf は下限扱い。 */
private fun quantize(v: Float): Float {
    if (!v.isFinite()) return MIN_PANEL_METERS
    return ((v * 10f).roundToInt() / 10f).coerceIn(MIN_PANEL_METERS, MAX_PANEL_METERS)
}

private fun hasSignificantPoseChange(prev: Pose?, next: Pose): Boolean {
    if (prev == null) return true
    val dx = prev.translation.x - next.translation.x
    val dy = prev.translation.y - next.translation.y
    val dz = prev.translation.z - next.translation.z
    if (dx * dx + dy * dy + dz * dz >= MIN_MOVE_METERS * MIN_MOVE_METERS) return true

    val dot = abs(
        prev.rotation.x * next.rotation.x +
                prev.rotation.y * next.rotation.y +
                prev.rotation.z * next.rotation.z +
                prev.rotation.w * next.rotation.w
    ).coerceAtMost(1f)
    return (1f - dot) >= MIN_ROT_DOT_DIFF
}

private class PlaneVisualHolder(
    val composeView: ComposeView,
    val panelEntity: PanelEntity,
)

/** 平面1枚を、検出した位置に重ねて表示する。 */
@Composable
private fun PlaneVisualizer(plane: Plane) {
    val session = LocalSession.current ?: return
    val activity = LocalActivity.current as? ComponentActivity ?: return

    val debugText = remember(plane) { mutableStateOf("") }
    var holder by remember(session, plane) { mutableStateOf<PlaneVisualHolder?>(null) }

    // [修正C,D] 生成と破棄を DisposableEffect で対にする。
    DisposableEffect(session, plane) {
        val initial = plane.state.value.extents
        val composeView = createComposeView(activity) {
            // 平面の最新状態は Compose 内で購読(PlaneVisualizer 本体は再コンポーズさせない)。
            val s by plane.state.collectAsState()
            val debug by debugText
            PlaneMarkerCard(
                label = s.label,
                width = s.extents.width,
                height = s.extents.height,
                debug = debug,
            )
        }
        val entity = PanelEntity.create(
            session = session,
            view = composeView,
            dimensions = FloatSize2d(
                width = quantize(initial.width),
                height = quantize(initial.height),
            ),
            name = "Plane_${plane.hashCode()}",
            pose = Pose(),
        )
        entity.parent = session.scene.activitySpace
        holder = PlaneVisualHolder(composeView, entity)

        onDispose {
            holder = null
            releasePanel(entity, composeView)
        }
    }

    val h = holder ?: return

    // [修正E] 量子化したサイズが変わったときだけ PanelEntity のサイズを更新する。
    LaunchedEffect(h) {
        plane.state
            .map { Pair(quantize(it.extents.width), quantize(it.extents.height)) }
            .distinctUntilChanged()
            .collect { (w, hh) -> h.panelEntity.size = FloatSize2d(width = w, height = hh) }
    }

    // 間引きながら平面の現在位置をパネルへ反映する。
    LaunchedEffect(h) {
        var lastAppliedPose: Pose? = null
        var lastUpdateNs = 0L
        while (true) {
            withFrameNanos { frameTimeNs ->
                if (frameTimeNs - lastUpdateNs < MIN_POSE_UPDATE_INTERVAL_NS) return@withFrameNanos
                lastUpdateNs = frameTimeNs

                val center = plane.state.value.centerPose
                val perceptionPose =
                    Pose(center.translation, center.rotation * PANEL_TO_PLANE_ROTATION)
                val activityPose = session.scene.perceptionSpace
                    .transformPoseTo(perceptionPose, session.scene.activitySpace)

                if (hasSignificantPoseChange(lastAppliedPose, activityPose)) {
                    h.panelEntity.setPose(activityPose)
                    lastAppliedPose = activityPose

                    val p = perceptionPose.translation
                    val a = activityPose.translation
                    val text = String.format(
                        Locale.US,
                        "P(%.2f, %.2f, %.2f)\nA(%.2f, %.2f, %.2f)",
                        p.x, p.y, p.z, a.x, a.y, a.z
                    )
                    if (text != debugText.value) debugText.value = text
                }
            }
        }
    }
}

@Composable
private fun PlaneMarkerCard(label: PlaneLabel, width: Float, height: Float, debug: String) {
    val color = when (label) {
        PlaneLabel.FLOOR -> Color(0x9900C853)
        PlaneLabel.WALL -> Color(0x99FF6D00)
        PlaneLabel.CEILING -> Color(0x99FFD600)
        PlaneLabel.TABLE -> Color(0x99AA00FF)
        else -> Color(0x992196F3)
    }
    // 文字サイズは固定値(BoxWithConstraints などのサブコンポーズは使わない)。
    Box(
        modifier = Modifier.fillMaxSize().background(color),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = labelName(label),
                color = Color.White,
                fontSize = PANEL_FONT_TITLE_SP.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "${fmt(width)} x ${fmt(height)} m",
                color = Color.White,
                fontSize = PANEL_FONT_BODY_SP.sp,
                textAlign = TextAlign.Center,
            )
            Text(
                text = debug,
                color = Color.White,
                fontSize = PANEL_FONT_DEBUG_SP.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v)

/** PlaneLabel を日本語表示名にする(色分けと対応)。 */
private fun labelName(label: PlaneLabel): String = when (label) {
    PlaneLabel.FLOOR -> "床 (緑)"
    PlaneLabel.WALL -> "壁 (橙)"
    PlaneLabel.CEILING -> "天井 (黄)"
    PlaneLabel.TABLE -> "机 (紫)"
    else -> "その他 (青)"
}

@Composable
fun MySpatialContent(
    statusMessage: String,
    planes: List<DetectedPlaneUiModel>,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onRequestHomeSpace: () -> Unit,
) {
    SpatialPanel(SubspaceModifier.width(1280.dp).subspaceHeight(800.dp).resizable().movable()) {
        Surface {
            MainContent(
                statusMessage = statusMessage,
                planes = planes,
                hasPermission = hasPermission,
                onRequestPermission = onRequestPermission,
                modifier = Modifier.fillMaxSize().padding(48.dp),
            )
        }
        Orbiter(
            anchorPoint = OrbiterAnchorPoint.TopEnd,
            offset = DpVolumeOffset(y = 20.dp),
            shape = SpatialRoundedCornerShape(CornerSize(28.dp)),
        ) {
            HomeSpaceIconButton(onClick = onRequestHomeSpace, modifier = Modifier.size(56.dp))
        }
    }
}

@Composable
fun My2DContent(
    statusMessage: String,
    planes: List<DetectedPlaneUiModel>,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onRequestFullSpace: () -> Unit,
) {
    Surface {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MainContent(
                statusMessage = statusMessage,
                planes = planes,
                hasPermission = hasPermission,
                onRequestPermission = onRequestPermission,
                modifier = Modifier.weight(1f).padding(48.dp),
            )
            // Preview は XR セッションを持たないので出さない。
            if (LocalSession.current != null) {
                FullSpaceIconButton(onClick = onRequestFullSpace, modifier = Modifier.padding(32.dp))
            }
        }
    }
}

@Composable
fun MainContent(
    statusMessage: String = "待機中",
    planes: List<DetectedPlaneUiModel> = emptyList(),
    hasPermission: Boolean = true,
    onRequestPermission: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.hello_android_xr),
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(text = "状態: $statusMessage", style = MaterialTheme.typography.bodyLarge)
        Text(
            text = "検出された平面数: ${planes.size}",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (!hasPermission) {
            Button(onClick = onRequestPermission, modifier = Modifier.padding(top = 12.dp)) {
                Text("平面検出の権限を許可する")
            }
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(planes, key = { _, p -> p.id }) { index, plane ->
                Text(
                    text = "#${index + 1} [${labelName(plane.label)}] 幅: ${fmt(plane.widthMeters)}m × 奥行: ${fmt(plane.heightMeters)}m",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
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
    OnePlanetAndroidXRSample261220PlaneTheme {
        My2DContent(
            statusMessage = "プレビュー表示",
            planes = listOf(
                DetectedPlaneUiModel("0", PlaneLabel.FLOOR, 3.2f, 4.0f),
                DetectedPlaneUiModel("1", PlaneLabel.TABLE, 1.2f, 0.8f),
            ),
            hasPermission = true,
            onRequestPermission = {},
            onRequestFullSpace = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261220PlaneTheme { FullSpaceIconButton(onClick = {}) }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261220PlaneTheme { HomeSpaceIconButton(onClick = {}) }
}