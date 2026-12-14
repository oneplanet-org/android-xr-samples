package com.example.oneplanetandroidxrsample261224objecttracking

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.xr.arcore.AugmentedObject
import androidx.xr.arcore.TrackingState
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
import androidx.xr.runtime.AugmentedObjectCategory
import androidx.xr.runtime.Config
import androidx.xr.runtime.DeviceTrackingMode
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionConfigureSuccess
import androidx.xr.runtime.manifest.SCENE_UNDERSTANDING_COARSE
import androidx.xr.runtime.math.FloatSize2d
import androidx.xr.runtime.math.IntSize2d
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Quaternion
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.PanelEntity
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261224objecttracking.ui.theme.OnePlanetAndroidXRSample261224ObjectTrackingTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

private const val TAG = "OBJECT_TRACKING"

// --- 平滑化・安定化 ---
// 追従の時定数(秒)。小さいほど速く追従し、大きいほど滑らかになる。
private const val SMOOTHING_TIME_CONSTANT_S = 0.10f
private const val POSITION_DEADZONE_METERS = 0.002f
private const val ROTATION_DEADZONE_DEGREES = 0.5f
private const val JUMP_SNAP_METERS = 0.5f
private const val LOST_GRACE_MS = 500L
private const val LOST_CHECK_INTERVAL_MS = 100L

// --- 演出 ---
private const val APPEAR_ANIM_MS = 400L
private const val APPEAR_OVERSHOOT = 0.15f

// --- 寸法 ---
// extents は「全長」(公式の AugmentedObject.State のリファレンス)。
// もし実機で枠が実物の半分に見えるなら、2.0f にする(半幅として返す版の記述もあるため)。
private const val EXTENTS_SCALE = 1.0f
private const val MIN_EXTENT_METERS = 0.01f

// --- 動きの表示 ---
private const val MOTION_THRESHOLD_MPS = 0.03f   // 3cm/s 未満は「静止」
private const val VELOCITY_BLEND = 0.3f
private const val UI_UPDATE_INTERVAL_NS = 100_000_000L // 約10Hz
private const val TRAIL_LENGTH = 40                    // 約4秒分
private const val PAD_RANGE_METERS = 1.5f

// --- 枠とラベルの見た目 ---
private const val FACE_PIXELS = 256
private const val STROKE_PX = 6
private const val LABEL_PIXEL_WIDTH = 480
private const val LABEL_PIXEL_HEIGHT = 150
private val LABEL_SIZE_METERS = FloatSize2d(0.24f, 0.075f)
private const val LABEL_GAP_METERS = 0.06f

// 面の向き。前後の面は回さず、左右の面は Y 軸まわりに 90 度、上下の面は X 軸まわりに 90 度回す。
private val ROTATION_YAW_90: Quaternion = Quaternion.fromEulerAngles(pitch = 0f, yaw = 90f, roll = 0f)
private val ROTATION_PITCH_90: Quaternion = Quaternion.fromEulerAngles(pitch = 90f, yaw = 0f, roll = 0f)

// 物体の中心位置を下方向へ補正する量(5cm)。3カテゴリ共通。
private const val CENTER_HEIGHT_CORRECTION_METERS = 0.05f

/** 対象にするカテゴリ(画面でオン・オフできる)。 */
private val SELECTABLE_CATEGORIES = listOf(
    AugmentedObjectCategory.KEYBOARD,
    AugmentedObjectCategory.MOUSE,
    AugmentedObjectCategory.LAPTOP,
)

data class ObjectTrackingAvailability(
    val hasPermission: Boolean = false,
    val hasSession: Boolean = false,
    val isConfigured: Boolean = false,
    /** 構成に成功するたびに増える。購読をやり直すきっかけに使う。 */
    val revision: Int = 0,
    val statusMessage: String = "未判定",
    val detailMessage: String = "",
)

/** 画面に出す1物体分の情報。 */
data class ObjectUiItem(
    val id: Int,
    val categoryLabel: String,
    val colorArgb: Int,
    val stateLabel: String,
    val positionText: String,
    val sizeText: String,
    val motionText: String,
    /** 正面図(右 +、上 +)の軌跡。 */
    val trailFront: List<Offset>,
    /** 上面図(右 +、奥 +)の軌跡。 */
    val trailTop: List<Offset>,
)

