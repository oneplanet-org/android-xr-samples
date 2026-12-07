package com.example.oneplanetandroidxrsample261213ppersistenceanchorspace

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
import androidx.xr.runtime.AnchorPersistenceMode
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
import com.example.oneplanetandroidxrsample261213ppersistenceanchorspace.ui.theme.OnePlanetAndroidXRSample261213pPersistenceAnchorSpaceTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.nio.file.Paths
import java.util.UUID

private const val TAG = "PersistenceAnchorSpace"

private const val HEAD_TRACKING_PERMISSION =
    "android.permission.HEAD_TRACKING"

private const val SCENE_UNDERSTANDING_PERMISSION =
    "android.permission.SCENE_UNDERSTANDING_COARSE"

private const val DEVICE_TRACKING_TIMEOUT_MS = 10_000L
private const val DEVICE_TRACKING_INTERVAL_MS = 100L

private const val ANCHOR_DISTANCE = 0.8f

private const val PREFS_NAME = "anchor_space_persistence"
private const val PREF_ANCHOR_UUID = "anchor_uuid"

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261213pPersistenceAnchorSpaceTheme {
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

    val preferences = remember {
        context.getSharedPreferences(
            PREFS_NAME,
            android.content.Context.MODE_PRIVATE,
        )
    }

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

    var savedAnchorUuid by remember {
        mutableStateOf(
            preferences.getString(PREF_ANCHOR_UUID, null),
        )
    }

    var hasPermissions by remember {
        mutableStateOf(
            context.checkSelfPermission(HEAD_TRACKING_PERMISSION) ==
                    PackageManager.PERMISSION_GRANTED &&
                    context.checkSelfPermission(SCENE_UNDERSTANDING_PERMISSION) ==
                    PackageManager.PERMISSION_GRANTED,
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

    // XR セッションのトラッキングと Anchor 永続化を有効にする
    fun configureXRSession(activeSession: Session): Boolean {
        return try {
            val config = Config.Builder(activeSession.config)
                .setDeviceTracking(DeviceTrackingMode.SPATIAL)
                .setAnchorPersistence(AnchorPersistenceMode.LOCAL)
                .build()

            val result = activeSession.configure(config)

            Log.d(TAG, "configureResult = $result")
            Log.d(TAG, "session.config = ${activeSession.config}")

            if (result is SessionConfigureSuccess) {
                Log.d(TAG, "DeviceTrackingMode.SPATIAL enabled")
                Log.d(TAG, "AnchorPersistenceMode.LOCAL enabled")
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
    ): ArDevice.State? {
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

    // AnchorSpace 内にパネルと Avocado モデルを配置する
    suspend fun attachContentToAnchorSpace(
        activeSession: Session,
        anchorSpace: AnchorSpace,
    ) {
        val textView = TextView(context).apply {
            text = "Persistent Anchor Space"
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
            name = "PersistentAnchorSpacePanel",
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
    }

    // 現在の AnchorSpace を解除する。永続化データは削除しない
    fun releaseAnchorSpace() {
        if (isCreating) {
            status = "処理中は解除できません"
            return
        }

        try {
            gltfEntityState?.let { entity ->
                entity.parent = null
                entity.setEnabled(false)
            }

            panelEntityState?.let { panel ->
                panel.parent = null
                panel.setEnabled(false)
            }

            gltfModelState?.close()

            anchorState?.detach()

            gltfEntityState = null
            panelEntityState = null
            gltfModelState = null
            anchorSpaceState = null
            anchorState = null

            status = "AnchorSpace を解除しました（保存データは保持）"

            Log.d(TAG, "AnchorSpace released")
        } catch (e: Throwable) {
            Log.e(TAG, "releaseAnchorSpace failed", e)
            status = "解除エラー: ${e::class.simpleName}: ${e.message}"
        }
    }

    // Anchor を作成して永続化する
    fun createAndPersistAnchorSpace() {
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

        if (anchorSpaceState != null || isCreating) {
            status = "AnchorSpace はすでに作成されているか、処理中です"
            return
        }

        if (savedAnchorUuid != null) {
            status = "保存済み Anchor があります。復元または保存データ削除を行ってください"
            return
        }

        isCreating = true

        scope.launch {
            try {
                status = "XR セッションを設定しています..."

                if (!configureXRSession(activeSession)) {
                    return@launch
                }

                status = "デバイスのトラッキング開始を待っています..."

                val deviceState = waitForDeviceTracking(activeSession)

                if (deviceState == null) {
                    status =
                        "デバイスのトラッキングが開始されませんでした。周囲を確認して再試行してください"
                    return@launch
                }

                val devicePose = deviceState.devicePose

                Log.d(TAG, "Anchor base devicePose = $devicePose")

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

                        status = "Anchor を永続化しています..."

                        // Anchor を永続化し UUID を取得
                        val uuid = anchor.persist()

                        savedAnchorUuid = uuid.toString()

                        preferences.edit()
                            .putString(
                                PREF_ANCHOR_UUID,
                                uuid.toString(),
                            )
                            .apply()

                        Log.d(TAG, "Persisted Anchor UUID = $uuid")

                        val anchorSpace = AnchorSpace.create(
                            activeSession,
                            anchor,
                        )

                        anchorSpaceState = anchorSpace

                        attachContentToAnchorSpace(
                            activeSession,
                            anchorSpace,
                        )

                        status = "AnchorSpace を作成・保存しました"

                        Log.d(TAG, "Persistent AnchorSpace created")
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
                Log.e(TAG, "createAndPersistAnchorSpace failed", e)

                status =
                    "作成・保存エラー: ${e::class.simpleName}: ${e.message}"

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

    // 保存済み UUID から Anchor を復元する
    fun restoreAnchorSpace() {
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

        if (anchorSpaceState != null || isCreating) {
            status = "AnchorSpace はすでに作成されているか、処理中です"
            return
        }

        val uuidString = savedAnchorUuid

        if (uuidString.isNullOrBlank()) {
            status = "保存済み Anchor がありません"
            return
        }

        isCreating = true

        scope.launch {
            try {
                status = "XR セッションを設定しています..."

                if (!configureXRSession(activeSession)) {
                    return@launch
                }

                val uuid = UUID.fromString(uuidString)

                status = "保存済み Anchor を読み込んでいます..."

                when (
                    val result = Anchor.load(
                        activeSession,
                        uuid,
                    )
                ) {
                    is AnchorCreateSuccess -> {
                        val anchor = result.anchor
                        anchorState = anchor

                        val anchorSpace = AnchorSpace.create(
                            activeSession,
                            anchor,
                        )

                        anchorSpaceState = anchorSpace

                        attachContentToAnchorSpace(
                            activeSession,
                            anchorSpace,
                        )

                        status = "保存済み AnchorSpace を復元しました"

                        Log.d(TAG, "AnchorSpace restored: $uuid")
                    }

                    is AnchorCreateTrackingUnavailable -> {
                        status =
                            "Anchor を復元できません。トラッキングが利用できません"

                        Log.w(TAG, "Anchor restore tracking unavailable")
                    }

                    is AnchorCreateResourcesExhausted -> {
                        status = "アンカーリソースの上限に達しました"

                        Log.w(TAG, "Anchor restore resources exhausted")
                    }

                    else -> {
                        status =
                            "Anchor の復元に失敗しました: ${result::class.simpleName}"

                        Log.e(TAG, "Anchor restore failed: $result")
                    }
                }
            } catch (e: Throwable) {
                Log.e(TAG, "restoreAnchorSpace failed", e)

                status =
                    "復元エラー: ${e::class.simpleName}: ${e.message}"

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

    // 永続化された Anchor を削除する
    fun deletePersistedAnchor() {
        val activeSession = session

        if (activeSession == null) {
            status = "XR Session が利用できません"
            return
        }

        if (isCreating) {
            status = "処理中は削除できません"
            return
        }

        val uuidString = savedAnchorUuid

        if (uuidString.isNullOrBlank()) {
            status = "削除する保存データがありません"
            return
        }

        try {
            // 先に現在の AnchorSpace を解除
            releaseAnchorSpace()

            val uuid = UUID.fromString(uuidString)

            // 永続化データを削除
            Anchor.unpersist(
                activeSession,
                uuid,
            )

            preferences.edit()
                .remove(PREF_ANCHOR_UUID)
                .apply()

            savedAnchorUuid = null

            status = "保存済み Anchor を削除しました"

            Log.d(TAG, "Persisted Anchor deleted: $uuid")
        } catch (e: Throwable) {
            Log.e(TAG, "deletePersistedAnchor failed", e)

            status =
                "保存データ削除エラー: ${e::class.simpleName}: ${e.message}"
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

        Text(
            text = "保存 UUID: ${savedAnchorUuid ?: "なし"}",
            style = MaterialTheme.typography.bodySmall,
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
                onClick = ::createAndPersistAnchorSpace,
                enabled = session != null &&
                        anchorSpaceState == null &&
                        savedAnchorUuid == null &&
                        !isCreating,
            ) {
                Text(
                    if (isCreating) {
                        "処理中..."
                    } else {
                        "作成・保存"
                    },
                )
            }

            Button(
                onClick = ::restoreAnchorSpace,
                enabled = session != null &&
                        anchorSpaceState == null &&
                        savedAnchorUuid != null &&
                        !isCreating,
            ) {
                Text("復元")
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = ::releaseAnchorSpace,
                enabled = anchorSpaceState != null && !isCreating,
            ) {
                Text("AnchorSpaceを解除")
            }

            Button(
                onClick = ::deletePersistedAnchor,
                enabled = session != null &&
                        savedAnchorUuid != null &&
                        !isCreating,
            ) {
                Text("保存データを削除")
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
    OnePlanetAndroidXRSample261213pPersistenceAnchorSpaceTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261213pPersistenceAnchorSpaceTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261213pPersistenceAnchorSpaceTheme {
        HomeSpaceIconButton(onClick = {})
    }
}