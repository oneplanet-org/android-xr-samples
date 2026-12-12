package com.example.oneplanetandroidxrsample261221qrcodetracking

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.xr.arcore.QrCode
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
import androidx.xr.runtime.QrCodeTrackingMode
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionConfigureSuccess
import androidx.xr.runtime.manifest.SCENE_UNDERSTANDING_COARSE
import androidx.xr.runtime.math.Pose
import androidx.xr.scenecore.GltfModel
import androidx.xr.scenecore.GltfModelEntity
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261221qrcodetracking.ui.theme.OnePlanetAndroidXRSample261221QRCodeTrackingTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collectLatest
import java.nio.file.Paths
import java.util.Locale

/*
 * ■ 元サンプルからの主な修正点
 *   A. 3D モデルの生成を、設定変更の LaunchedEffect から分離した。
 *      元は QR サイズやモードを切り替えるたびに GLB を読み込み直してエンティティを増やし、
 *      破棄もしていなかった(リーク・メモリ増加)。今は Session ごとに1回だけ作り、終了時に外す。
 *   B. QR の購読を collectLatest にした。
 *      元は collect の中でさらに state.collect をしていたため、内側が終わらず、
 *      2つ目以降の QR や QR の入れ替わりを一切処理できなかった。
 *   C. session.configure の結果を確認するようにした(元は結果を見ずに「SUCCEEDED」と出していた)。
 *   D. CancellationException を握りつぶさないようにした(元は Throwable を catch していた)。
 *   E. 権限がないときは構成しない(元は権限を待たずに構成していた)。
 *   F. 3D モデルは Full Space(isContent3dEnabled)のときだけ生成する。
 *   G. 画面テキストの更新を約10Hzに間引き、リフレクションと Log を毎フレーム実行しない。
 *   H. 画面の状態を QrUiState 1つにまとめ、引数の数を減らした。
 *   I. QR が TRACKING でないときはモデルを隠す。
 */

private const val TAG = "QR_DEBUG"

// GLB の置き場所(assets/models/)。ファイルが無いと画面にエラーが出る。
private const val MODEL_DIR = "models"
private const val MODEL_FILE = "Duck.glb"
private const val MODEL_SCALE = 0.05f

// 画面テキストの更新間隔の下限(ns)。約10Hz。
private const val UI_UPDATE_INTERVAL_NS = 100_000_000L

