package com.example.oneplanetandroidxrsample261223depth

import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.xr.arcore.Depth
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
import androidx.xr.runtime.DepthEstimationMode
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionConfigureSuccess
import androidx.xr.runtime.manifest.SCENE_UNDERSTANDING_FINE
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261223depth.ui.theme.OnePlanetAndroidXRSample261223DepthTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/*
 * ■ 元サンプルからの主な修正点
 *   A. 元コードが参照していた DepthVisualizer / DepthFrameUiState / DepthVisMode が無く、ビルドできなかった。
 *      この1ファイルに実装した(深度のカラーマップ・グレースケール・信頼度マップの3種類で可視化)。
 *   B. 深度バッファの読み出しを duplicate() 経由にした。
 *      元は state のバッファを直接 get していたため、position/limit を共有して他の読み出しと干渉しうる。
 *      バッファを FloatArray / ByteArray にコピーしてから処理する。
 *   C. 画像の生成を Dispatchers.Default に移し、約10Hzに間引いた。
 *      配列は再利用して、毎フレームの割り当てを減らした。
 *      (元は observeFrames の中身が不明で、毎フレームの重い処理がメインスレッドで動く構造になりやすかった)
 *   D. 無効な画素(RAW で深度が無い画素、NaN や 0 以下)を「データなし」として扱い、色を分けた。
 *      RAW_ONLY は全画素に深度が入るとは限らない(公式)。
 *   E. 信頼度のしきい値を画面で選べるようにし、しきい値未満の画素を暗い灰色にした。
 *      信頼度は 0〜255 の符号なし値のため、Byte を 0xFF で masked する。
 *   F. 深度の推定モード(SMOOTH_ONLY / RAW_ONLY)を画面で切り替えられるようにした。
 *   G. 可視化の凡例(近い〜遠い)、画像中央の十字、深度の最小・最大・有効画素率を表示した。
 *   H. 使われていない readCurrentDepth、visMode の引数、Context の import など、デッドコードを削除した。
 *   I. 権限の要求を Compose の launcher に統一し、androidx.xr.runtime.manifest の定数を使った。
 *      拒否後に再要求できるボタンを付けた。
 *   J. CancellationException を握りつぶさないようにした。session.configure の失敗を画面に出す。
 *   K. 数値の整形に Locale.US を指定した。
 *   L. 状態を DepthSettings / DepthFrameUiState にまとめ、引数の数を減らした。
 *   M. 元の DepthVisualizer(別ファイル)は、この1ファイルに取り込んだ。直した点:
 *      - Bitmap を使い回して、別スレッドで setPixels していた。描画中の Bitmap を書き換えると、
 *        画面が乱れ、更新も通知されない。毎回、新しい Bitmap を作る(約12.5fps なので負荷は小さい)。
 *      - release() で、まだ画面が使っている Bitmap を recycle していた。
 *        「recycled bitmap を描画しようとした」例外で落ちる原因になるため、recycle をやめた。
 *      - 画素ごとに Triple を生成していた(1フレームで数十万個)。色の計算を、Triple なしにした。
 *      - 画素配列を毎フレーム確保していた。再利用する。
 *      - SMOOTH しか読めなかった。RAW_ONLY のときは RAW を読む。
 *      - 無効画素を透明にしていたため、背景色によって見え方が変わった。暗い灰色で塗る。
 *      - 同時に呼ばれたときの排他が無かった。@Synchronized にした。
 *
 * ■ 権限について
 *   深度推定(DepthEstimationMode が DISABLED 以外)には SCENE_UNDERSTANDING_FINE が必要(公式)。
 *   平面や画像のトラッキングで使う COARSE とは別の権限なので、Manifest にも FINE を宣言する。
 */

private const val TAG = "DEPTH"

// 可視化する深度の範囲(m)。この範囲を、近い(赤)〜遠い(青)に割り当てる。
// 元の DepthVisualizer の値(minMeters = 0.2、maxMeters = 5.0)に合わせた。
private const val DEPTH_NEAR_METERS = 0.2f
private const val DEPTH_FAR_METERS = 5.0f

