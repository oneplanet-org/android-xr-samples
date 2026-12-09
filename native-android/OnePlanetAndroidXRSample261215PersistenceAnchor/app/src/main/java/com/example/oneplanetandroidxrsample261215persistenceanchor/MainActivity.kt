package com.example.oneplanetandroidxrsample261215persistenceanchor

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
import androidx.xr.runtime.AnchorPersistenceMode
import androidx.xr.runtime.Config
import androidx.xr.runtime.DeviceTrackingMode
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionConfigureSuccess
import androidx.xr.runtime.math.FloatSize2d
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Quaternion
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.GltfModel
import androidx.xr.scenecore.GltfModelEntity
import androidx.xr.scenecore.MovableComponent
import androidx.xr.scenecore.PanelEntity
import androidx.xr.scenecore.Space
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261215persistenceanchor.ui.theme.OnePlanetAndroidXRSample261215PersistenceAnchorTheme
import java.nio.file.Paths
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "SpatialAnchor"

private const val SCENE_UNDERSTANDING_COARSE_PERMISSION =
    "android.permission.SCENE_UNDERSTANDING_COARSE"

private const val HEAD_TRACKING_PERMISSION =
    "android.permission.HEAD_TRACKING"

private const val MARKER_DISTANCE_FROM_HEAD = 1.0f

private const val ANCHOR_TRACKING_TIMEOUT_MS = 10_000L

private const val FOX_MODEL_PATH = "models/Fox.glb"

private const val PANEL_WIDTH = 0.36f
private const val PANEL_HEIGHT = 0.21f

private const val FOX_SCALE = 0.002f

private const val FOX_POSITION_X = 0.0f
private const val FOX_POSITION_Y = -0.005f
private const val FOX_POSITION_Z = 0.1f

private const val DEFAULT_MARKER_TITLE = "キツネ"

private const val DEFAULT_MARKER_DESCRIPTION =
    "Survey・Walk・Runの3種類のアニメーションを備えた、\nリギング済みのglTFサンプルモデルです。"

private const val PREFS_NAME = "spatial_marker_store"
private const val PREFS_KEY_MARKERS = "markers"

data class SpatialMarkerRecord(
    val id: Int,
    val title: String,
    val description: String,
)

internal data class DraftMarker(
    val panel: PanelEntity,
    val gltfModel: GltfModel,
    val modelEntity: GltfModelEntity,
    val movableComponent: MovableComponent,
)

internal data class ActiveMarker(
    val record: SpatialMarkerRecord,
    val anchor: Anchor,
    val persistedUuid: UUID,
    val followJob: Job,
    val panel: PanelEntity,
    val gltfModel: GltfModel,
    val modelEntity: GltfModelEntity,
)

/**
 * 永続化したアンカーに紐づく、アプリ側のメタデータ。
 * アンカー自体の姿勢はXRランタイムが保持し、
 * 名前・説明・IDだけをSharedPreferencesに保存する。
 */
internal data class StoredMarker(
    val uuid: UUID,
    val id: Int,
    val title: String,
    val description: String,
)

internal class MarkerStore(context: Context) {
    private val prefs =
        context.applicationContext.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE,
        )

    fun load(): List<StoredMarker> {
        val json = prefs.getString(PREFS_KEY_MARKERS, null) ?: return emptyList()

        return runCatching {
            val array = JSONArray(json)
            (0 until array.length()).map { index ->
                val obj = array.getJSONObject(index)
                StoredMarker(
                    uuid = UUID.fromString(obj.getString("uuid")),
                    id = obj.getInt("id"),
                    title = obj.getString("title"),
                    description = obj.getString("description"),
                )
            }
        }.getOrElse {
            Log.e(TAG, "MarkerStore load failed", it)
            emptyList()
        }
    }

    fun add(marker: StoredMarker) {
        save(load().filter { it.uuid != marker.uuid } + marker)
    }

    fun remove(uuid: UUID) {
        save(load().filter { it.uuid != uuid })
    }

    private fun save(markers: List<StoredMarker>) {
        val array = JSONArray()

        markers.forEach { marker ->
            array.put(
                JSONObject().apply {
                    put("uuid", marker.uuid.toString())
                    put("id", marker.id)
                    put("title", marker.title)
                    put("description", marker.description)
                },
            )
        }

        prefs.edit().putString(PREFS_KEY_MARKERS, array.toString()).apply()
    }
}

