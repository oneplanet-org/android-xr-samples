package com.example.oneplanetandroidxrsample261224localllmlitertlmgemma3

import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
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
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261224localllmlitertlmgemma3.ui.theme.OnePlanetAndroidXRSample261224LocalLLMLiteRTLMGemma3Theme
import com.google.ai.edge.litertlm.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File


class MainActivity : ComponentActivity() {

    private var engine: Engine? = null

    // 同じConversationを保持して会話を継続する
    private var conversation by mutableStateOf<Conversation?>(null)

    private var question by mutableStateOf("iPhoneとは何ですか？")

    // チャット履歴の画面表示
    private var chatHistory by mutableStateOf("")

    private var status by mutableStateOf("")
    private var busy by mutableStateOf(false)

    @Volatile
    private var stopRequested = false


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261224LocalLLMLiteRTLMGemma3Theme {

                val session = LocalSession.current

                if (LocalSpatialCapabilities.current.isSpatialUiEnabled) {

                    Subspace {

                        SpatialPanel(
                            SubspaceModifier
                                .width(1280.dp)
                                .height(800.dp)
                                .resizable()
                                .movable()
                        ) {

                            Surface(
                                modifier = Modifier.fillMaxSize()
                            ) {

                                MainContent(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp)
                                )
                            }

                            Orbiter(
                                anchorPoint = OrbiterAnchorPoint.TopEnd,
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

                } else {

                    My2DContent(
                        onRequestFullSpace = {
                            session?.scene?.requestFullSpace()
                        }
                    )
                }
            }
        }
    }


