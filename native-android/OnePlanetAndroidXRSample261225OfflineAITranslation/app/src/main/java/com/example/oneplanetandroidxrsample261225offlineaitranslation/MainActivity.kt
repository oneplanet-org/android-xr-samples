package com.example.oneplanetandroidxrsample261225offlineaitranslation

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.xr.compose.platform.LocalSession
import androidx.xr.compose.platform.LocalSpatialCapabilities
import androidx.xr.compose.spatial.Orbiter
import androidx.xr.compose.spatial.OrbiterAnchorPoint
import androidx.xr.compose.spatial.Subspace
import androidx.xr.compose.subspace.SpatialPanel
import androidx.xr.compose.subspace.SpatialRow
import androidx.xr.compose.subspace.layout.SpatialRoundedCornerShape
import androidx.xr.compose.subspace.layout.SubspaceModifier
import androidx.xr.compose.subspace.layout.height
import androidx.xr.compose.subspace.layout.movable
import androidx.xr.compose.subspace.layout.resizable
import androidx.xr.compose.subspace.layout.width
import androidx.xr.compose.unit.DpVolumeOffset
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261225offlineaitranslation.ui.theme.OnePlanetAndroidXRSample261225OfflineAITranslationTheme
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.delay

private const val TAG = "OfflineAITranslation"

class MainActivity : ComponentActivity() {