/**
 * 「検出されない」ときの切り分け用の数字。
 * システムが物体を1つも返さないのか、返しているが TRACKING にならないのか、が分かる。
 */
data class DiagnosticsState(
    /** subscribe が、物体の一覧を流してきた回数。0 のままなら、システムから一覧が届いていない。 */
    val subscribeEmits: Int = 0,
    /** 最後に届いた一覧の件数。 */
    val lastCollectionSize: Int = 0,
    /** 物体の state が届いた回数(追跡中でないものも含む)。 */
    val stateEvents: Int = 0,
    /** 最後に届いた state の trackingState。 */
    val lastTrackingState: String = "-",
    /** 最後に届いた state の category。 */
    val lastCategory: String = "-",
)

private fun categoryLabelJa(category: AugmentedObjectCategory): String = when (category) {
    AugmentedObjectCategory.KEYBOARD -> "キーボード"
    AugmentedObjectCategory.MOUSE -> "マウス"
    AugmentedObjectCategory.LAPTOP -> "ノートPC"
    else -> "不明"
}

private fun categoryColor(category: AugmentedObjectCategory): Int = when (category) {
    AugmentedObjectCategory.KEYBOARD -> 0xFF00E5FF.toInt() // シアン
    AugmentedObjectCategory.MOUSE -> 0xFFFF4081.toInt()    // ピンク
    AugmentedObjectCategory.LAPTOP -> 0xFF76FF03.toInt()   // 緑
    else -> 0xFFFFD600.toInt()                             // 黄
}

private fun fmt(value: Float, digits: Int = 2): String =
    String.format(Locale.US, "%.${digits}f", value)

/**
 * 外枠だけの BOX と、その上に浮かぶラベル。
 * 枠線だけを描いた透明な面を6枚組み合わせて作る(0:前 1:後 2:右 3:左 4:上 5:下)。
 */
private class Wireframe(context: Context, session: Session, prefix: String) {
    private val faceViews = List(6) { View(context) }
    private val faces: List<PanelEntity> = faceViews.mapIndexed { i, view ->
        PanelEntity.create(
            session = session,
            view = view,
            pixelDimensions = IntSize2d(FACE_PIXELS, FACE_PIXELS),
            name = "${prefix}_face_$i",
            pose = Pose.Identity,
        ).apply {
            parent = session.scene.activitySpace // Activity Space 基準で配置する
            setEnabled(false)
        }
    }

    private val labelView = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextColor(AndroidColor.WHITE)
        textSize = 30f
    }
    private val label: PanelEntity = PanelEntity.create(
        session = session,
        view = labelView,
        pixelDimensions = IntSize2d(LABEL_PIXEL_WIDTH, LABEL_PIXEL_HEIGHT),
        name = "${prefix}_label",
        pose = Pose.Identity,
    ).apply {
        parent = session.scene.activitySpace
        size = LABEL_SIZE_METERS
        setEnabled(false)
    }

    private var shown = false
    private var currentColor = 0
    private var currentLabel = ""

    fun setColor(color: Int) {
        if (color == currentColor) return
        currentColor = color
        faceViews.forEach { view ->
            view.background = GradientDrawable().apply {
                setColor(AndroidColor.TRANSPARENT) // 中身は透明
                setStroke(STROKE_PX, color)        // 枠線だけ
            }
        }
        labelView.background = GradientDrawable().apply {
            setColor(0xCC000000.toInt())
            cornerRadius = 24f
            setStroke(4, color)
        }
    }

    /** center は Activity Space 基準の姿勢。w / h / d は枠の全長(m)。 */
    fun update(center: Pose, w: Float, h: Float, d: Float, labelText: String) {
        val hx = w / 2f
        val hy = h / 2f
        val hz = d / 2f

        setFace(0, center, Vector3(0f, 0f, hz), Quaternion.Identity, FloatSize2d(w, h))
        setFace(1, center, Vector3(0f, 0f, -hz), Quaternion.Identity, FloatSize2d(w, h))
        setFace(2, center, Vector3(hx, 0f, 0f), ROTATION_YAW_90, FloatSize2d(d, h))
        setFace(3, center, Vector3(-hx, 0f, 0f), ROTATION_YAW_90, FloatSize2d(d, h))
        setFace(4, center, Vector3(0f, hy, 0f), ROTATION_PITCH_90, FloatSize2d(w, d))
        setFace(5, center, Vector3(0f, -hy, 0f), ROTATION_PITCH_90, FloatSize2d(w, d))

        // ラベルは、枠の上に、向きを固定して浮かべる(物体が回っても、文字は傾かない)。
        if (labelText != currentLabel) {
            currentLabel = labelText
            labelView.text = labelText
        }
        val t = center.translation
        label.setPose(Pose(Vector3(t.x, t.y + hy + LABEL_GAP_METERS, t.z), Quaternion.Identity))

        if (!shown) {
            shown = true
            faces.forEach { it.setEnabled(true) }
            label.setEnabled(true)
        }
    }

    private fun setFace(index: Int, center: Pose, offset: Vector3, rotation: Quaternion, size: FloatSize2d) {
        val face = faces[index]
        face.size = size
        face.setPose(center.compose(Pose(offset, rotation)))
    }

    fun hide() {
        if (!shown) return
        shown = false
        faces.forEach { it.setEnabled(false) }
        label.setEnabled(false)
    }

    /** SceneCore 1.0 は、参照を手放せば自動で回収される。シーンから外して、参照を捨てる。 */
    fun release() {
        hide()
        faces.forEach { it.parent = null }
        label.parent = null
    }
}