// 画像の更新間隔の下限(ms)。元の DepthVisualizer の値(80ms、約12.5fps)に合わせた。
private const val MIN_RENDER_INTERVAL_MS = 80L

// 信頼度のしきい値の初期値。元の DepthVisualizer の minConfidence = 30 に合わせた。
private const val DEFAULT_CONFIDENCE_THRESHOLD = 30

private val COLOR_NO_DATA: Int = 0xFF202020.toInt()
private val COLOR_LOW_CONFIDENCE: Int = 0xFF505050.toInt()

// 凡例のグラデーション(カラーマップと同じ並び)。
private val LEGEND_COLORS = listOf(
    Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00), Color(0xFF00FFFF), Color(0xFF0000FF),
)

enum class DepthVisMode(val label: String) {
    ALL("すべて"),
    COLORMAP("カラーマップ"),
    GRAYSCALE("グレースケール"),
    CONFIDENCE("信頼度"),
}

/** 画面で切り替えられる設定。 */
data class DepthSettings(
    val estimationMode: DepthEstimationMode = DepthEstimationMode.SMOOTH_ONLY,
    val visMode: DepthVisMode = DepthVisMode.ALL,
    val confidenceThreshold: Int = DEFAULT_CONFIDENCE_THRESHOLD,
    val isRealtime: Boolean = true,
)

data class DepthReadout(
    val status: String = "未取得",
    val centerDepthMeters: Float? = null,
    val centerConfidence: Int? = null,
    val minMeters: Float? = null,
    val maxMeters: Float? = null,
    val validRatio: Float? = null,
    val mapKind: String? = null,
)

data class DepthFrameUiState(
    val readout: DepthReadout = DepthReadout(),
    val colormap: ImageBitmap? = null,
    val grayscale: ImageBitmap? = null,
    val confidence: ImageBitmap? = null,
)

/**
 * 深度マップを、画面に出せる画像(ImageBitmap)に変換する。
 * 配列を再利用するので、render は同時に1つだけ実行する(@Synchronized)。
 */
class DepthVisualizer {
    private var depthValues = FloatArray(0)
    private var confidenceValues = ByteArray(0)
    private var colorPixels = IntArray(0)
    private var grayPixels = IntArray(0)
    private var confidencePixels = IntArray(0)

    /**
     * 対応しているカメラの深度を取得する。
     * 非対応のカメラ指定(Depth.left など)は IllegalStateException になるため、left → mono の順に試す。
     */
    fun resolveDepth(session: Session): Result<Depth> =
        runCatching { Depth.left(session) }.recoverCatching { Depth.mono(session) }