/**
 * Home Space / Full Space の切り替え後も維持する状態。
 */
internal class MarkerStateHolder {
    val markers = mutableStateListOf<SpatialMarkerRecord>()

    val activeMarkers = mutableStateMapOf<Int, ActiveMarker>()

    val draftMarkerState = mutableStateOf<DraftMarker?>(null)

    var nextMarkerId = 1

    // 永続化済みアンカーの復元を、起動後に1回だけ行うためのフラグ。
    var restored = false
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261215PersistenceAnchorTheme {
                val session = LocalSession.current

                // Space切り替え時にも同じ状態を保持する。
                val markerState = remember {
                    MarkerStateHolder()
                }

                val markerScope = rememberCoroutineScope()

                if (LocalSpatialCapabilities.current.isSpatialUiEnabled) {
                    Subspace {
                        MySpatialContent(
                            session = session,
                            markerState = markerState,
                            markerScope = markerScope,
                            onRequestHomeSpace = {
                                session?.scene?.requestHomeSpace()
                            },
                            onRequestFullSpace = {
                                session?.scene?.requestFullSpace()
                            },
                        )
                    }
                } else {
                    My2DContent(
                        session = session,
                        markerState = markerState,
                        markerScope = markerScope,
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
internal fun MySpatialContent(
    session: Session?,
    markerState: MarkerStateHolder,
    markerScope: CoroutineScope,
    onRequestHomeSpace: () -> Unit,
    onRequestFullSpace: () -> Unit,
) {
    SpatialPanel(
        SubspaceModifier
            .width(1024.dp)
            .height(700.dp)
            .resizable()
            .movable(),
    ) {
        Surface {
            MainContent(
                session = session,
                markerState = markerState,
                markerScope = markerScope,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
            )
        }

        Orbiter(
            anchorPoint = OrbiterAnchorPoint.TopEnd,
            offset = DpVolumeOffset(y = 20.dp),
            shape = SpatialRoundedCornerShape(CornerSize(28.dp)),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onRequestFullSpace,
                ) {
                    Text(
                        text = "フルスペース",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }

                Button(
                    onClick = onRequestHomeSpace,
                ) {
                    Text(
                        text = "ホームスペース",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@Composable
internal fun My2DContent(
    session: Session?,
    markerState: MarkerStateHolder,
    markerScope: CoroutineScope,
    onRequestFullSpace: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            MainContent(
                session = session,
                markerState = markerState,
                markerScope = markerScope,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(48.dp),
            )

            Button(
                onClick = onRequestFullSpace,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(24.dp),
            ) {
                Text(
                    text = "フルスペースへ移動",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
internal fun MainContent(
    session: Session?,
    markerState: MarkerStateHolder,
    markerScope: CoroutineScope,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = markerScope

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val markerStore = remember { MarkerStore(context) }

    val markers = markerState.markers
    val activeMarkers = markerState.activeMarkers

    var draftMarker by markerState.draftMarkerState

    var hasScenePermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                SCENE_UNDERSTANDING_COARSE_PERMISSION,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }

    var hasHeadTrackingPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                HEAD_TRACKING_PERMISSION,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val scenePermissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            hasScenePermission = granted
            Log.d(TAG, "Scene permission granted=$granted")
        }

    val headTrackingPermissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            hasHeadTrackingPermission = granted
            Log.d(TAG, "Head tracking permission granted=$granted")
        }

    var titleInput by remember {
        mutableStateOf(DEFAULT_MARKER_TITLE)
    }

    var descriptionInput by remember {
        mutableStateOf(DEFAULT_MARKER_DESCRIPTION)
    }

    var statusMessage by remember {
        mutableStateOf("準備完了")
    }

    var sessionReady by remember {
        mutableStateOf(false)
    }

    // XR Session の設定。アンカーの永続化(ローカル)を有効にする。
    fun configureXRSession(xrSession: Session) {
        val updatedConfig = Config.Builder(xrSession.config)
            .setDeviceTracking(DeviceTrackingMode.SPATIAL)
            .setAnchorPersistence(AnchorPersistenceMode.LOCAL)
            .build()

        when (val result = xrSession.configure(updatedConfig)) {
            is SessionConfigureSuccess -> {
                sessionReady = true
                statusMessage = "XR セッション準備完了"
                Log.d(TAG, "XR session configured: SPATIAL + anchor persistence LOCAL")
            }

            else -> {
                sessionReady = false
                statusMessage =
                    "XR セッション設定に失敗しました: ${result::class.simpleName}"

                Log.e(
                    TAG,
                    "XR session configuration failed: ${result::class.simpleName}",
                )
            }
        }
    }

    LaunchedEffect(
        session,
        hasHeadTrackingPermission,
        hasScenePermission,
    ) {
        sessionReady = false

        if (
            session != null &&
            hasHeadTrackingPermission &&
            hasScenePermission
        ) {
            try {
                configureXRSession(session)
            } catch (e: Exception) {
                Log.e(TAG, "XR session configuration failed", e)
                sessionReady = false
                statusMessage = "セッション設定エラー: ${e.message}"
            }
        } else if (session != null) {
            statusMessage =
                "ヘッドトラッキングと空間理解の権限を許可してください"
        } else {
            statusMessage = "XR Session が利用できません"
        }
    }

    // Full / Home Space の切り替え後に、全アンカーの現在位置をパネルへ反映し直す。
    // anchor.state が更新されなくても、切り替え直後に必ず位置を合わせる。
    LaunchedEffect(session) {
        val xrSession = session ?: return@LaunchedEffect

        activeMarkers.values.forEach { m ->
            val st = m.anchor.state.value

            if (st.trackingState == TrackingState.TRACKING) {
                runCatching {
                    m.panel.setPose(
                        xrSession.scene.perceptionSpace.transformPoseTo(
                            st.pose,
                            xrSession.scene.activitySpace,
                        ),
                        Space.ACTIVITY,
                    )
                    m.panel.setEnabled(true)
                }
            }
        }
    }

    // ヘッドトラッキングの姿勢を基準に、正面1mの位置を取得する。
    // 戻り値は ActivitySpace 座標。
    fun getPoseInFrontOfHead(xrSession: Session): Pose {
        val devicePoseInPerception =
            ArDevice.getInstance(xrSession).state.value.devicePose

        val headPoseInActivity =
            xrSession.scene.perceptionSpace.transformPoseTo(
                devicePoseInPerception,
                xrSession.scene.activitySpace,
            )

        val markerLocalPose = Pose(
            translation = Vector3(
                0f,
                0f,
                -MARKER_DISTANCE_FROM_HEAD,
            ),
            rotation = Quaternion.Identity,
        )

        return headPoseInActivity compose markerLocalPose
    }

    // 位置決めパネルの Android View を生成する。
    fun createMarkerView(
        title: String,
        description: String,
    ): View {
        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.rgb(28, 38, 52))
            setPadding(12, 8, 12, 8)
        }

        val textContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 2, 8, 2)
        }

        val titleView = TextView(context).apply {
            text = title
            textSize = 36f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL
            setTypeface(null, android.graphics.Typeface.BOLD)
            maxLines = 1
        }

        val descriptionView = TextView(context).apply {
            text = description
            textSize = 25f
            setTextColor(Color.rgb(225, 232, 240))
            gravity = Gravity.CENTER_VERTICAL
            setLineSpacing(5f, 1.05f)
            maxLines = 4
        }

        textContainer.addView(
            titleView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        textContainer.addView(
            descriptionView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = 8
            },
        )

        root.addView(
            textContainer,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                (context.resources.displayMetrics.heightPixels * 0.55f).toInt(),
                Gravity.BOTTOM,
            ),
        )

        return root
    }

    // 仮パネル、Fox、モデルリソースを破棄する。
    fun clearDraft() {
        val draft = draftMarker ?: return

        runCatching {
            draft.modelEntity.parent = null
            draft.panel.parent = null
            draft.panel.setEnabled(false)
        }.onFailure {
            Log.w(TAG, "Draft entity detach failed: ${it.message}")
        }

        runCatching {
            draft.gltfModel.close()
        }.onFailure {
            Log.w(TAG, "Draft model close failed: ${it.message}")
        }

        draftMarker = null
    }

    // 正面1mに位置決めパネルを表示する。
    // この段階ではMovableComponentを付けて移動可能にする。
    fun showDraftMarker() {
        val xrSession = session

        if (xrSession == null) {
            statusMessage = "XR Session が利用できません"
            return
        }

        if (!hasHeadTrackingPermission) {
            statusMessage = "ヘッドトラッキング権限を許可してください"
            headTrackingPermissionLauncher.launch(
                HEAD_TRACKING_PERMISSION,
            )
            return
        }

        if (!sessionReady) {
            statusMessage = "XR セッションの設定が完了していません"
            return
        }

        val title = titleInput.trim()

        if (title.isEmpty()) {
            statusMessage = "名前を入力してください"
            return
        }

        clearDraft()

        scope.launch {
            var loadedModel: GltfModel? = null
            var createdPanel: PanelEntity? = null
            var createdFox: GltfModelEntity? = null

            try {
                val markerPose = getPoseInFrontOfHead(xrSession)

                val panel = PanelEntity.create(
                    session = xrSession,
                    view = createMarkerView(
                        title,
                        descriptionInput.trim(),
                    ),
                    dimensions = FloatSize2d(
                        PANEL_WIDTH,
                        PANEL_HEIGHT,
                    ),
                    name = "Fox_Anchor_Draft_Panel",
                    pose = markerPose,
                    parent = xrSession.scene.activitySpace,
                )

                createdPanel = panel

                val movable = MovableComponent.createSystemMovable(
                    xrSession,
                    false,
                )

                val added = panel.addComponent(movable)

                if (!added) {
                    throw IllegalStateException(
                        "MovableComponentを追加できませんでした",
                    )
                }

                Log.d(TAG, "MovableComponent added=$added")

                statusMessage = "Fox.glb を読み込んでいます..."

                val gltfModel = GltfModel.create(
                    xrSession,
                    Paths.get(FOX_MODEL_PATH),
                )

                loadedModel = gltfModel

                val modelEntity = GltfModelEntity.create(
                    session = xrSession,
                    model = gltfModel,
                    pose = Pose.Identity,
                )

                createdFox = modelEntity

                modelEntity.parent = panel

                modelEntity.setPose(
                    Pose(
                        translation = Vector3(
                            FOX_POSITION_X,
                            FOX_POSITION_Y,
                            FOX_POSITION_Z,
                        ),
                        rotation = Quaternion.Identity,
                    ),
                    Space.PARENT,
                )

                modelEntity.setScale(FOX_SCALE)

                draftMarker = DraftMarker(
                    panel = panel,
                    gltfModel = gltfModel,
                    modelEntity = modelEntity,
                    movableComponent = movable,
                )

                loadedModel = null
                createdPanel = null
                createdFox = null

                statusMessage =
                    "位置決めパネルを表示しました。Foxと一緒にパネルを移動してください"

            } catch (e: Throwable) {
                Log.e(TAG, "showDraftMarker failed", e)

                runCatching {
                    createdFox?.parent = null
                    createdPanel?.parent = null
                    createdPanel?.setEnabled(false)
                    loadedModel?.close()
                }

                statusMessage =
                    "パネル表示エラー: ${e::class.simpleName}: ${e.message}"
            }
        }
    }

    // Anchorの追跡姿勢をPanelEntityへ反映する。
    //
    // Anchor.state は StateFlow。
    // AnchorのposeはPerceptionSpace座標なので、
    // ActivitySpace座標へ変換してからPanelEntityへ設定する。
    // 復元直後のパネルは無効化されているため、TRACKINGになった時点で有効化する。
    fun startAnchorFollowing(
        xrSession: Session,
        anchor: Anchor,
        panel: PanelEntity,
    ): Job {
        return scope.launch {
            anchor.state.collect { anchorState ->

                if (anchorState.trackingState != TrackingState.TRACKING) {
                    Log.d(
                        TAG,
                        "Anchor tracking state=${anchorState.trackingState}",
                    )
                    return@collect
                }

                try {
                    val activityPose =
                        xrSession.scene.perceptionSpace.transformPoseTo(
                            anchorState.pose,
                            xrSession.scene.activitySpace,
                        )

                    panel.setPose(
                        activityPose,
                        Space.ACTIVITY,
                    )

                    panel.setEnabled(true)

                } catch (e: Exception) {
                    Log.e(
                        TAG,
                        "Anchor pose update failed",
                        e,
                    )
                }
            }
        }
    }

    // 永続化済みアンカーを読み込み、パネルとFoxを再構築する。
    // アプリ起動後に1回だけ実行する。
    suspend fun restorePersistedMarkers(xrSession: Session) {
        val stored = markerStore.load()

        if (stored.isEmpty()) {
            return
        }

        // ランタイム側に実在するUUIDだけを復元対象にする。
        val runtimeUuids: Set<UUID> = try {
            Anchor.getPersistedAnchorUuids(xrSession).toSet()
        } catch (e: Throwable) {
            Log.e(TAG, "getPersistedAnchorUuids failed", e)
            statusMessage = "永続化アンカーの取得に失敗しました: ${e.message}"
            return
        }

        // 保存済みIDと衝突しないように採番を進める。
        markerState.nextMarkerId = maxOf(
            markerState.nextMarkerId,
            (stored.maxOfOrNull { it.id } ?: 0) + 1,
        )

        var restoredCount = 0

        for (entry in stored) {
            if (entry.uuid !in runtimeUuids) {
                Log.w(TAG, "Persisted anchor missing in runtime: ${entry.uuid}")
                markerStore.remove(entry.uuid)
                continue
            }

            var loadedAnchor: Anchor? = null
            var loadedModel: GltfModel? = null
            var createdPanel: PanelEntity? = null
            var createdFox: GltfModelEntity? = null

            try {
                val result = Anchor.load(xrSession, entry.uuid)

                if (result !is AnchorCreateSuccess) {
                    Log.w(
                        TAG,
                        "Anchor.load failed: ${result::class.simpleName}",
                    )
                    continue
                }

                val anchor = result.anchor
                loadedAnchor = anchor

                // TRACKING になるまではパネルを無効にしておく。
                val panel = PanelEntity.create(
                    session = xrSession,
                    view = createMarkerView(entry.title, entry.description),
                    dimensions = FloatSize2d(
                        PANEL_WIDTH,
                        PANEL_HEIGHT,
                    ),
                    name = "Fox_Anchor_Restored_Panel_${entry.id}",
                    pose = Pose.Identity,
                    parent = xrSession.scene.activitySpace,
                )

                createdPanel = panel
                panel.setEnabled(false)

                val gltfModel = GltfModel.create(
                    xrSession,
                    Paths.get(FOX_MODEL_PATH),
                )

                loadedModel = gltfModel

                val modelEntity = GltfModelEntity.create(
                    session = xrSession,
                    model = gltfModel,
                    pose = Pose.Identity,
                )

                createdFox = modelEntity

                modelEntity.parent = panel

                modelEntity.setPose(
                    Pose(
                        translation = Vector3(
                            FOX_POSITION_X,
                            FOX_POSITION_Y,
                            FOX_POSITION_Z,
                        ),
                        rotation = Quaternion.Identity,
                    ),
                    Space.PARENT,
                )

                modelEntity.setScale(FOX_SCALE)

                val followJob = startAnchorFollowing(
                    xrSession = xrSession,
                    anchor = anchor,
                    panel = panel,
                )

                val record = SpatialMarkerRecord(
                    id = entry.id,
                    title = entry.title,
                    description = entry.description,
                )

                activeMarkers[record.id] = ActiveMarker(
                    record = record,
                    anchor = anchor,
                    persistedUuid = entry.uuid,
                    followJob = followJob,
                    panel = panel,
                    gltfModel = gltfModel,
                    modelEntity = modelEntity,
                )

                markers.add(record)

                loadedAnchor = null
                loadedModel = null
                createdPanel = null
                createdFox = null

                restoredCount++

                Log.d(TAG, "Anchor restored: id=${record.id} uuid=${entry.uuid}")

            } catch (e: Throwable) {
                Log.e(TAG, "Restore failed: uuid=${entry.uuid}", e)

                runCatching {
                    createdFox?.parent = null
                    createdPanel?.parent = null
                    createdPanel?.setEnabled(false)
                    loadedModel?.close()
                    loadedAnchor?.detach()
                }
            }
        }

        statusMessage = "永続化済みアンカーを ${restoredCount} 件復元しました"
    }

    // セッション準備完了後に、永続化済みアンカーを1回だけ復元する。
    // 復元処理はActivity側のスコープで実行し、再コンポーズで中断されないようにする。
    LaunchedEffect(session, sessionReady) {
        val xrSession = session ?: return@LaunchedEffect

        if (!sessionReady || markerState.restored) {
            return@LaunchedEffect
        }

        markerState.restored = true

        scope.launch {
            restorePersistedMarkers(xrSession)
        }
    }

    // 仮パネルの位置にAnchorを作成し、永続化する。
    // PanelEntityはActivitySpaceに置いたまま追従させる。
    fun createAnchorForDraft() {
        val xrSession = session

        if (xrSession == null) {
            statusMessage = "XR Session が利用できません"
            return
        }

        val draft = draftMarker

        if (draft == null) {
            statusMessage = "先に位置決めパネルを表示してください"
            return
        }

        if (!hasScenePermission) {
            statusMessage = "空間理解権限を許可してください"
            scenePermissionLauncher.launch(
                SCENE_UNDERSTANDING_COARSE_PERMISSION,
            )
            return
        }

        if (!hasHeadTrackingPermission) {
            statusMessage = "ヘッドトラッキング権限を許可してください"
            headTrackingPermissionLauncher.launch(
                HEAD_TRACKING_PERMISSION,
            )
            return
        }

        if (!sessionReady) {
            statusMessage = "XR セッションの設定が完了していません"
            return
        }

        val markerTitle = titleInput.trim()
        val markerDescription = descriptionInput.trim()

        if (markerTitle.isEmpty()) {
            statusMessage = "名前を入力してください"
            return
        }

        scope.launch {
            var createdAnchor: Anchor? = null
            var followJob: Job? = null
            var persistedUuid: UUID? = null

            try {
                val panel = draft.panel

                // 移動後のパネルの姿勢を取得する。
                val activityPose = panel.getPose(Space.ACTIVITY)

                // Anchor.create用にPerceptionSpace座標へ変換する。
                val perceptionPose =
                    xrSession.scene.activitySpace.transformPoseTo(
                        activityPose,
                        xrSession.scene.perceptionSpace,
                    )

                Log.d(TAG, "Panel Activity pose=$activityPose")
                Log.d(TAG, "Anchor Perception pose=$perceptionPose")

                when (
                    val result = Anchor.create(
                        xrSession,
                        perceptionPose,
                    )
                ) {
                    is AnchorCreateSuccess -> {
                        val anchor = result.anchor
                        createdAnchor = anchor

                        statusMessage =
                            "アンカーのトラッキングを確認しています..."

                        // TRACKINGになるまで待つ。
                        val trackingState = withTimeoutOrNull(
                            ANCHOR_TRACKING_TIMEOUT_MS,
                        ) {
                            anchor.state.first {
                                it.trackingState == TrackingState.TRACKING
                            }
                        }

                        if (trackingState == null) {
                            anchor.detach()
                            createdAnchor = null

                            statusMessage =
                                "アンカーのトラッキングが確立しませんでした"

                            return@launch
                        }

                        // アンカーを永続化し、UUIDを取得する。
                        statusMessage = "アンカーを永続化しています..."

                        val uuid = anchor.persist()
                        persistedUuid = uuid

                        Log.d(TAG, "Anchor persisted: uuid=$uuid")

                        // 位置決め時のMovableComponentを取り外す。
                        // 確定後のパネルはユーザー操作で移動できないようにする。
                        panel.removeComponent(draft.movableComponent)

                        // Anchorの追跡姿勢をPanelEntityに反映する処理を開始。
                        followJob = startAnchorFollowing(
                            xrSession = xrSession,
                            anchor = anchor,
                            panel = panel,
                        )

                        val record = SpatialMarkerRecord(
                            id = markerState.nextMarkerId++,
                            title = markerTitle,
                            description = markerDescription,
                        )

                        // 名前・説明・IDをUUIDと紐づけて保存する。
                        markerStore.add(
                            StoredMarker(
                                uuid = uuid,
                                id = record.id,
                                title = record.title,
                                description = record.description,
                            ),
                        )

                        activeMarkers[record.id] = ActiveMarker(
                            record = record,
                            anchor = anchor,
                            persistedUuid = uuid,
                            followJob = followJob,
                            panel = panel,
                            gltfModel = draft.gltfModel,
                            modelEntity = draft.modelEntity,
                        )

                        markers.add(record)

                        // 仮パネルの状態から作成済み状態へ移行する。
                        draftMarker = null

                        createdAnchor = null
                        followJob = null
                        persistedUuid = null

                        statusMessage =
                            "アンカーを作成・永続化しました: ${record.title}"

                        Log.d(
                            TAG,
                            "Anchor tracking started: id=${record.id}",
                        )
                    }

                    is AnchorCreateResourcesExhausted -> {
                        statusMessage =
                            "アンカーリソースの上限に達しました"
                    }

                    is AnchorCreateTrackingUnavailable -> {
                        statusMessage =
                            "アンカー作成時にトラッキングを利用できませんでした"
                    }

                    else -> {
                        statusMessage =
                            "アンカー作成に失敗しました: ${result::class.simpleName}"
                    }
                }

            } catch (e: Throwable) {
                Log.e(TAG, "createAnchorForDraft failed", e)

                followJob?.cancel()

                createdAnchor?.let { anchor ->
                    runCatching {
                        anchor.detach()
                    }.onFailure {
                        Log.e(TAG, "Anchor detach failed", it)
                    }
                }

                // 永続化後に失敗した場合は、永続化データも取り消す。
                persistedUuid?.let { uuid ->
                    runCatching {
                        Anchor.unpersist(xrSession, uuid)
                        markerStore.remove(uuid)
                    }.onFailure {
                        Log.e(TAG, "Anchor unpersist failed", it)
                    }
                }

                statusMessage =
                    "アンカー作成エラー: ${e::class.simpleName}: ${e.message}"
            }
        }
    }

    // 作成済みアンカー・パネル・Fox・永続化データを削除する。
    fun deleteMarker(record: SpatialMarkerRecord) {
        val active = activeMarkers.remove(record.id)

        if (active != null) {
            // 追従処理を停止する。
            active.followJob.cancel()

            runCatching {
                active.modelEntity.parent = null
                active.panel.parent = null
                active.panel.setEnabled(false)
            }.onFailure {
                Log.w(TAG, "Panel detach failed: ${it.message}")
            }

            runCatching {
                active.anchor.detach()
            }.onFailure {
                Log.w(TAG, "Anchor detach failed: ${it.message}")
            }

            runCatching {
                active.gltfModel.close()
            }.onFailure {
                Log.w(TAG, "GltfModel close failed: ${it.message}")
            }

            // 永続化データ(ランタイム側とアプリ側メタデータ)を削除する。
            markerStore.remove(active.persistedUuid)

            val xrSession = session

            if (xrSession != null) {
                scope.launch {
                    runCatching {
                        Anchor.unpersist(xrSession, active.persistedUuid)
                    }.onFailure {
                        Log.w(TAG, "Anchor unpersist failed: ${it.message}")
                    }
                }
            }

            Log.d(
                TAG,
                "Anchor and model released: id=${record.id}",
            )
        }

        markers.removeAll {
            it.id == record.id
        }

        statusMessage =
            "アンカーとFoxモデルを削除しました: ${record.title}"
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            text = stringResource(R.string.hello_android_xr),
            style = MaterialTheme.typography.headlineLarge,
        )

        Text(
            text = "状態: $statusMessage",
            style = MaterialTheme.typography.titleLarge,
        )

        if (!hasHeadTrackingPermission) {
            Button(
                onClick = {
                    headTrackingPermissionLauncher.launch(
                        HEAD_TRACKING_PERMISSION,
                    )
                },
                modifier = Modifier.height(60.dp),
            ) {
                Text(
                    text = "ヘッドトラッキング権限を許可",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        }

        if (!hasScenePermission) {
            Button(
                onClick = {
                    scenePermissionLauncher.launch(
                        SCENE_UNDERSTANDING_COARSE_PERMISSION,
                    )
                },
                modifier = Modifier.height(60.dp),
            ) {
                Text(
                    text = "空間理解権限を許可",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        }

        OutlinedTextField(
            value = titleInput,
            onValueChange = { titleInput = it },
            label = {
                Text(
                    text = "名前",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            textStyle = MaterialTheme.typography.headlineSmall,
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focusState ->
                    if (!focusState.isFocused) {
                        keyboardController?.hide()
                    }
                },
        )

        OutlinedTextField(
            value = descriptionInput,
            onValueChange = { descriptionInput = it },
            label = {
                Text(
                    text = "説明",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            textStyle = MaterialTheme.typography.titleMedium,
            minLines = 2,
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focusState ->
                    if (!focusState.isFocused) {
                        keyboardController?.hide()
                    }
                },
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    showDraftMarker()
                },
                enabled = session != null && sessionReady,
                modifier = Modifier.height(60.dp),
            ) {
                Text(
                    text = "位置決めパネルを表示",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            Button(
                onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    createAnchorForDraft()
                },
                enabled = session != null &&
                        sessionReady &&
                        draftMarker != null,
                modifier = Modifier.height(60.dp),
            ) {
                Text(
                    text = "この位置にアンカー作成",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            OutlinedButton(
                onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    clearDraft()
                    statusMessage = "仮パネルを破棄しました"
                },
                enabled = draftMarker != null,
                modifier = Modifier.height(60.dp),
            ) {
                Text(
                    text = "仮パネルを破棄",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

        }

        Text(
            text = "作成済みアンカー: ${markers.size}",
            style = MaterialTheme.typography.headlineSmall,
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = markers,
                key = { it.id },
            ) { marker ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = marker.title,
                            style = MaterialTheme.typography.titleLarge,
                        )

                        if (marker.description.isNotBlank()) {
                            Text(
                                text = marker.description,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }

                        Text(
                            text = "ID: ${marker.id}",
                            style = MaterialTheme.typography.bodyMedium,
                        )

                        Text(
                            text = "モデル: Fox.glb",
                            style = MaterialTheme.typography.bodyMedium,
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = {
                                deleteMarker(marker)
                            },
                            modifier = Modifier.height(56.dp),
                        ) {
                            Text(
                                text = "アンカーとモデルを削除",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FullSpaceIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        Icon(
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
    FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        Icon(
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
    OnePlanetAndroidXRSample261215PersistenceAnchorTheme {
        val markerState = remember {
            MarkerStateHolder()
        }

        val markerScope = rememberCoroutineScope()

        My2DContent(
            session = null,
            markerState = markerState,
            markerScope = markerScope,
            onRequestFullSpace = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261215PersistenceAnchorTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261215PersistenceAnchorTheme {
        HomeSpaceIconButton(onClick = {})
    }
}