/** 画面に出す QR 追跡の状態。 */
data class QrUiState(
    val trackingAvailability: String = "Tracking: Idle",
    val contentText: String = "QR Content: -",
    val decodedText: String = "",
    val poseText: String = "Pose: 未検出",
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261221QRCodeTrackingTheme {
                val context = LocalContext.current
                val session = LocalSession.current
                val capabilities = LocalSpatialCapabilities.current
                val isSpatialUiEnabled = capabilities.isSpatialUiEnabled
                val isContent3dEnabled = capabilities.isContent3dEnabled

                var hasCoarsePermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(
                            context,
                            SCENE_UNDERSTANDING_COARSE,
                        ) == PackageManager.PERMISSION_GRANTED
                    )
                }
                val requestCoarsePermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { isGranted ->
                    Log.d(TAG, "Permission result: isGranted=$isGranted")
                    hasCoarsePermission = isGranted
                }
                LaunchedEffect(Unit) {
                    if (!hasCoarsePermission) {
                        requestCoarsePermissionLauncher.launch(SCENE_UNDERSTANDING_COARSE)
                    }
                }

                var trackingMode by remember { mutableStateOf(QrCodeTrackingMode.DYNAMIC) }
                var qrCodeSizeMeters by remember { mutableFloatStateOf(0f) }
                var uiState by remember { mutableStateOf(QrUiState()) }

                // QR に重ねる 3D モデル。生成は下の Effect A、使用は Effect B。
                var modelEntity by remember { mutableStateOf<GltfModelEntity?>(null) }

                // Effect A: 3D モデルを Session ごとに1回だけ作り、終了時に外す。
                LaunchedEffect(session, isContent3dEnabled) {
                    if (session == null || !isContent3dEnabled) return@LaunchedEffect
                    var entity: GltfModelEntity? = null
                    try {
                        val gltfModel = GltfModel.create(session, Paths.get(MODEL_DIR, MODEL_FILE))
                        entity = GltfModelEntity.create(session, gltfModel, Pose.Identity).apply {
                            parent = session.scene.activitySpace
                            setScale(MODEL_SCALE)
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

                // Effect B: QR トラッキングを構成し、QR の状態を購読する。
                LaunchedEffect(session, hasCoarsePermission, trackingMode, qrCodeSizeMeters) {
                    if (session == null) return@LaunchedEffect
                    if (!hasCoarsePermission) {
                        uiState = QrUiState(trackingAvailability = "SCENE_UNDERSTANDING_COARSE 権限が必要です")
                        return@LaunchedEffect
                    }
                    try {
                        // 設定を毎回ゼロから作る。QR サイズを「Auto」に戻したとき、前回のサイズが残らないようにするため。
                        val configBuilder = Config.Builder()
                            .setDeviceTracking(DeviceTrackingMode.SPATIAL)
                            .setQrCodeTracking(trackingMode)
                        if (trackingMode != QrCodeTrackingMode.DISABLED && qrCodeSizeMeters > 0f) {
                            configBuilder.setQrCodeSizeMeters(qrCodeSizeMeters)
                        }
                        Log.d(TAG, "configure: mode=$trackingMode, size=$qrCodeSizeMeters")
                        if (session.configure(configBuilder.build()) !is SessionConfigureSuccess) {
                            uiState = QrUiState(trackingAvailability = "Tracking Err: 構成に失敗しました")
                            return@LaunchedEffect
                        }
                        if (trackingMode == QrCodeTrackingMode.DISABLED) {
                            uiState = QrUiState(trackingAvailability = "Tracking: DISABLED")
                            return@LaunchedEffect
                        }
                        uiState = QrUiState(trackingAvailability = "Tracking: Configured ($trackingMode)")

                        var lastUiNs = 0L
                        var lastLoggedText: String? = null

                        // collectLatest: 新しい QR 一覧が来たら、前の state の購読を打ち切る。
                        QrCode.subscribe(session).collectLatest { qrCodes ->
                            val target = qrCodes.firstOrNull()
                            if (target == null) {
                                modelEntity?.setEnabled(false)
                                uiState = QrUiState(trackingAvailability = "Tracking: 対象なし")
                                return@collectLatest
                            }
                            target.state.collect { state ->
                                val pose = session.scene.perceptionSpace
                                    .transformPoseTo(state.centerPose, session.scene.activitySpace)
                                modelEntity?.apply {
                                    setPose(pose)
                                    setEnabled(state.trackingState == TrackingState.TRACKING)
                                }

                                // 画面テキストは間引く(リフレクションと文字列整形が重いため)。
                                val now = System.nanoTime()
                                if (now - lastUiNs < UI_UPDATE_INTERVAL_NS) return@collect
                                lastUiNs = now

                                val t = pose.translation
                                val r = pose.rotation
                                val decoded = extractQrContent(state)
                                val decodedText = decoded ?: "検出済み (state=${state.trackingState})"
                                val contentText = "QR Content: $decodedText (state=${state.trackingState})"
                                val poseText = String.format(
                                    Locale.US,
                                    "Pos: x=%.3f, y=%.3f, z=%.3f | Rot: x=%.2f, y=%.2f, z=%.2f, w=%.2f",
                                    t.x, t.y, t.z, r.x, r.y, r.z, r.w
                                )
                                uiState = QrUiState(
                                    trackingAvailability = "Tracking: 検出中 (${qrCodes.size}件)",
                                    contentText = contentText,
                                    decodedText = decodedText,
                                    poseText = poseText,
                                )
                                // ログは内容が変わったときだけ。
                                if (contentText != lastLoggedText) {
                                    lastLoggedText = contentText
                                    Log.d("XR_QR_TEST", "$contentText | $poseText")
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "configure or subscribe failed", e)
                        uiState = QrUiState(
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
                            qrCodeSizeMeters = qrCodeSizeMeters,
                            uiState = uiState,
                            onSelectTrackingMode = { trackingMode = it },
                            onSelectQrSizeMeters = { qrCodeSizeMeters = it },
                            onRequestPermission = {
                                requestCoarsePermissionLauncher.launch(SCENE_UNDERSTANDING_COARSE)
                            },
                            onRequestHomeSpace = { session?.scene?.requestHomeSpace() },
                        )
                    }
                } else {
                    My2DContent(
                        session = session,
                        trackingMode = trackingMode,
                        qrCodeSizeMeters = qrCodeSizeMeters,
                        uiState = uiState,
                        onSelectTrackingMode = { trackingMode = it },
                        onSelectQrSizeMeters = { qrCodeSizeMeters = it },
                        onRequestPermission = {
                            requestCoarsePermissionLauncher.launch(SCENE_UNDERSTANDING_COARSE)
                        },
                        onRequestFullSpace = { session?.scene?.requestFullSpace() },
                    )
                }
            }
        }
    }
}

/**
 * QR の中身(文字列)を state から取り出す。
 * State のどのプロパティに入っているかを実行時に探すため、リフレクションを使う。
 * 呼び出しは間引いてあるので負荷は小さい。見つからなければ null。
 */
private fun extractQrContent(state: Any): String? {
    val candidateNames = listOf("contents", "content", "rawData", "data", "text", "stringValue", "value")
    for (name in candidateNames) {
        try {
            val getterName = "get" + name.replaceFirstChar { it.uppercase() }
            val getter = state.javaClass.methods.firstOrNull {
                it.name == getterName && it.parameterCount == 0
            } ?: state.javaClass.methods.firstOrNull { it.name == name && it.parameterCount == 0 }
            when (val value = getter?.invoke(state)) {
                is String -> if (value.isNotEmpty()) return value
                is ByteArray -> if (value.isNotEmpty()) return value.toString(Charsets.UTF_8)
            }
        } catch (_: Exception) {
            // 次の候補へフォールバック
        }
    }
    return null
}

/** 文字列から http(s) の URL を1つ取り出す。ホストがない・別スキームのものは対象外。 */
private fun extractUrl(rawText: String): String? {
    val match = Regex("""https?://[^\s]+""").find(rawText.trim()) ?: return null
    val candidate = match.value.trimEnd('.', ',', ')', ']', '>', '"', '\'')
    val uri = Uri.parse(candidate)
    return if (uri.scheme in listOf("http", "https") && !uri.host.isNullOrBlank()) candidate else null
}

@Composable
fun MySpatialContent(
    session: Session?,
    trackingMode: QrCodeTrackingMode,
    qrCodeSizeMeters: Float,
    uiState: QrUiState,
    onSelectTrackingMode: (QrCodeTrackingMode) -> Unit,
    onSelectQrSizeMeters: (Float) -> Unit,
    onRequestPermission: () -> Unit,
    onRequestHomeSpace: () -> Unit,
) {
    SpatialPanel(SubspaceModifier.width(1280.dp).height(800.dp).resizable().movable()) {
        Surface {
            MainContent(
                session = session,
                trackingMode = trackingMode,
                qrCodeSizeMeters = qrCodeSizeMeters,
                uiState = uiState,
                onSelectTrackingMode = onSelectTrackingMode,
                onSelectQrSizeMeters = onSelectQrSizeMeters,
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
    trackingMode: QrCodeTrackingMode = QrCodeTrackingMode.DYNAMIC,
    qrCodeSizeMeters: Float = 0f,
    uiState: QrUiState = QrUiState(trackingAvailability = "Tracking: Preview"),
    onSelectTrackingMode: (QrCodeTrackingMode) -> Unit = {},
    onSelectQrSizeMeters: (Float) -> Unit = {},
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
                qrCodeSizeMeters = qrCodeSizeMeters,
                uiState = uiState,
                onSelectTrackingMode = onSelectTrackingMode,
                onSelectQrSizeMeters = onSelectQrSizeMeters,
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
    trackingMode: QrCodeTrackingMode = QrCodeTrackingMode.DYNAMIC,
    qrCodeSizeMeters: Float = 0f,
    uiState: QrUiState = QrUiState(),
    onSelectTrackingMode: (QrCodeTrackingMode) -> Unit = {},
    onSelectQrSizeMeters: (Float) -> Unit = {},
    onRequestPermission: () -> Unit = {},
) {
    val context = LocalContext.current
    val targetUrl = remember(uiState.decodedText) { extractUrl(uiState.decodedText) }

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
            FilterChip(
                selected = trackingMode == QrCodeTrackingMode.DYNAMIC,
                onClick = { onSelectTrackingMode(QrCodeTrackingMode.DYNAMIC) },
                label = { Text("DYNAMIC") },
            )
            FilterChip(
                selected = trackingMode == QrCodeTrackingMode.STATIC,
                onClick = { onSelectTrackingMode(QrCodeTrackingMode.STATIC) },
                label = { Text("STATIC") },
            )
            FilterChip(
                selected = trackingMode == QrCodeTrackingMode.DISABLED,
                onClick = { onSelectTrackingMode(QrCodeTrackingMode.DISABLED) },
                label = { Text("DISABLED") },
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = onRequestPermission) {
                Text("権限要求")
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 8.dp)
        ) {
            Text("QR Size:", style = MaterialTheme.typography.bodyMedium)
            // 0f = Auto、それ以外は QR コードの一辺の実寸(m)。
            listOf(0f to "Auto", 0.05f to "5cm", 0.10f to "10cm", 0.20f to "20cm").forEach { (size, label) ->
                FilterChip(
                    selected = qrCodeSizeMeters == size,
                    onClick = { onSelectQrSizeMeters(size) },
                    label = { Text(label) },
                )
            }
        }

        Text(
            text = uiState.trackingAvailability,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 12.dp)
        )
        Text(
            text = uiState.contentText,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp)
        )
        Text(
            text = uiState.poseText,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp)
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(24.dp)
        ) {
            Text(
                text = "QR TEXT",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = uiState.decodedText.ifBlank { "QRコードを映してください" },
                fontSize = 48.sp,
                lineHeight = 56.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
            // QR の中身は外部由来なので、自動では開かず、ボタンを押したときだけ開く。
            Button(
                enabled = targetUrl != null,
                onClick = {
                    val url = targetUrl ?: return@Button
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to open URL: $url", e)
                    }
                },
                modifier = Modifier.padding(top = 16.dp)
            ) {
                Text(
                    text = if (targetUrl != null) "URLを開く" else "URLなし",
                    fontSize = 20.sp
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
    OnePlanetAndroidXRSample261221QRCodeTrackingTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261221QRCodeTrackingTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261221QRCodeTrackingTheme {
        HomeSpaceIconButton(onClick = {})
    }
}