    @Synchronized
    fun render(state: Depth.State, confidenceThreshold: Int): DepthFrameUiState {
        val width = state.width
        val height = state.height
        if (width <= 0 || height <= 0) {
            return DepthFrameUiState(DepthReadout(status = "深度マップがまだ利用できません"))
        }
        val count = width * height

        // SMOOTH があれば SMOOTH、なければ RAW を使う(設定した推定モードに対応する方が入っている)。
        val smooth = state.smoothDepthMap
        val useSmooth = smooth != null
        val depthBuffer = smooth ?: state.rawDepthMap
        val confidenceBuffer = if (useSmooth) state.smoothConfidenceMap else state.rawConfidenceMap
        if (depthBuffer == null) {
            return DepthFrameUiState(DepthReadout(status = "深度バッファがありません"))
        }
        if (depthBuffer.capacity() < count) {
            return DepthFrameUiState(
                DepthReadout(status = "深度バッファが小さすぎます (cap=${depthBuffer.capacity()}, need=$count)")
            )
        }

        if (depthValues.size < count) {
            depthValues = FloatArray(count)
            colorPixels = IntArray(count)
            grayPixels = IntArray(count)
            confidencePixels = IntArray(count)
        }
        // duplicate() で position / limit を独立させ、先頭から読む。
        depthBuffer.duplicate().apply { clear() }.get(depthValues, 0, count)

        val hasConfidence = confidenceBuffer != null && confidenceBuffer.capacity() >= count
        if (hasConfidence) {
            if (confidenceValues.size < count) confidenceValues = ByteArray(count)
            confidenceBuffer!!.duplicate().apply { clear() }.get(confidenceValues, 0, count)
        }

        var minMeters = Float.MAX_VALUE
        var maxMeters = 0f
        var validCount = 0
        val range = DEPTH_FAR_METERS - DEPTH_NEAR_METERS

        for (i in 0 until count) {
            val depth = depthValues[i]
            val confidence = if (hasConfidence) confidenceValues[i].toInt() and 0xFF else 255
            // 信頼度マップは、深度の有無に関わらず、そのまま灰色で出す。
            confidencePixels[i] = grayColor(confidence)

            val valid = depth.isFinite() && depth > 0f
            if (!valid) {
                colorPixels[i] = COLOR_NO_DATA
                grayPixels[i] = COLOR_NO_DATA
                continue
            }
            validCount++
            if (depth < minMeters) minMeters = depth
            if (depth > maxMeters) maxMeters = depth

            if (confidence < confidenceThreshold) {
                colorPixels[i] = COLOR_LOW_CONFIDENCE
                grayPixels[i] = COLOR_LOW_CONFIDENCE
            } else {
                val t = ((depth - DEPTH_NEAR_METERS) / range).coerceIn(0f, 1f)
                colorPixels[i] = depthColor(t)
                grayPixels[i] = grayColor((255f * (1f - t)).toInt()) // 近いほど白
            }
        }

        val centerIndex = (height / 2) * width + (width / 2)
        val centerDepth = depthValues[centerIndex].takeIf { it.isFinite() && it > 0f }
        val centerConfidence = if (hasConfidence) confidenceValues[centerIndex].toInt() and 0xFF else null

        return DepthFrameUiState(
            readout = DepthReadout(
                status = "取得成功 (${width}x${height})",
                centerDepthMeters = centerDepth,
                centerConfidence = centerConfidence,
                minMeters = if (validCount > 0) minMeters else null,
                maxMeters = if (validCount > 0) maxMeters else null,
                validRatio = validCount.toFloat() / count,
                mapKind = if (useSmooth) "SMOOTH" else "RAW",
            ),
            colormap = Bitmap.createBitmap(colorPixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap(),
            grayscale = Bitmap.createBitmap(grayPixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap(),
            confidence = if (hasConfidence) {
                Bitmap.createBitmap(confidencePixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
            } else {
                null
            },
        )
    }
}

private fun grayColor(value: Int): Int {
    val v = value.coerceIn(0, 255)
    return (0xFF shl 24) or (v shl 16) or (v shl 8) or v
}

/** 0(近い)〜1(遠い)を、赤 → 黄 → 緑 → 水色 → 青 に割り当てる。 */
private fun depthColor(t: Float): Int {
    val x = t.coerceIn(0f, 1f) * 4f
    val segment = x.toInt().coerceAtMost(3)
    val f = x - segment
    val r: Int
    val g: Int
    val b: Int
    when (segment) {
        0 -> { r = 255; g = (255 * f).toInt(); b = 0 }            // 赤 → 黄
        1 -> { r = (255 * (1f - f)).toInt(); g = 255; b = 0 }     // 黄 → 緑
        2 -> { r = 0; g = 255; b = (255 * f).toInt() }            // 緑 → 水色
        else -> { r = 0; g = (255 * (1f - f)).toInt(); b = 255 }  // 水色 → 青
    }
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

private fun fmt(value: Float, digits: Int = 2): String =
    String.format(Locale.US, "%.${digits}f", value)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261223DepthTheme {
                val context = LocalContext.current
                val session = LocalSession.current
                val scope = rememberCoroutineScope()

                // --- 権限(深度推定には SCENE_UNDERSTANDING_FINE が必要) ---
                var hasPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(context, SCENE_UNDERSTANDING_FINE) ==
                                android.content.pm.PackageManager.PERMISSION_GRANTED
                    )
                }
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    Log.d(TAG, "Permission result: granted=$granted")
                    hasPermission = granted
                }
                LaunchedEffect(Unit) {
                    if (!hasPermission) permissionLauncher.launch(SCENE_UNDERSTANDING_FINE)
                }

                var settings by remember { mutableStateOf(DepthSettings()) }
                var depthConfigured by remember { mutableStateOf(false) }
                var frameUiState by remember { mutableStateOf(DepthFrameUiState()) }
                val visualizer = remember { DepthVisualizer() }

                fun showStatus(message: String) {
                    frameUiState = DepthFrameUiState(DepthReadout(status = message))
                }

                // Effect A: 深度推定を有効化する(既定では無効)。推定モードが変わったらやり直す。
                LaunchedEffect(session, hasPermission, settings.estimationMode) {
                    depthConfigured = false
                    if (session == null) {
                        showStatus("XR セッション待機中")
                        return@LaunchedEffect
                    }
                    if (!hasPermission) {
                        showStatus("SCENE_UNDERSTANDING_FINE 権限が必要です")
                        return@LaunchedEffect
                    }
                    try {
                        val config = Config.Builder(session.config)
                            .setDepthEstimation(settings.estimationMode)
                            .build()
                        if (session.configure(config) is SessionConfigureSuccess) {
                            depthConfigured = true
                            showStatus("深度推定を有効化しました (${settings.estimationMode})")
                        } else {
                            // 端末非対応や状態不整合などで設定に失敗した場合。
                            showStatus("セッション設定に失敗しました")
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "configure failed", e)
                        showStatus("設定エラー: ${e.message ?: e::class.simpleName}")
                    }
                }

                // Effect B: リアルタイムで depth.state を監視し、画像と数値を更新する。
                LaunchedEffect(session, depthConfigured, settings.isRealtime, settings.confidenceThreshold) {
                    if (session == null || !depthConfigured || !settings.isRealtime) {
                        return@LaunchedEffect
                    }
                    val depth = visualizer.resolveDepth(session).getOrElse { e ->
                        showStatus("Depth取得不可: ${e.message ?: e::class.simpleName}")
                        return@LaunchedEffect
                    }
                    try {
                        depth.state.collect { latest ->
                            val startedMs = SystemClock.elapsedRealtime()
                            // 画像の生成は重いので、メインスレッドの外で行う。
                            frameUiState = withContext(Dispatchers.Default) {
                                visualizer.render(latest, settings.confidenceThreshold)
                            }
                            val waitMs = MIN_RENDER_INTERVAL_MS - (SystemClock.elapsedRealtime() - startedMs)
                            if (waitMs > 0) delay(waitMs) // 約10Hzに間引く(StateFlow は最新値だけが届く)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "depth collect failed", e)
                        showStatus("Depth監視エラー: ${e.message ?: e::class.simpleName}")
                    }
                }

                // 「深度を取得」: いまの深度を1回だけ読む(リアルタイム OFF のときに使う)。
                val onReadDepth: () -> Unit = {
                    if (!hasPermission) {
                        permissionLauncher.launch(SCENE_UNDERSTANDING_FINE)
                    } else if (session != null && depthConfigured) {
                        scope.launch {
                            visualizer.resolveDepth(session)
                                .onSuccess { depth ->
                                    frameUiState = withContext(Dispatchers.Default) {
                                        visualizer.render(depth.state.value, settings.confidenceThreshold)
                                    }
                                }
                                .onFailure { e ->
                                    showStatus("Depth取得不可: ${e.message ?: e::class.simpleName}")
                                }
                        }
                    }
                }

                if (LocalSpatialCapabilities.current.isSpatialUiEnabled) {
                    Subspace {
                        MySpatialContent(
                            frameUiState = frameUiState,
                            settings = settings,
                            hasPermission = hasPermission,
                            onChangeSettings = { settings = it },
                            onReadDepth = onReadDepth,
                            onRequestPermission = { permissionLauncher.launch(SCENE_UNDERSTANDING_FINE) },
                            onRequestHomeSpace = { session?.scene?.requestHomeSpace() },
                        )
                    }
                } else {
                    My2DContent(
                        frameUiState = frameUiState,
                        settings = settings,
                        hasPermission = hasPermission,
                        onChangeSettings = { settings = it },
                        onReadDepth = onReadDepth,
                        onRequestPermission = { permissionLauncher.launch(SCENE_UNDERSTANDING_FINE) },
                        onRequestFullSpace = { session?.scene?.requestFullSpace() },
                    )
                }
            }
        }
    }
}

