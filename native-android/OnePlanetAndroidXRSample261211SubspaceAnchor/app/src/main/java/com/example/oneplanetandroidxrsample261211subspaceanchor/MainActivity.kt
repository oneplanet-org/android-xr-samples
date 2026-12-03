package com.example.oneplanetandroidxrsample261211subspaceanchor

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

import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import androidx.xr.arcore.AnchorRuntimeFailureException

import androidx.xr.compose.platform.LocalSession
import androidx.xr.compose.platform.LocalSpatialCapabilities
import androidx.xr.compose.spatial.ExperimentalFollowingSubspaceApi
import androidx.xr.compose.spatial.Orbiter
import androidx.xr.compose.spatial.OrbiterPosition
import androidx.xr.compose.spatial.Subspace

import androidx.xr.compose.subspace.SpatialGltfModel
import androidx.xr.compose.subspace.SpatialGltfModelSource
import androidx.xr.compose.subspace.SpatialPanel
import androidx.xr.compose.subspace.rememberSpatialGltfModelState
import androidx.xr.compose.subspace.ExperimentalSpatialGltfModelApi

import androidx.xr.compose.subspace.animation.follow.FollowTarget
import androidx.xr.compose.subspace.layout.SpatialRoundedCornerShape
import androidx.xr.compose.subspace.layout.SubspaceModifier
import androidx.xr.compose.subspace.layout.height
import androidx.xr.compose.subspace.layout.movable
import androidx.xr.compose.subspace.layout.offset
import androidx.xr.compose.subspace.layout.resizable
import androidx.xr.compose.subspace.layout.width

import androidx.xr.compose.unit.DpVolumeOffset

import androidx.xr.runtime.Config
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionConfigureSuccess
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.scene

import java.nio.file.Paths

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

import com.example.oneplanetandroidxrsample261211subspaceanchor.ui.theme.OnePlanetAndroidXRSample261211SubspaceAnchorTheme

private const val SCENE_UNDERSTANDING_PERMISSION =
    "android.permission.SCENE_UNDERSTANDING_COARSE"

private const val TAG = "SubspaceAnchor"

private const val ANCHOR_RETRY_COUNT = 5
private const val ANCHOR_RETRY_DELAY_MS = 300L

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261211SubspaceAnchorTheme {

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

                    My2DContent {
                        session?.scene?.requestFullSpace()
                    }
                }
            }
        }
    }
}