/**
 * 追跡中の物体1つ分の、平滑化・安定化・描画・画面用の情報作成を担う。
 * 呼び出しはすべてメインスレッドで行う。
 */
private class TrackedObjectVisual(
    private val context: Context,
    private val session: Session,
    private val id: Int,
    private val showWireframe: Boolean,
    private val onUiChanged: (Int, ObjectUiItem?) -> Unit,
) {
    private var wireframe: Wireframe? = null

    private var category: AugmentedObjectCategory? = null
    private var smoothedPose: Pose? = null
    private var sw = 0f // 平滑化した幅・高さ・奥行き
    private var sh = 0f
    private var sd = 0f
    private var velocity = Vector3(0f, 0f, 0f)
    private var lastUpdateNs = 0L
    private var lastSeenNs = 0L
    private var shownSinceNs = 0L
    private var lastUiNs = 0L
    private val trail = ArrayDeque<Vector3>()

    /** 追跡中の状態を受け取る。 */
    fun onTracking(state: AugmentedObject.State) {
        val now = System.nanoTime()
        lastSeenNs = now

        if (state.category != category) {
            category = state.category
            wireframe?.setColor(categoryColor(state.category))
        }

        val target = session.scene.perceptionSpace
            .transformPoseTo(state.centerPose, session.scene.activitySpace)
        val ext = state.extents
        val tw = max(ext.width * EXTENTS_SCALE, MIN_EXTENT_METERS)
        val th = max(ext.height * EXTENTS_SCALE, MIN_EXTENT_METERS)
        val td = max(ext.depth * EXTENTS_SCALE, MIN_EXTENT_METERS)

        val prev = smoothedPose
        if (prev == null || Vector3.distance(prev.translation, target.translation) > JUMP_SNAP_METERS) {
            // 初回、または大きく飛んだとき: 補間せず、その場へ移す。
            smoothedPose = target
            sw = tw; sh = th; sd = td
            velocity = Vector3(0f, 0f, 0f)
            trail.clear()
            if (prev == null) shownSinceNs = now
        } else {
            val dt = ((now - lastUpdateNs) / 1_000_000_000f).coerceIn(0.001f, 0.2f)
            val alpha = 1f - exp(-dt / SMOOTHING_TIME_CONSTANT_S)

            val distance = Vector3.distance(prev.translation, target.translation)
            val angle = Quaternion.angle(prev.rotation, target.rotation)
            var rawVelocity = Vector3(0f, 0f, 0f)
            if (distance >= POSITION_DEADZONE_METERS || angle >= ROTATION_DEADZONE_DEGREES) {
                val next = Pose.lerp(prev, target, alpha)
                rawVelocity = Vector3(
                    (next.translation.x - prev.translation.x) / dt,
                    (next.translation.y - prev.translation.y) / dt,
                    (next.translation.z - prev.translation.z) / dt,
                )
                smoothedPose = next
            }
            // 寸法は、常に滑らかに追従させる。
            sw += (tw - sw) * alpha
            sh += (th - sh) * alpha
            sd += (td - sd) * alpha

            velocity = Vector3(
                velocity.x + (rawVelocity.x - velocity.x) * VELOCITY_BLEND,
                velocity.y + (rawVelocity.y - velocity.y) * VELOCITY_BLEND,
                velocity.z + (rawVelocity.z - velocity.z) * VELOCITY_BLEND,
            )
        }
        lastUpdateNs = now

        // 先に画面の一覧を更新する。枠の描画で例外が出ても、検出の事実は一覧に出る。
        emitUi(now, "追跡中")
        render(now)
    }

    /** 追跡が切れた状態の確認。一定時間(LOST_GRACE_MS)を超えたら、枠を消して、一覧からも外す。 */
    fun tick(now: Long) {
        if (smoothedPose == null) return
        if ((now - lastSeenNs) / 1_000_000L > LOST_GRACE_MS) {
            wireframe?.hide()
            smoothedPose = null
            trail.clear()
            onUiChanged(id, null)
        }
    }

    private fun render(now: Long) {
        if (!showWireframe) return
        val pose = smoothedPose ?: return
        val currentCategory = category ?: return
        val box = wireframe ?: Wireframe(context, session, "obj$id").also {
            wireframe = it
            it.setColor(categoryColor(currentCategory))
        }

        // 検出された直後だけ、枠が少し大きい状態から縮んで収まる。
        val elapsedMs = (now - shownSinceNs) / 1_000_000L
        val k = if (elapsedMs < APPEAR_ANIM_MS) {
            1f + APPEAR_OVERSHOOT * (1f - elapsedMs.toFloat() / APPEAR_ANIM_MS)
        } else {
            1f
        }
        val labelText = "${categoryLabelJa(currentCategory)}\n" +
                "${fmt(sw * 100f, 0)}×${fmt(sh * 100f, 0)}×${fmt(sd * 100f, 0)} cm"
        box.update(pose, sw * k, sh * k, sd * k, labelText)
    }

    private fun emitUi(now: Long, stateLabel: String) {
        if (now - lastUiNs < UI_UPDATE_INTERVAL_NS) return
        lastUiNs = now

        val pose = smoothedPose ?: return
        val currentCategory = category ?: return
        val t = pose.translation

        trail.addLast(t)
        while (trail.size > TRAIL_LENGTH) trail.removeFirst()

        onUiChanged(
            id,
            ObjectUiItem(
                id = id,
                categoryLabel = categoryLabelJa(currentCategory),
                colorArgb = categoryColor(currentCategory),
                stateLabel = stateLabel,
                positionText = "位置: x=${fmt(t.x)}, y=${fmt(t.y)}, z=${fmt(t.z)} m",
                sizeText = "サイズ: ${fmt(sw)} × ${fmt(sh)} × ${fmt(sd)} m",
                motionText = motionText(velocity),
                trailFront = trail.map { Offset(it.x, it.y) },
                trailTop = trail.map { Offset(it.x, -it.z) },
            )
        )
    }

    fun release() {
        wireframe?.release()
        wireframe = null
        smoothedPose = null
        onUiChanged(id, null)
    }
}