// 空間UI(Full Space / Subspace)で表示するメイン画面。
@Composable
fun MySpatialContent(
    frameUiState: DepthFrameUiState,
    settings: DepthSettings,
    hasPermission: Boolean,
    onChangeSettings: (DepthSettings) -> Unit,
    onReadDepth: () -> Unit,
    onRequestPermission: () -> Unit,
    onRequestHomeSpace: () -> Unit,
) {
    SpatialPanel(SubspaceModifier.width(1280.dp).subspaceHeight(800.dp).resizable().movable()) {
        Surface {
            MainContent(
                frameUiState = frameUiState,
                settings = settings,
                hasPermission = hasPermission,
                onChangeSettings = onChangeSettings,
                onReadDepth = onReadDepth,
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

// 通常の 2D 画面(Home Space やプレビュー)で表示する画面。
@Composable
fun My2DContent(
    frameUiState: DepthFrameUiState,
    settings: DepthSettings,
    hasPermission: Boolean = true,
    onChangeSettings: (DepthSettings) -> Unit,
    onReadDepth: () -> Unit,
    onRequestPermission: () -> Unit = {},
    onRequestFullSpace: () -> Unit,
) {
    Surface {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MainContent(
                frameUiState = frameUiState,
                settings = settings,
                hasPermission = hasPermission,
                onChangeSettings = onChangeSettings,
                onReadDepth = onReadDepth,
                onRequestPermission = onRequestPermission,
                modifier = Modifier
                    .weight(1f)
                    .padding(48.dp)
            )
            // Compose Preview では XR セッションが存在しないため、切替ボタンを出さない。
            if (LocalSession.current != null) {
                FullSpaceIconButton(
                    onClick = onRequestFullSpace,
                    modifier = Modifier.padding(32.dp)
                )
            }
        }
    }
}

// 深度情報の可視化と、操作を担う共通コンテンツ。
@Composable
fun MainContent(
    frameUiState: DepthFrameUiState,
    settings: DepthSettings,
    hasPermission: Boolean,
    onChangeSettings: (DepthSettings) -> Unit,
    onReadDepth: () -> Unit,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val readout = frameUiState.readout

    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
        Text(text = stringResource(R.string.hello_android_xr))
        Spacer(modifier = Modifier.height(12.dp))

        // --- 数値 ---
        Text(text = "状態: ${readout.status}")
        Text(text = "中央深度: ${readout.centerDepthMeters?.let { "${fmt(it)} m" } ?: "--"}")
        Text(text = "信頼度 (0-255): ${readout.centerConfidence ?: "--"}")
        Text(
            text = "深度範囲: ${readout.minMeters?.let { fmt(it) } ?: "--"} 〜 " +
                    "${readout.maxMeters?.let { fmt(it) } ?: "--"} m" +
                    "  /  有効画素: ${readout.validRatio?.let { "${fmt(it * 100f, 1)} %" } ?: "--"}" +
                    "  /  種類: ${readout.mapKind ?: "--"}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(modifier = Modifier.height(12.dp))

        // --- 操作 ---
        if (!hasPermission) {
            Button(onClick = onRequestPermission) { Text("深度の権限を許可する") }
            Spacer(modifier = Modifier.height(12.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onReadDepth) { Text(text = "深度を取得") }
            OutlinedButton(onClick = { onChangeSettings(settings.copy(isRealtime = !settings.isRealtime)) }) {
                Text(text = if (settings.isRealtime) "リアルタイム: ON" else "リアルタイム: OFF")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        ChipRow(label = "推定") {
            FilterChip(
                selected = settings.estimationMode == DepthEstimationMode.SMOOTH_ONLY,
                onClick = { onChangeSettings(settings.copy(estimationMode = DepthEstimationMode.SMOOTH_ONLY)) },
                label = { Text("SMOOTH") },
            )
            FilterChip(
                selected = settings.estimationMode == DepthEstimationMode.RAW_ONLY,
                onClick = { onChangeSettings(settings.copy(estimationMode = DepthEstimationMode.RAW_ONLY)) },
                label = { Text("RAW") },
            )
        }
        ChipRow(label = "表示") {
            DepthVisMode.entries.forEach { mode ->
                FilterChip(
                    selected = settings.visMode == mode,
                    onClick = { onChangeSettings(settings.copy(visMode = mode)) },
                    label = { Text(mode.label) },
                )
            }
        }
        ChipRow(label = "信頼度しきい値") {
            listOf(0, DEFAULT_CONFIDENCE_THRESHOLD, 64, 128, 192).forEach { threshold ->
                FilterChip(
                    selected = settings.confidenceThreshold == threshold,
                    onClick = { onChangeSettings(settings.copy(confidenceThreshold = threshold)) },
                    label = { Text("$threshold") },
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        // --- 可視化 ---
        val visuals = buildList {
            frameUiState.colormap?.let { add(DepthVisMode.COLORMAP to it) }
            frameUiState.grayscale?.let { add(DepthVisMode.GRAYSCALE to it) }
            frameUiState.confidence?.let { add(DepthVisMode.CONFIDENCE to it) }
        }.filter { settings.visMode == DepthVisMode.ALL || it.first == settings.visMode }

        if (visuals.isEmpty()) {
            Text("深度画像はまだありません", style = MaterialTheme.typography.bodyMedium)
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                visuals.forEach { (mode, bitmap) ->
                    DepthImagePanel(
                        title = mode.label,
                        bitmap = bitmap,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            DepthLegend()
        }
    }
}

@Composable
private fun ChipRow(label: String, content: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        Text("$label:", style = MaterialTheme.typography.bodyMedium)
        content()
    }
}

/** 深度画像1枚と、中央の十字。FilterQuality.None で、画素をぼかさずに見せる。 */
@Composable
private fun DepthImagePanel(title: String, bitmap: ImageBitmap, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = title, style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat())
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = "Depth $title",
                contentScale = ContentScale.FillBounds,
                filterQuality = FilterQuality.None,
                modifier = Modifier.fillMaxSize(),
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val arm = 12.dp.toPx()
                val stroke = 2.dp.toPx()
                drawLine(Color.White, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = stroke)
                drawLine(Color.White, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = stroke)
            }
        }
    }
}

/** カラーマップの凡例。近い(赤)〜遠い(青)と、対応する距離。 */
@Composable
private fun DepthLegend() {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .background(Brush.horizontalGradient(LEGEND_COLORS))
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("近い ${fmt(DEPTH_NEAR_METERS, 1)} m", style = MaterialTheme.typography.bodySmall)
            Text("遠い ${fmt(DEPTH_FAR_METERS, 1)} m", style = MaterialTheme.typography.bodySmall)
        }
        Text(
            text = "暗い灰色: データなし、またはしきい値未満の信頼度",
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

// Android Studio のライト/ダークテーマプレビュー用。実機動作には使われない。
@PreviewLightDark
@Composable
fun My2dContentPreview() {
    OnePlanetAndroidXRSample261223DepthTheme {
        My2DContent(
            frameUiState = DepthFrameUiState(
                readout = DepthReadout(
                    status = "Preview",
                    centerDepthMeters = 1.45f,
                    centerConfidence = 240,
                    minMeters = 0.6f,
                    maxMeters = 4.8f,
                    validRatio = 0.93f,
                    mapKind = "SMOOTH",
                )
            ),
            settings = DepthSettings(),
            onChangeSettings = {},
            onReadDepth = {},
            onRequestFullSpace = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261223DepthTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261223DepthTheme {
        HomeSpaceIconButton(onClick = {})
    }
}