    private val recognizer =
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    private val translator = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.JAPANESE)
            .build()
    )

    private val imageCapture = ImageCapture.Builder()
        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
        .setResolutionSelector(
            ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY
                )
                .build()
        )
        .build()

    private var status by mutableStateOf("準備中")
    private var modelState by mutableStateOf("翻訳モデル: 確認中")
    private var english by mutableStateOf("")
    private var japanese by mutableStateOf("")
    private var photo by mutableStateOf<Bitmap?>(null)
    private var cameraReady by mutableStateOf(false)
    private var busy by mutableStateOf(false)

    private var netState by mutableStateOf("通信状態を確認中")
    private var offline by mutableStateOf(false)
    private var gemmaText by mutableStateOf("")

    private val gemmaThread = Executors.newSingleThreadExecutor()
    private var engine: Engine? = null
    private var gemmaBackend = ""

    private val permission =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                startCamera()
            } else {
                status = "カメラの権限がありません"
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261225OfflineAITranslationTheme {
                val session = LocalSession.current

                if (LocalSpatialCapabilities.current.isSpatialUiEnabled) {
                    Subspace {
                        SpatialRow {
                            // 翻訳結果パネル
                            SpatialPanel(
                                SubspaceModifier
                                    .width(720.dp)
                                    .height(800.dp)
                                    .resizable()
                                    .movable()
                            ) {
                                Screen(showButton = false)
                            }

                            // 撮影・ローカルLLM翻訳の操作パネル
                            SpatialPanel(
                                SubspaceModifier
                                    .width(320.dp)
                                    .height(240.dp)
                                    .movable()
                            ) {
                                Surface(Modifier.fillMaxSize()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(16.dp),
                                        verticalArrangement =
                                            Arrangement.Center,
                                        horizontalAlignment =
                                            Alignment.CenterHorizontally
                                    ) {
                                        CaptureButton()

                                        Spacer(Modifier.height(16.dp))

                                        GemmaButton()
                                    }
                                }

                                Orbiter(
                                    anchorPoint =
                                        OrbiterAnchorPoint.TopEnd,
                                    offset = DpVolumeOffset(y = 20.dp),
                                    shape = SpatialRoundedCornerShape(
                                        CornerSize(28.dp)
                                    )
                                ) {
                                    HomeSpaceIconButton(
                                        onClick = {
                                            session?.scene?.requestHomeSpace()
                                        },
                                        modifier = Modifier.size(56.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize()) {
                        Screen(showButton = true)

                        if (session != null) {
                            FullSpaceIconButton(
                                onClick = {
                                    session.scene.requestFullSpace()
                                },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(16.dp)
                            )
                        }
                    }
                }
            }
        }

        translator.downloadModelIfNeeded(
            DownloadConditions.Builder().build()
        )
            .addOnSuccessListener {
                modelState = "翻訳モデル: 端末内にあります"
            }
            .addOnFailureListener {
                fail("翻訳モデルの取得", it)
            }

        permission.launch(Manifest.permission.CAMERA)
    }

    @Composable
    private fun CaptureButton() {
        Button(
            onClick = ::capture,
            enabled = cameraReady && !busy
        ) {
            Text(
                if (busy) "処理中" else "撮影して翻訳"
            )
        }
    }

    @Composable
    private fun GemmaButton() {
        OutlinedButton(
            onClick = ::retranslate,
            enabled = english.isNotEmpty() && !busy
        ) {
            Text("ローカルLLMで訳し直す")
        }
    }

    @Composable
    private fun FullSpaceIconButton(
        onClick: () -> Unit,
        modifier: Modifier = Modifier
    ) {
        IconButton(
            onClick = onClick,
            modifier = modifier
        ) {
            Icon(
                painter = painterResource(
                    id = R.drawable.ic_full_space_switch
                ),
                contentDescription = stringResource(
                    R.string.switch_to_full_space
                )
            )
        }
    }

    @Composable
    private fun HomeSpaceIconButton(
        onClick: () -> Unit,
        modifier: Modifier = Modifier
    ) {
        FilledTonalIconButton(
            onClick = onClick,
            modifier = modifier
        ) {
            Icon(
                painter = painterResource(
                    id = R.drawable.ic_home_space_switch
                ),
                contentDescription = stringResource(
                    R.string.switch_to_home_space
                )
            )
        }
    }

    private fun updateNetState() {
        val airplane = Settings.Global.getInt(
            contentResolver,
            Settings.Global.AIRPLANE_MODE_ON,
            0
        ) == 1

        val cm = getSystemService(ConnectivityManager::class.java)

        val online = cm.getNetworkCapabilities(cm.activeNetwork)
            ?.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_VALIDATED
            ) == true

        offline = !online

        netState = when {
            !online && airplane ->
                "✈ オフライン（機内モード）"

            !online ->
                "オフライン（インターネット接続なし）"

            airplane ->
                "オンライン（機内モードですが接続あり）"

            else ->
                "オンライン"
        }
    }

    private fun loadEngine(model: File): Engine {
        fun create(backend: Backend): Engine {
            val e = Engine(
                EngineConfig(
                    modelPath = model.absolutePath,
                    backend = backend,
                    cacheDir = cacheDir.path
                )
            )

            try {
                e.initialize()
            } catch (t: Throwable) {
                e.close()
                throw t
            }

            return e
        }

        return try {
            create(Backend.GPU()).also {
                gemmaBackend = "GPU"
            }
        } catch (t: Throwable) {
            Log.w(
                TAG,
                "GPUで初期化できないためCPUを使用",
                t
            )

            create(Backend.CPU()).also {
                gemmaBackend = "CPU"
            }
        }
    }

    private fun retranslate() {
        val model = File(
            getExternalFilesDir(null),
            "model.litertlm"
        )

        if (!model.exists()) {
            status = "モデルがありません: ${model.absolutePath}"
            return
        }

        busy = true
        gemmaText = ""
        status = "ローカルLLMで翻訳中（初回は読み込みに時間がかかります）"

        val source = english

        gemmaThread.execute {
            try {
                val alreadyLoaded = engine != null
                val t0 = SystemClock.elapsedRealtime()

                val e = engine ?: loadEngine(model).also {
                    engine = it
                }

                val t1 = SystemClock.elapsedRealtime()

                val prompt =
                    "次の英語を自然な日本語に翻訳してください。" +
                            "行ごとに訳し、原文にない言葉や意味を足さないでください。" +
                            "作品名に定着した邦題があれば使ってください。" +
                            "訳文だけを出力してください。\n\n" +
                            source

                val config = ConversationConfig(
                    samplerConfig = SamplerConfig(
                        topK = 1,
                        topP = 1.0,
                        temperature = 0.1
                    )
                )

                val answer = e.createConversation(config).use {
                    it.sendMessage(prompt).toString()
                }

                val t2 = SystemClock.elapsedRealtime()

                val load = if (alreadyLoaded) {
                    "モデル読込済み"
                } else {
                    "初回読込 ${t1 - t0}ms"
                }

                runOnUiThread {
                    gemmaText = answer.trim()
                    status =
                        "ローカルLLM($gemmaBackend) $load / 翻訳 ${t2 - t1}ms"

                    Log.i(TAG, status)
                    busy = false
                }
            } catch (t: Throwable) {
                runOnUiThread {
                    fail("ローカルLLM翻訳", Exception(t))
                }
            }
        }
    }

    @Composable
    private fun Screen(showButton: Boolean) {
        LaunchedEffect(Unit) {
            while (true) {
                updateNetState()
                delay(1000)
            }
        }

        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                Surface(
                    color = if (offline) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Text(
                        text = netState,
                        modifier = Modifier.padding(12.dp),
                        fontSize = 18.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(end = 16.dp)
                    ) {
                        Text(
                            text = modelState,
                            fontSize = 18.sp
                        )

                        Text(
                            text = status,
                            fontSize = 18.sp
                        )
                    }

                    if (showButton) {
                        Column {
                            CaptureButton()

                            Spacer(Modifier.height(8.dp))

                            GemmaButton()
                        }
                    }
                }

                Column(
                    Modifier
                        .padding(top = 16.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    // 撮影画像
                    photo?.let {
                        Image(
                            bitmap = it.asImageBitmap(),
                            contentDescription = "撮影画像",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                        )

                        Spacer(Modifier.height(16.dp))
                    }

                    // ML Kitによる翻訳
                    ResultCard(
                        title = "ML Kit の日本語訳",
                        body = japanese,
                        color = MaterialTheme.colorScheme.primaryContainer
                    )

                    // ローカルLLMによる翻訳
                    ResultCard(
                        title = "ローカルLLM の日本語訳",
                        body = gemmaText,
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    )

                    // OCRで認識した原文
                    ResultCard(
                        title = "原文（英語）",
                        body = english,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        size = 18.sp
                    )
                }
            }
        }
    }

    @Composable
    private fun ResultCard(
        title: String,
        body: String,
        color: Color,
        size: TextUnit = 24.sp
    ) {
        if (body.isEmpty()) return

        Card(
            colors = CardDefaults.cardColors(
                containerColor = color
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    text = title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )

                HorizontalDivider(
                    Modifier.padding(vertical = 8.dp)
                )

                Text(
                    text = body,
                    fontSize = size,
                    lineHeight = size * 1.5f
                )
            }
        }
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)

        future.addListener({
            try {
                val selector = CameraSelector.Builder().build()

                future.get().bindToLifecycle(
                    this,
                    selector,
                    imageCapture
                )

                cameraReady = true
                status = "準備完了"
            } catch (e: Exception) {
                fail("カメラの起動", e)
            }
        }, mainExecutor)
    }

    private fun capture() {
        busy = true
        status = "撮影中"
        english = ""
        japanese = ""
        gemmaText = ""

        val start = SystemClock.elapsedRealtime()

        imageCapture.takePicture(
            mainExecutor,
            object : ImageCapture.OnImageCapturedCallback() {

                override fun onCaptureSuccess(image: ImageProxy) {
                    val degrees =
                        image.imageInfo.rotationDegrees.toFloat()

                    val raw = image.toBitmap()
                    image.close()

                    val matrix = Matrix().apply {
                        postRotate(degrees)
                    }

                    val bitmap = Bitmap.createBitmap(
                        raw,
                        0,
                        0,
                        raw.width,
                        raw.height,
                        matrix,
                        true
                    )

                    photo = bitmap
                    recognize(bitmap, start)
                }

                override fun onError(e: ImageCaptureException) {
                    fail("撮影", e)
                }
            }
        )
    }

    private fun recognize(bitmap: Bitmap, start: Long) {
        status = "文字を認識中"

        recognizer.process(
            InputImage.fromBitmap(bitmap, 0)
        )
            .addOnSuccessListener { result ->

                // 行末ハイフンをつなぎ、改行を空白にして、文ごとに分ける
                val blocks = result.textBlocks.flatMap { block ->
                    block.text
                        .replace(
                            Regex("(?<=[a-z])-\\n(?=[a-z])"),
                            ""
                        )
                        .replace('\n', ' ')
                        .split(Regex("(?<=[.!?])\\s+"))
                }.filter {
                    it.isNotBlank()
                }

                if (blocks.isEmpty()) {
                    status = "英語の文字が見つかりません"
                    busy = false
                    return@addOnSuccessListener
                }

                english = blocks.joinToString("\n")

                val ocrMs = SystemClock.elapsedRealtime() - start

                status = "翻訳中"

                Tasks.whenAllSuccess<String>(
                    blocks.map {
                        translator.translate(it)
                    }
                )
                    .addOnSuccessListener {
                        japanese = it.joinToString("\n")

                        val totalMs =
                            SystemClock.elapsedRealtime() - start

                        status =
                            "撮影〜認識 ${ocrMs}ms / " +
                                    "翻訳まで合計 ${totalMs}ms / " +
                                    "画像 ${bitmap.width}x${bitmap.height}"

                        Log.i(TAG, status)
                        busy = false
                    }
                    .addOnFailureListener {
                        fail("翻訳", it)
                    }
            }
            .addOnFailureListener {
                fail("文字認識", it)
            }
    }

    private fun fail(step: String, e: Exception) {
        Log.e(TAG, step, e)
        status = "${step}に失敗: ${e.message}"
        busy = false
    }

    override fun onDestroy() {
        recognizer.close()
        translator.close()

        gemmaThread.execute {
            engine?.close()
        }

        gemmaThread.shutdown()
        super.onDestroy()
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261225OfflineAITranslationTheme {
        FilledTonalIconButton(onClick = {}) {
            Icon(
                painter = painterResource(
                    id = R.drawable.ic_home_space_switch
                ),
                contentDescription = "Home Space"
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261225OfflineAITranslationTheme {
        IconButton(onClick = {}) {
            Icon(
                painter = painterResource(
                    id = R.drawable.ic_full_space_switch
                ),
                contentDescription = "Full Space"
            )
        }
    }
}