/**
 * 移動の向きと速さを文字にする。
 * Activity Space は、+X が右、+Y が上、-Z が奥(正面)という前提(OpenXR の座標系の慣習)。
 */
private fun motionText(v: Vector3): String {
    val parts = buildList {
        if (abs(v.x) >= MOTION_THRESHOLD_MPS) {
            add(if (v.x > 0f) "→ 右 ${fmt(abs(v.x) * 100f, 0)} cm/s" else "← 左 ${fmt(abs(v.x) * 100f, 0)} cm/s")
        }
        if (abs(v.y) >= MOTION_THRESHOLD_MPS) {
            add(if (v.y > 0f) "↑ 上 ${fmt(abs(v.y) * 100f, 0)} cm/s" else "↓ 下 ${fmt(abs(v.y) * 100f, 0)} cm/s")
        }
        if (abs(v.z) >= MOTION_THRESHOLD_MPS) {
            add(if (v.z < 0f) "奥へ ${fmt(abs(v.z) * 100f, 0)} cm/s" else "手前へ ${fmt(abs(v.z) * 100f, 0)} cm/s")
        }
    }
    return if (parts.isEmpty()) "動き: 静止" else "動き: " + parts.joinToString("   ")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261224ObjectTrackingTheme {
                val context = LocalContext.current
                val session = LocalSession.current
                val isSpatialUiEnabled = LocalSpatialCapabilities.current.isSpatialUiEnabled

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

                var selectedCategories by remember { mutableStateOf(SELECTABLE_CATEGORIES.toSet()) }
                var recheckTick by remember { mutableIntStateOf(0) }
                var availability by remember { mutableStateOf(ObjectTrackingAvailability()) }
                val uiItems = remember { mutableStateMapOf<Int, ObjectUiItem>() }
                var subscribeError by remember { mutableStateOf<String?>(null) }
                var diagnostics by remember { mutableStateOf(DiagnosticsState()) }
                // 試験用。オンにすると、空間トラッキング(DeviceTrackingMode.SPATIAL)も有効にして構成する。
                var useSpatialDeviceTracking by remember { mutableStateOf(false) }

                // Effect A: 対象カテゴリを設定して、Session を構成する。
                LaunchedEffect(session, hasPermission, selectedCategories, recheckTick, useSpatialDeviceTracking) {
                    val base = ObjectTrackingAvailability(
                        hasPermission = hasPermission,
                        hasSession = session != null,
                        revision = availability.revision,
                    )
                    if (!hasPermission) {
                        availability = base.copy(
                            statusMessage = "判定不可（権限未許可）",
                            detailMessage = "SCENE_UNDERSTANDING_COARSE が許可されていません。",
                        )
                        return@LaunchedEffect
                    }
                    if (session == null) {
                        availability = base.copy(
                            statusMessage = "判定保留（Session未取得）",
                            detailMessage = "XR Session が利用可能になるまで待機中です。",
                        )
                        return@LaunchedEffect
                    }
                    if (selectedCategories.isEmpty()) {
                        availability = base.copy(
                            statusMessage = "対象なし",
                            detailMessage = "対象のカテゴリを1つ以上選んでください。",
                        )
                        return@LaunchedEffect
                    }
                    availability = try {
                        val builder = Config.Builder(session.config)
                            .setAugmentedObjectCategories(selectedCategories)
                        if (useSpatialDeviceTracking) {
                            builder.setDeviceTracking(DeviceTrackingMode.SPATIAL)
                        }
                        val result = session.configure(builder.build())
                        Log.d(TAG, "configure result: ${result::class.qualifiedName}")
                        if (result is SessionConfigureSuccess) {
                            base.copy(
                                isConfigured = true,
                                revision = availability.revision + 1,
                                statusMessage = "構成に成功（物体の検出を待機中）",
                                detailMessage = "対象: ${selectedCategories.joinToString { categoryLabelJa(it) }}" +
                                        " / 空間トラッキング: $useSpatialDeviceTracking" +
                                        " / 結果: ${result::class.simpleName}",
                            )
                        } else {
                            base.copy(
                                statusMessage = "構成に失敗しました",
                                detailMessage = "結果: ${result::class.simpleName ?: result.toString()}",
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: UnsupportedOperationException) {
                        base.copy(
                            statusMessage = "非対応（UnsupportedOperationException）",
                            detailMessage = e.message ?: "この環境では AugmentedObject 設定がサポートされていません。",
                        )
                    } catch (e: Exception) {
                        base.copy(
                            statusMessage = "判定エラー（${e::class.simpleName}）",
                            detailMessage = e.message ?: "例外が発生しました。",
                        )
                    }
                }

                // Effect B: 物体を購読し、物体ごとに、平滑化・描画・画面用の情報作成を行う。
                LaunchedEffect(session, availability.revision, availability.isConfigured, isSpatialUiEnabled) {
                    uiItems.clear()
                    subscribeError = null
                    val activeSession = session
                    if (activeSession == null || !availability.isConfigured) return@LaunchedEffect

                    val jobs = mutableMapOf<AugmentedObject, Job>()
                    val visuals = mutableMapOf<AugmentedObject, TrackedObjectVisual>()
                    var nextId = 1

                    // 診断用の数字。画面の更新は、下のループで、約10Hzにまとめて行う。
                    var subscribeEmits = 0
                    var lastCollectionSize = 0
                    var stateEvents = 0
                    var lastTrackingState = "-"
                    var lastCategory = "-"
                    diagnostics = DiagnosticsState()

                    try {
                        coroutineScope {
                            // 追跡が切れたままの物体を、一定時間後に消す。診断の数字も、ここで画面に反映する。
                            launch {
                                while (true) {
                                    delay(LOST_CHECK_INTERVAL_MS)
                                    val now = System.nanoTime()
                                    visuals.values.forEach { it.tick(now) }
                                    diagnostics = DiagnosticsState(
                                        subscribeEmits = subscribeEmits,
                                        lastCollectionSize = lastCollectionSize,
                                        stateEvents = stateEvents,
                                        lastTrackingState = lastTrackingState,
                                        lastCategory = lastCategory,
                                    )
                                }
                            }

                            AugmentedObject.subscribe(activeSession).collect { objects ->
                                subscribeEmits++
                                lastCollectionSize = objects.size
                                val current = objects.toSet()

                                // 消えた物体の後始末。
                                (jobs.keys - current).forEach { gone ->
                                    jobs.remove(gone)?.cancel()
                                    visuals.remove(gone)?.release()
                                }

                                // 新しい物体の購読を始める。
                                current.forEach { obj ->
                                    if (obj in jobs) return@forEach
                                    val visual = TrackedObjectVisual(
                                        context = context,
                                        session = activeSession,
                                        id = nextId++,
                                        showWireframe = isSpatialUiEnabled,
                                        onUiChanged = { id, item ->
                                            if (item == null) uiItems.remove(id) else uiItems[id] = item
                                        },
                                    )
                                    visuals[obj] = visual
                                    jobs[obj] = launch {
                                        obj.state.collect { state ->
                                            stateEvents++
                                            lastTrackingState = state.trackingState.toString()
                                            lastCategory = state.category.toString()
                                            if (state.trackingState == TrackingState.TRACKING) {
                                                try {
                                                    visual.onTracking(state)
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (e: Exception) {
                                                    Log.e(TAG, "更新に失敗", e)
                                                    subscribeError = "更新エラー (${e::class.simpleName}): ${e.message}"
                                                }
                                            }
                                            // 追跡が外れた物体は、tick() が一定時間後に消す。
                                        }
                                    }
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "購読に失敗", e)
                        subscribeError = "購読エラー (${e::class.simpleName}): ${e.message ?: "例外が発生しました。"}"
                    } finally {
                        jobs.values.forEach { it.cancel() }
                        visuals.values.forEach { it.release() }
                        jobs.clear()
                        visuals.clear()
                    }
                }

                val items = uiItems.values.sortedBy { it.id }
                val onToggleCategory: (AugmentedObjectCategory) -> Unit = { category ->
                    selectedCategories =
                        if (category in selectedCategories) selectedCategories - category
                        else selectedCategories + category
                }
                val onRecheck: () -> Unit = {
                    if (!hasPermission) permissionLauncher.launch(SCENE_UNDERSTANDING_COARSE) else recheckTick++
                }

                if (isSpatialUiEnabled) {
                    Subspace {
                        MySpatialContent(
                            availability = availability,
                            selectedCategories = selectedCategories,
                            items = items,
                            errorText = subscribeError,
                            onToggleCategory = onToggleCategory,
                            diagnostics = diagnostics,
                            useSpatialDeviceTracking = useSpatialDeviceTracking,
                            onToggleDeviceTracking = { useSpatialDeviceTracking = !useSpatialDeviceTracking },
                            onRecheck = onRecheck,
                            onRequestHomeSpace = { session?.scene?.requestHomeSpace() },
                        )
                    }
                } else {
                    My2DContent(
                        availability = availability,
                        selectedCategories = selectedCategories,
                        items = items,
                        errorText = subscribeError,
                        onToggleCategory = onToggleCategory,
                        diagnostics = diagnostics,
                        useSpatialDeviceTracking = useSpatialDeviceTracking,
                        onToggleDeviceTracking = { useSpatialDeviceTracking = !useSpatialDeviceTracking },
                        onRecheck = onRecheck,
                        onRequestFullSpace = { session?.scene?.requestFullSpace() },
                    )
                }
            }
        }
    }
}

@Composable
fun MySpatialContent(
    availability: ObjectTrackingAvailability,
    selectedCategories: Set<AugmentedObjectCategory>,
    items: List<ObjectUiItem>,
    errorText: String?,
    onToggleCategory: (AugmentedObjectCategory) -> Unit,
    diagnostics: DiagnosticsState,
    useSpatialDeviceTracking: Boolean,
    onToggleDeviceTracking: () -> Unit,
    onRecheck: () -> Unit,
    onRequestHomeSpace: () -> Unit,
) {
    SpatialPanel(SubspaceModifier.width(1280.dp).subspaceHeight(800.dp).resizable().movable()) {
        Surface {
            MainContent(
                availability = availability,
                selectedCategories = selectedCategories,
                items = items,
                errorText = errorText,
                onToggleCategory = onToggleCategory,
                diagnostics = diagnostics,
                useSpatialDeviceTracking = useSpatialDeviceTracking,
                onToggleDeviceTracking = onToggleDeviceTracking,
                onRecheck = onRecheck,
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
    availability: ObjectTrackingAvailability,
    selectedCategories: Set<AugmentedObjectCategory>,
    items: List<ObjectUiItem>,
    errorText: String? = null,
    onToggleCategory: (AugmentedObjectCategory) -> Unit,
    diagnostics: DiagnosticsState = DiagnosticsState(),
    useSpatialDeviceTracking: Boolean = false,
    onToggleDeviceTracking: () -> Unit = {},
    onRecheck: () -> Unit,
    onRequestFullSpace: () -> Unit,
) {
    Surface {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MainContent(
                availability = availability,
                selectedCategories = selectedCategories,
                items = items,
                errorText = errorText,
                onToggleCategory = onToggleCategory,
                diagnostics = diagnostics,
                useSpatialDeviceTracking = useSpatialDeviceTracking,
                onToggleDeviceTracking = onToggleDeviceTracking,
                onRecheck = onRecheck,
                modifier = Modifier
                    .weight(1f)
                    .padding(48.dp),
            )
            // Preview は XR セッションを持たないので出さない。
            if (LocalSession.current != null) {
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
    availability: ObjectTrackingAvailability,
    selectedCategories: Set<AugmentedObjectCategory>,
    items: List<ObjectUiItem>,
    errorText: String?,
    onToggleCategory: (AugmentedObjectCategory) -> Unit,
    diagnostics: DiagnosticsState,
    useSpatialDeviceTracking: Boolean,
    onToggleDeviceTracking: () -> Unit,
    onRecheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
        Text(text = stringResource(R.string.hello_android_xr))
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Object Tracking 判定: ${availability.statusMessage}",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = "Permission(SCENE_UNDERSTANDING_COARSE): ${availability.hasPermission} / Session: ${availability.hasSession}",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (availability.detailMessage.isNotEmpty()) {
            Text(text = availability.detailMessage, style = MaterialTheme.typography.bodySmall)
        }
        if (errorText != null) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            Button(onClick = onRecheck) { Text(text = "再判定") }
            Text("対象:", style = MaterialTheme.typography.bodyMedium)
            SELECTABLE_CATEGORIES.forEach { category ->
                FilterChip(
                    selected = category in selectedCategories,
                    onClick = { onToggleCategory(category) },
                    label = { Text(categoryLabelJa(category)) },
                )
            }
            FilterChip(
                selected = useSpatialDeviceTracking,
                onClick = onToggleDeviceTracking,
                label = { Text("空間トラッキングも有効(試験)") },
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        // --- 診断(検出されないときの切り分け用) ---
        Text(
            text = "診断: 一覧の受信 ${diagnostics.subscribeEmits} 回 / 最新の一覧 ${diagnostics.lastCollectionSize} 件 / " +
                    "state の受信 ${diagnostics.stateEvents} 回 / 直近の状態 ${diagnostics.lastTrackingState} / " +
                    "直近のカテゴリ ${diagnostics.lastCategory}",
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(modifier = Modifier.height(16.dp))

        // --- 動きの可視化(正面図・上面図) ---
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            MotionPad(
                title = "正面図（左右・上下）",
                series = items.map { PadSeries(Color(it.colorArgb), it.trailFront) },
            )
            MotionPad(
                title = "上面図（左右・奥行き）",
                series = items.map { PadSeries(Color(it.colorArgb), it.trailTop) },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))

        // --- 検出した物体 ---
        Text(
            text = "検出オブジェクト (${items.size}件):",
            style = MaterialTheme.typography.titleSmall,
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (items.isEmpty()) {
            Text(
                text = "未検出（対象物体を視界に入れて確認してください）",
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            items.forEach { item -> ObjectCard(item) }
        }
    }
}

@Composable
private fun ObjectCard(item: ObjectUiItem) {
    Card(modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 6.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .background(Color(item.colorArgb), CircleShape)
                )
                Text(text = item.categoryLabel, style = MaterialTheme.typography.headlineSmall)
                Text(text = item.stateLabel, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = item.motionText, style = MaterialTheme.typography.titleSmall)
            Text(text = item.positionText, style = MaterialTheme.typography.bodyMedium)
            Text(text = item.sizeText, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** 1物体の軌跡。points は、右 +、上 +(または奥 +)の座標(m)。最後の点が現在位置。 */
private data class PadSeries(val color: Color, val points: List<Offset>)

/** 物体の軌跡を描く図。中心がセッション開始時の原点で、同心円は 0.5m ごと。 */
@Composable
private fun MotionPad(title: String, series: List<PadSeries>) {
    val gridColor = MaterialTheme.colorScheme.outline
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column {
        Text(text = title, style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(4.dp))
        Canvas(
            modifier = Modifier
                .size(220.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val scale = size.minDimension / 2f / PAD_RANGE_METERS

            listOf(0.5f, 1.0f, 1.5f).forEach { meters ->
                drawCircle(
                    color = gridColor.copy(alpha = 0.4f),
                    radius = meters * scale,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            drawLine(axisColor, Offset(0f, center.y), Offset(size.width, center.y), strokeWidth = 1.dp.toPx())
            drawLine(axisColor, Offset(center.x, 0f), Offset(center.x, size.height), strokeWidth = 1.dp.toPx())

            series.forEach { s ->
                val points = s.points.map { Offset(center.x + it.x * scale, center.y - it.y * scale) }
                for (i in 1 until points.size) {
                    // 古い線ほど薄くする。
                    val alpha = i.toFloat() / points.size
                    drawLine(
                        color = s.color.copy(alpha = alpha),
                        start = points[i - 1],
                        end = points[i],
                        strokeWidth = 3.dp.toPx(),
                    )
                }
                points.lastOrNull()?.let { head ->
                    drawCircle(color = s.color, radius = 7.dp.toPx(), center = head)
                }
            }
        }
        Text(
            text = "← 左　右 →　／　外側の円 ${fmt(PAD_RANGE_METERS, 1)} m",
            style = MaterialTheme.typography.bodySmall,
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
    OnePlanetAndroidXRSample261224ObjectTrackingTheme {
        My2DContent(
            availability = ObjectTrackingAvailability(
                hasPermission = true,
                hasSession = false,
                statusMessage = "プレビュー表示",
            ),
            selectedCategories = SELECTABLE_CATEGORIES.toSet(),
            items = listOf(
                ObjectUiItem(
                    id = 1,
                    categoryLabel = "キーボード",
                    colorArgb = categoryColor(AugmentedObjectCategory.KEYBOARD),
                    stateLabel = "追跡中",
                    positionText = "位置: x=0.12, y=-0.30, z=-0.60 m",
                    sizeText = "サイズ: 0.44 × 0.02 × 0.14 m",
                    motionText = "動き: → 右 12 cm/s   ↑ 上 3 cm/s",
                    trailFront = listOf(Offset(-0.1f, -0.3f), Offset(0f, -0.3f), Offset(0.12f, -0.3f)),
                    trailTop = listOf(Offset(-0.1f, 0.6f), Offset(0f, 0.6f), Offset(0.12f, 0.6f)),
                )
            ),
            onToggleCategory = {},
            onRecheck = {},
            onRequestFullSpace = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261224ObjectTrackingTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261224ObjectTrackingTheme {
        HomeSpaceIconButton(onClick = {})
    }
}