@OptIn(
    ExperimentalFollowingSubspaceApi::class,
    ExperimentalSpatialGltfModelApi::class,
)
@Composable
fun MySpatialContent(
    session: Session?,
    onRequestHomeSpace: () -> Unit,
) {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var anchor by remember(session) {
        mutableStateOf<Anchor?>(null)
    }

    var statusMessage by remember {
        mutableStateOf("Session を準備中です…")
    }

    var isTrackingReady by remember(session) {
        mutableStateOf(false)
    }

    // assets/models/Avocado.glb を読み込む
    val avocadoModelState = rememberSpatialGltfModelState(
        source = SpatialGltfModelSource.fromPath(
            Paths.get("models", "Avocado.glb")
        )
    )

    // Session の初期化
    LaunchedEffect(session) {

        val s = session

        if (s == null) {
            statusMessage = "XR Session を取得できません"
            return@LaunchedEffect
        }

        // 現在のSession設定を引き継いで構成する
        val configureResult = s.configure(
            Config.Builder(s.config).build()
        )

        if (configureResult is SessionConfigureSuccess) {

            Log.d(TAG, "configure 成功")

        } else {

            Log.e(
                TAG,
                "configure 失敗: ${configureResult::class.qualifiedName}"
            )

            statusMessage =
                "Session 構成失敗: ${configureResult::class.simpleName}"
        }

        val updated = withTimeoutOrNull(3_000) {
            s.state.drop(2).first()
        }

        Log.d(
            TAG,
            "フレーム更新待ち結果: ${if (updated != null) "OK" else "タイムアウト"}"
        )

        isTrackingReady = true

        if (configureResult is SessionConfigureSuccess) {
            statusMessage = "準備完了。アンカーを作成できます"
        }
    }

    // アンカー作成
    suspend fun createAnchor() {

        val xrSession = session

        if (xrSession == null) {

            statusMessage = "XR Session を取得できません"
            Log.e(TAG, "XR Session is null")

            return
        }

        repeat(ANCHOR_RETRY_COUNT) { attempt ->

            try {

                // ActivitySpace原点からZマイナス方向へ0.5m移動した位置を指定
                val activitySpacePose = Pose(
                    translation = Vector3(
                        0f,
                        0.0f,
                        0.5f,
                    )
                )

                // ActivitySpaceの座標をPerceptionSpaceの座標に変換
                val perceptionPose =
                    xrSession.scene.activitySpace.transformPoseTo(
                        activitySpacePose,
                        xrSession.scene.perceptionSpace
                    )

                Log.d(
                    TAG,
                    "Anchor.create開始 (試行 ${attempt + 1}/$ANCHOR_RETRY_COUNT)"
                )

                Log.d(TAG, "Perception Pose: $perceptionPose")

                when (
                    val result = Anchor.create(
                        xrSession,
                        perceptionPose
                    )
                ) {

                    is AnchorCreateSuccess -> {

                        anchor = result.anchor

                        statusMessage = "アンカーを作成しました！！"

                        Log.d(TAG, "Anchor.create成功")

                        return
                    }

                    is AnchorCreateTrackingUnavailable -> {

                        statusMessage =
                            "アンカー作成失敗：トラッキングを利用できません"

                        Log.e(TAG, "AnchorCreateTrackingUnavailable")

                        return
                    }

                    is AnchorCreateResourcesExhausted -> {

                        statusMessage =
                            "アンカー作成失敗：リソース不足"

                        Log.e(TAG, "AnchorCreateResourcesExhausted")

                        return
                    }

                    else -> {

                        statusMessage =
                            "アンカー作成失敗: ${result::class.qualifiedName}"

                        Log.e(
                            TAG,
                            "Anchor.create returned: ${result::class.qualifiedName}"
                        )

                        return
                    }
                }

            } catch (e: AnchorRuntimeFailureException) {

                Log.w(
                    TAG,
                    "AnchorRuntimeFailureException (試行 ${attempt + 1})",
                    e
                )

                if (attempt == ANCHOR_RETRY_COUNT - 1) {

                    statusMessage =
                        "アンカー作成失敗：ランタイムエラー（リトライ上限）"

                    return
                }

                statusMessage =
                    "リトライ中… (${attempt + 1}/$ANCHOR_RETRY_COUNT)"

                delay(ANCHOR_RETRY_DELAY_MS)

            } catch (e: Exception) {

                statusMessage =
                    "例外: ${e::class.simpleName}: ${e.message}"

                Log.e(TAG, "Anchor.create threw an exception", e)

                return
            }
        }
    }

    // 空間理解権限
    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            if (granted) {

                scope.launch {
                    createAnchor()
                }

            } else {

                statusMessage =
                    "空間理解権限が許可されていません"
            }
        }

    fun requestAnchorCreation() {

        val granted = ContextCompat.checkSelfPermission(
            context,
            SCENE_UNDERSTANDING_PERMISSION,
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {

            scope.launch {
                createAnchor()
            }

        } else {

            permissionLauncher.launch(
                SCENE_UNDERSTANDING_PERMISSION
            )
        }
    }

    // メインWindow
    SpatialPanel(
        SubspaceModifier
            .width(1280.dp)
            .height(800.dp)
            .resizable()
            .movable(),
    ) {

        Surface {

            MainContent(
                statusMessage = statusMessage,
                isAnchorCreated = anchor != null,
                isReady = isTrackingReady,
                onCreateAnchor = ::requestAnchorCreation,
                onResetAnchor = {

                    anchor = null
                    statusMessage = "アンカーを解除しました"
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(48.dp),
            )
        }

        Orbiter(
            position = OrbiterPosition.TopEnd(
                offset = DpVolumeOffset(y = 20.dp)
            ),
            shape = SpatialRoundedCornerShape(
                androidx.compose.foundation.shape.CornerSize(28.dp)
            ),
        ) {

            HomeSpaceIconButton(
                onClick = onRequestHomeSpace,
                modifier = Modifier.size(56.dp),
            )
        }
    }

    // Anchorに連動する独立したSubspace
    val currentAnchor = anchor

    if (currentAnchor != null) {

        Subspace(
            follow = FollowTarget.anchor(currentAnchor),
        ) {

            // Anchorに連動するパネル
            SpatialPanel(
                SubspaceModifier
                    .width(520.dp)
                    .height(300.dp)
                    .offset(
                        x = 0.dp,
                        y = 0.dp,
                        z = 250.dp,
                    ),
            ) {

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxSize(),
                ) {

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        verticalArrangement =
                            Arrangement.spacedBy(16.dp),
                    ) {

                        Text(
                            text = "ANCHORED SUBSPACE",
                            style =
                                MaterialTheme.typography.headlineMedium,
                        )

                        Text(
                            text =
                                "このパネルはAnchorの空間変換に連動するSubspace内に配置されています。",
                            style =
                                MaterialTheme.typography.bodyLarge,
                        )

                        Card {

                            Text(
                                text = "FollowTarget.anchor()",
                                modifier = Modifier.padding(16.dp),
                                style =
                                    MaterialTheme.typography.titleMedium,
                            )
                        }

                        Text(
                            text =
                                "Anchorの位置・向きを基準にSubspaceとパネルが配置されます。",
                            style =
                                MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            // Avocado 3Dモデル
            SpatialGltfModel(
                state = avocadoModelState,
                modifier = SubspaceModifier
                    .offset(
                        x = 200.dp,
                        y = -90.dp,
                        z = 280.dp,
                    )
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

            Text(
                text = stringResource(R.string.hello_android_xr),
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
    statusMessage: String,
    isAnchorCreated: Boolean,
    isReady: Boolean,
    onCreateAnchor: () -> Unit,
    onResetAnchor: () -> Unit,
    modifier: Modifier = Modifier,
) {

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {

        Text(
            text = "Subspace Anchor",
            style = MaterialTheme.typography.headlineLarge,
        )

        Text(
            text = "Anchorに連動するSubspaceの空間配置を確認します。",
            style = MaterialTheme.typography.bodyLarge,
        )

        Card {

            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {

                Text(
                    text = "ステータス",
                    style = MaterialTheme.typography.titleMedium,
                )

                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {

            Button(
                onClick = onCreateAnchor,
                enabled = isReady && !isAnchorCreated,
            ) {
                Text("アンカーを作成")
            }

            Button(
                onClick = onResetAnchor,
                enabled = isAnchorCreated,
            ) {
                Text("アンカーを解除")
            }
        }

        Text(
            text =
                "アンカーを作成すると、Anchorに連動する別のSubspaceにパネルとAvocadoモデルが表示されます。",
            style = MaterialTheme.typography.bodyMedium,
        )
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
                id = R.drawable.ic_full_space_switch
            ),
            contentDescription =
                stringResource(R.string.switch_to_full_space),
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
                id = R.drawable.ic_home_space_switch
            ),
            contentDescription =
                stringResource(R.string.switch_to_home_space),
        )
    }
}

@PreviewLightDark
@Composable
fun My2dContentPreview() {

    OnePlanetAndroidXRSample261211SubspaceAnchorTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {

    OnePlanetAndroidXRSample261211SubspaceAnchorTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {

    OnePlanetAndroidXRSample261211SubspaceAnchorTheme {
        HomeSpaceIconButton(onClick = {})
    }
}