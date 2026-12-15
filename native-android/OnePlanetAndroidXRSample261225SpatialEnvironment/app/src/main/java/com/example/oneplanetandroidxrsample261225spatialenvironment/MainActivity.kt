package com.example.oneplanetandroidxrsample261225spatialenvironment

import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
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
import androidx.xr.runtime.Session
import androidx.xr.scenecore.GltfModel
import androidx.xr.scenecore.ImageBasedLightingAsset
import androidx.xr.scenecore.SpatialEnvironment
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261225spatialenvironment.ui.theme.OnePlanetAndroidXRSample261225SpatialEnvironmentTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.nio.file.Paths
import java.util.function.Consumer
import kotlin.math.roundToInt

private const val TAG = "SpatialEnvironment"

// assets フォルダ直下に置くファイル名。ファイルが無いと、画面に読み込みエラーが出る。
private const val ENV_GLB_ASSET = "environment/green_hills_ktx2_mipmap.glb"
private const val ENV_IBL_ZIP_ASSET = "environment/green_hills_ibl.zip"

/** 非同期の読み込みを、Result にして返す。CancellationException は、必ず投げ直す。 */
private suspend fun <T> loadResult(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

/**
 * 空間環境(背景)とパススルーの不透明度を、扱う。
 * SpatialEnvironment の設定は「希望」であり、即座には反映されない(公式)。
 * 実際の状態は、リスナーで受け取った値を、画面に出す。
 */
class SpatialEnvironmentController(context: Context, private val session: Session) {
    private val env: SpatialEnvironment = session.scene.spatialEnvironment
    private val mainExecutor = ContextCompat.getMainExecutor(context)

    var geometry by mutableStateOf<GltfModel?>(null)
        private set
    var lighting by mutableStateOf<ImageBasedLightingAsset?>(null)
        private set
    var loadFinished by mutableStateOf(false)
        private set
    var geometryError by mutableStateOf<String?>(null)
        private set
    var lightingError by mutableStateOf<String?>(null)
        private set

    /** アプリが「背景を表示」を希望しているか。 */
    var environmentRequested by mutableStateOf(false)
        private set

    /** 希望した環境が、実際に有効か(リスナーで更新)。 */
    var environmentActive by mutableStateOf(false)
        private set

    /** アプリの不透明度の希望。null は、希望なし(システムが管理)。 */
    var preferredOpacity by mutableStateOf<Float?>(null)
        private set

    /** ユーザーに実際に見えている不透明度(リスナーで更新)。 */
    var currentOpacity by mutableFloatStateOf(0f)
        private set

    private val environmentListener = Consumer<Boolean> { active -> environmentActive = active }
    private val opacityListener = Consumer<Float> { opacity -> currentOpacity = opacity }

    init {
        environmentActive = env.isPreferredSpatialEnvironmentActive
        currentOpacity = env.currentPassthroughOpacity
        env.addSpatialEnvironmentChangedListener(mainExecutor, environmentListener)
        env.addPassthroughOpacityChangedListener(mainExecutor, opacityListener)
    }

    /** 背景用の GLB と、ライティング用の ZIP を、並列に読み込む。 */
    suspend fun loadAssets() {
        val (glbResult, iblResult) = coroutineScope {
            val glb = async { loadResult { GltfModel.create(session, Paths.get(ENV_GLB_ASSET)) } }
            val ibl = async {
                loadResult { ImageBasedLightingAsset.createFromZip(session, Paths.get(ENV_IBL_ZIP_ASSET)) }
            }
            glb.await() to ibl.await()
        }
        geometry = glbResult.getOrNull()
        lighting = iblResult.getOrNull()
        geometryError = glbResult.exceptionOrNull()?.let { "${it.javaClass.simpleName}: ${it.message}" }
        lightingError = iblResult.exceptionOrNull()?.let { "${it.javaClass.simpleName}: ${it.message}" }
        geometryError?.let { Log.e(TAG, "GLB error: $it") }
        lightingError?.let { Log.e(TAG, "IBL error: $it") }
        loadFinished = true
    }

    /** 背景(環境)を表示する希望を出す。反映は、Full Space で、システムが許可したとき。 */
    fun showEnvironment() {
        if (geometry == null && lighting == null) return
        env.preferredSpatialEnvironment = SpatialEnvironment.SpatialEnvironmentPreference(
            imageBasedLightingAsset = lighting,
            geometry = geometry,
        )
        environmentRequested = true
    }

    fun hideEnvironment() {
        env.preferredSpatialEnvironment = null
        environmentRequested = false
    }

    /** パススルーの不透明度の希望を出す。0.0(なし)〜1.0(完全にパススルー)。 */
    fun setOpacity(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        preferredOpacity = clamped
        env.preferredPassthroughOpacity = clamped
    }

    /** 不透明度の希望を解除して、システムの管理に戻す。 */
    fun clearOpacityPreference() {
        preferredOpacity = null
        env.preferredPassthroughOpacity = SpatialEnvironment.NO_PASSTHROUGH_OPACITY_PREFERENCE
    }

    /** 終了時の後始末。希望を解除し、リスナーを外す。 */
    fun release() {
        env.removeSpatialEnvironmentChangedListener(environmentListener)
        env.removePassthroughOpacityChangedListener(opacityListener)
        env.preferredSpatialEnvironment = null
        env.preferredPassthroughOpacity = SpatialEnvironment.NO_PASSTHROUGH_OPACITY_PREFERENCE
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261225SpatialEnvironmentTheme {
                val context = LocalContext.current
                val session = LocalSession.current

                // Controller は Session ごとに1つ。Home Space と Full Space を行き来しても、作り直さない。
                val controller = remember(session) {
                    session?.let { SpatialEnvironmentController(context, it) }
                }
                DisposableEffect(controller) {
                    onDispose { controller?.release() }
                }
                LaunchedEffect(controller) {
                    controller?.loadAssets()
                }

                if (LocalSpatialCapabilities.current.isSpatialUiEnabled) {
                    Subspace {
                        MySpatialContent(
                            controller = controller,
                            onRequestHomeSpace = { session?.scene?.requestHomeSpace() },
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

@Composable
fun MySpatialContent(
    controller: SpatialEnvironmentController?,
    onRequestHomeSpace: () -> Unit,
) {
    SpatialPanel(SubspaceModifier.width(1280.dp).subspaceHeight(800.dp).resizable().movable()) {
        Surface {
            EnvironmentPanel(
                controller = controller,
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

/** 環境とパススルーの、状態の表示と操作。 */
@Composable
private fun EnvironmentPanel(
    controller: SpatialEnvironmentController?,
    modifier: Modifier = Modifier,
) {
    val capabilities = LocalSpatialCapabilities.current
    val canSetEnvironment = capabilities.isAppEnvironmentEnabled
    val canControlPassthrough = capabilities.isPassthroughControlEnabled

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        MainContent()

        if (controller == null) {
            Text(text = "XR セッション待機中", fontSize = 20.sp)
            return@Column
        }

        // --- 状態 ---
        Text(
            text = "アセット: " + when {
                !controller.loadFinished -> "読み込み中..."
                else -> "背景(GLB)=${if (controller.geometry != null) "OK" else "NG"}" +
                        " / ライティング(IBL)=${if (controller.lighting != null) "OK" else "NG"}"
            },
            fontSize = 20.sp,
        )
        listOfNotNull(
            controller.geometryError?.let { "背景(GLB): $it" },
            controller.lightingError?.let { "ライティング(IBL): $it" },
        ).forEach { message ->
            Text(text = message, fontSize = 16.sp, color = MaterialTheme.colorScheme.error)
        }
        Text(
            text = "できること: 環境の設定=${if (canSetEnvironment) "可" else "不可"}" +
                    " / パススルーの制御=${if (canControlPassthrough) "可" else "不可"}",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = "背景: 希望=${if (controller.environmentRequested) "表示" else "なし"}" +
                    " / 実際に有効=${if (controller.environmentActive) "はい" else "いいえ"}",
            style = MaterialTheme.typography.bodyLarge,
        )

        // --- 背景の操作 ---
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(
                onClick = { controller.showEnvironment() },
                enabled = canSetEnvironment && controller.loadFinished &&
                        (controller.geometry != null || controller.lighting != null),
            ) {
                Text("背景を表示", fontSize = 20.sp)
            }
            OutlinedButton(
                onClick = { controller.hideEnvironment() },
                enabled = controller.environmentRequested,
            ) {
                Text("背景を非表示", fontSize = 20.sp)
            }
        }
        if (!canSetEnvironment) {
            Text(
                text = "背景は、Full Space で、システムが許可したときだけ設定できます。",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // --- パススルーの不透明度 ---
        Column(modifier = Modifier.fillMaxWidth(0.75f)) {
            val shown = controller.preferredOpacity ?: controller.currentOpacity
            Text(
                text = "パススルーの不透明度: ${(shown * 100).roundToInt()} %" +
                        "（希望=${controller.preferredOpacity?.let { "${(it * 100).roundToInt()} %" } ?: "なし"}" +
                        " / 実際=${(controller.currentOpacity * 100).roundToInt()} %）",
                fontSize = 22.sp,
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Slider(
                value = shown,
                onValueChange = { controller.setOpacity(it) },
                valueRange = 0f..1f,
                enabled = canControlPassthrough,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedButton(
                    onClick = { controller.clearOpacityPreference() },
                    enabled = controller.preferredOpacity != null,
                ) {
                    Text("システムの設定に戻す", fontSize = 18.sp)
                }
            }
            Text(
                text = "0% は背景だけ、100% はパススルーだけ。0〜1% と 99〜100% は、端に丸められます。" +
                        "中間の値(半透明)は、背景を表示しているときだけ有効です。",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
fun My2DContent(onRequestFullSpace: () -> Unit) {
    Surface {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.padding(48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MainContent()
                // Preview では、XR セッションが無いので、ボタンも説明も出さない。
                if (LocalSession.current != null) {
                    Text(
                        text = "空間環境は Full Space でのみ表示されます。右のボタンで Full Space に切り替えてください。",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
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
fun MainContent(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.hello_android_xr),
        fontSize = 36.sp,
        style = MaterialTheme.typography.headlineLarge,
        modifier = modifier,
    )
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
    OnePlanetAndroidXRSample261225SpatialEnvironmentTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261225SpatialEnvironmentTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261225SpatialEnvironmentTheme {
        HomeSpaceIconButton(onClick = {})
    }
}