    @Composable
    private fun MainContent(
        modifier: Modifier = Modifier
    ) {

        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            AppCard(
                modifier = Modifier.weight(0.42f)
            ) {
                InputArea()
            }

            AppCard(
                modifier = Modifier.weight(0.58f)
            ) {
                ChatArea()
            }
        }
    }


    @Composable
    private fun My2DContent(
        onRequestFullSpace: () -> Unit
    ) {

        Surface(
            modifier = Modifier.fillMaxSize()
        ) {

            Column(
                modifier = Modifier.fillMaxSize()
            ) {

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {

                    if (LocalSession.current != null) {

                        FullSpaceIconButton(
                            onClick = onRequestFullSpace,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                MainContent(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                )
            }
        }
    }


    @Composable
    private fun AppCard(
        modifier: Modifier = Modifier,
        content: @Composable ColumnScope.() -> Unit
    ) {

        Surface(
            modifier = modifier
                .fillMaxSize()
                .padding(8.dp),
            shape = RoundedCornerShape(32.dp)
        ) {

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }


    @Composable
    private fun InputArea() {

        Text(
            text = "端末内AIチャット",
            style = MaterialTheme.typography.headlineSmall
        )

        OutlinedTextField(
            value = question,
            onValueChange = {
                question = it
            },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
            maxLines = 6,
            enabled = !busy,
            placeholder = {
                Text("質問を入力してください")
            }
        )

        Button(
            onClick = {
                val text = question.trim()

                if (text.isNotEmpty()) {
                    send(text)
                }
            },
            enabled = !busy && question.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("送信")
        }

        OutlinedButton(
            onClick = {
                stopGeneration()
            },
            enabled = busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("停止")
        }

        OutlinedButton(
            onClick = {
                startNewChat()
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("新しいチャット")
        }
    }


    @Composable
    private fun ChatArea() {

        Text(
            text = "会話",
            style = MaterialTheme.typography.headlineSmall
        )

        Text(
            text = status,
            style = MaterialTheme.typography.labelLarge
        )

        HorizontalDivider()

        Text(
            text = chatHistory.ifEmpty {
                "質問を入力して送信してください。"
            },
            style = MaterialTheme.typography.bodyLarge
        )
    }


    // 質問ごとに回答言語を明示する
    private fun buildQuestionPrompt(text: String): String {

        return """
次の質問に、日本語、英語、中国語（簡体字）の3つの言語で順番に回答してください。
日本語だけで終わらず、必ず3つすべて書いてください。
各言語は2〜3文で短く、わからないことは「わからない」と答えてください。

次の形式で書いてください。

【日本語】
（日本語の回答）

【English】
(Answer in English)

【中文】
（用简体中文回答）

質問：$text
        """.trimIndent()
    }


    private fun send(text: String) {

        if (busy) return

        busy = true
        stopRequested = false

        val airplane =
            Settings.Global.getInt(
                contentResolver,
                Settings.Global.AIRPLANE_MODE_ON,
                0
            ) == 1

        val mode =
            if (airplane) {
                "機内モード ON"
            } else {
                "機内モード OFF"
            }

        status = "$mode ／ 実行中"

        chatHistory += "\n\nあなた：\n$text\n\nAI：\n"
        question = ""

        // 今回の回答より前の履歴を固定する
        val historyBeforeResponse = chatHistory

        lifecycleScope.launch {

            val start = System.currentTimeMillis()
            var finishReason: String? = null

            try {

                val model = File(
                    getExternalFilesDir(null),
                    "model.litertlm"
                )

                if (!model.exists()) {
                    error("モデルファイルがありません: ${model.absolutePath}")
                }

                val current = engine ?: run {

                    status = "$mode ／ モデル読み込み中"

                    withContext(Dispatchers.IO) {

                        Engine(
                            EngineConfig(
                                modelPath = model.absolutePath,
                                backend = Backend.CPU(),
                                cacheDir = cacheDir.path
                            )
                        ).also {
                            it.initialize()
                        }
                    }.also {
                        engine = it
                    }
                }

                // 初回だけConversationを生成する
                val c = conversation ?: current
                    .createConversation()
                    .also {
                        conversation = it
                    }

                val result = StringBuilder()

                val repetitionConfig =
                    RepetitionPenaltyConfig(
                        repetitionPenalty = 1.1f,
                        windowSize = 64
                    )

                val noRepeatConfig =
                    NoRepeatNgramConfig(
                        noRepeatNgramSize = 5,
                        windowSize = 128
                    )

                c.sendMessageAsync(
                    buildQuestionPrompt(text),
                    repetitionPenaltyConfig = repetitionConfig,
                    noRepeatNgramConfig = noRepeatConfig,
                    maxOutputToken = 1024
                ).collect { message ->

                    if (stopRequested) {
                        return@collect
                    }

                    val chunk = message.toString()

                    if (chunk.isNotEmpty()) {

                        result.append(chunk)

                        // 固定した履歴に、生成済み回答を追加して表示する
                        chatHistory =
                            historyBeforeResponse +
                                    result.toString().replace("\\n", "\n")
                    }

                    if (message.finishReason != null) {
                        finishReason = message.finishReason
                    }
                }

                if (stopRequested) {
                    chatHistory += "\n\n（停止しました）"
                }

            } catch (e: CancellationException) {

                chatHistory += "\n\n（停止しました）"
                throw e

            } catch (e: Exception) {

                chatHistory += "\n\nエラー: ${e.message}"

            } finally {

                val elapsed =
                    (System.currentTimeMillis() - start) / 1000.0

                val reason =
                    finishReason?.let {
                        " ／ 終了理由: $it"
                    } ?: ""

                val stopped =
                    if (stopRequested) {
                        " ／ 停止"
                    } else {
                        ""
                    }

                status =
                    "$mode ／ ${elapsed}秒$reason$stopped"

                busy = false
            }
        }
    }


    private fun stopGeneration() {

        stopRequested = true
        status = "停止要求中"
        conversation?.cancelProcess()
    }


    private fun startNewChat() {

        conversation?.cancelProcess()
        conversation?.close()
        conversation = null

        chatHistory = ""
        question = ""
        status = "新しいチャット"
        stopRequested = false
    }


    override fun onDestroy() {

        conversation?.cancelProcess()
        conversation?.close()
        conversation = null
        engine?.close()
        super.onDestroy()
    }
}


// Full Space切り替えボタン
@Composable
fun FullSpaceIconButton(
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


// Home Space切り替えボタン
@Composable
fun HomeSpaceIconButton(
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