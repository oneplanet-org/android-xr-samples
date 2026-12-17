package com.example.oneplanetandroidxrsample261218spatialaudio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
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
import androidx.xr.runtime.Session
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.Entity
import androidx.xr.scenecore.PointSourceParams
import androidx.xr.scenecore.SoundFieldAttributes
import androidx.xr.scenecore.SpatialCapability
import androidx.xr.scenecore.SpatialMediaPlayer
import androidx.xr.scenecore.SpatialSoundPool
import androidx.xr.scenecore.SpatializerConstants
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261218spatialaudio.ui.theme.OnePlanetAndroidXRSample261218SpatialAudioTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261218SpatialAudioTheme {
                val session = LocalSession.current

                // XR セッションがある場合のみコントローラを作成し、破棄時に解放する
                val audioController = remember(session) {
                    session?.let { SpatialAudioController(applicationContext, it) }
                }
                DisposableEffect(audioController) {
                    onDispose { audioController?.release() }
                }

                if (LocalSpatialCapabilities.current.isSpatialUiEnabled) {
                    Subspace {
                        MySpatialContent(audioController) {
                            session?.scene?.requestHomeSpace()
                        }
                    }
                } else {
                    My2DContent(audioController) {
                        session?.scene?.requestFullSpace()
                    }
                }
            }
        }
    }
}

/**
 * 空間オーディオの再生を管理するクラス。
 *
 * 必要なアセット (app/src/main/assets/sounds/):
 *  - pos.mp3                   : 位置指定オーディオ用 (モノラル or ステレオ)
 *  - aac_51.ogg                : 5.1 サラウンド用
 *  - ambix_16bit.wav           : 1次アンビソニックス (AmbiX, 4ch) 用
 */
class SpatialAudioController(
    private val context: Context,
    private val session: Session,
) {
    companion object {
        private const val TAG = "SpatialAudio"
        private const val LOW_PRIORITY = 0
        private const val INFINITE_LOOP = -1

        // 音源は原点から右方向 (+x) に置く。ボタン1回で STEP_M ずつ遠のく / 近づく
        private const val INITIAL_DISTANCE_M = 4f
        private const val MIN_DISTANCE_M = 0.5f
        private const val MAX_DISTANCE_M = 15f
        private const val STEP_M = 1f

        // 端末側の距離減衰が弱くて聞き取れないため、アプリ側でも音量を距離に反比例させる。
        // REF_DISTANCE_M 以内は最大音量、それより遠いと REF/距離 に下がる。
        private const val REF_DISTANCE_M = 2f
    }

    private val hasSpatialAudio: Boolean
        get() = session.scene.spatialCapabilities.contains(SpatialCapability.SPATIAL_AUDIO)

    // ---- 位置指定オーディオ (SoundPool) ----
    // 音源の位置を表す Entity。アプリ空間 (ActivitySpace) の子として配置する。
    // parent を指定しないとシーングラフに繋がらず、位置が反映されない可能性がある。
    private val soundSourceEntity: Entity =
        Entity.create(
            session = session,
            name = "positionalSoundSource",
            pose = Pose(Vector3(INITIAL_DISTANCE_M, 0f, 0f)),
            parent = session.scene.activitySpace,
        )

    private var soundPool: SoundPool? = null
    private var pointSoundId: Int = 0
    private var pointSoundLoaded = false
    private var pointStreamId: Int = 0

    // ---- サラウンド / アンビソニックス (MediaPlayer) ----
    private var mediaPlayer: MediaPlayer? = null

    init {
        if (hasSpatialAudio) preparePositionalSound()
    }

    /** SoundPool は事前にロードしておく (効果音向け) */
    private fun preparePositionalSound() {
        val pool = SoundPool.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    // 位置指定オーディオは USAGE_MEDIA / MUSIC / MOVIE / SPEECH 以外にする
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .build()
            )
            .build()

        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0 && sampleId == pointSoundId) pointSoundLoaded = true
            else Log.w(TAG, "SoundPool load failed: status=$status")
        }
        context.assets.openFd("sounds/pos.mp3").use { fd ->
            pointSoundId = pool.load(fd, LOW_PRIORITY)
        }
        soundPool = pool
    }

    /** 位置指定オーディオを Entity の位置から再生 */
    fun playPositional(volume: Float = gainFor(currentPos)) {
        if (!hasSpatialAudio) {
            Log.w(TAG, "Spatial audio is not supported")
            return
        }
        val pool = soundPool ?: return
        if (!pointSoundLoaded) {
            Log.w(TAG, "Sound is not loaded yet")
            return
        }

        stopPositional()
        pointStreamId = SpatialSoundPool.play(
            session = session,
            entity = soundSourceEntity,
            soundPool = pool,
            soundID = pointSoundId,
            params = PointSourceParams(),
            volume = volume,
            priority = LOW_PRIORITY,
            loop = INFINITE_LOOP,
            rate = 1f,
        )
    }

    // ---- 切り分けテスト用 ----
    private var orbitJob: Job? = null
    private var moveJob: Job? = null
    private var currentPos = Vector3(INITIAL_DISTANCE_M, 0f, 0f)

    /** 音源までの距離 (m)。UI 表示用。ボタンを押すたびに累積して変化する */
    var distanceM by mutableFloatStateOf(INITIAL_DISTANCE_M)
        private set

    private fun gainFor(pos: Vector3): Float {
        val d = kotlin.math.sqrt(pos.x * pos.x + pos.y * pos.y + pos.z * pos.z)
        return (REF_DISTANCE_M / d.coerceAtLeast(0.01f)).coerceIn(0.05f, 1f)
    }

    private fun applyGain() {
        if (pointStreamId == 0) return
        val g = gainFor(currentPos)
        soundPool?.setVolume(pointStreamId, g, g)
        Log.d(TAG, "setVolume stream=$pointStreamId gain=$g")
    }

    /** 音源を原点(アプリ空間)の周りで半径2mの円周上に周回させる。1周 = 約6.6秒 */
    fun playPositionalOrbit(scope: CoroutineScope) {
        // 周回は距離ゲインを使わず、常に音量 1.0 の新しいストリームで再生する
        playPositional(volume = 1f)
        Log.d(TAG, "orbit start: streamId=$pointStreamId")
        orbitJob?.cancel()
        orbitJob = scope.launch {
            var angle = 0.0
            while (isActive) {
                val x = (2.0 * sin(angle)).toFloat()
                val z = (-2.0 * cos(angle)).toFloat()
                currentPos = Vector3(x, 0f, z)
                soundSourceEntity.setPose(Pose(currentPos))
                angle += 0.05
                delay(33)
            }
        }
    }

    /** 押すたびに STEP_M ずつ遠のく (右方向へ) */
    fun moveFarther(scope: CoroutineScope) {
        distanceM = (distanceM + STEP_M).coerceAtMost(MAX_DISTANCE_M)
        slideTo(Vector3(distanceM, 0f, 0f), scope)
    }

    /** 押すたびに STEP_M ずつ近づく (左方向へ。頭の近く MIN_DISTANCE_M で止まる) */
    fun moveCloser(scope: CoroutineScope) {
        distanceM = (distanceM - STEP_M).coerceAtLeast(MIN_DISTANCE_M)
        slideTo(Vector3(distanceM, 0f, 0f), scope)
    }

    private fun slideTo(target: Vector3, scope: CoroutineScope, durationMs: Long = 1000) {
        orbitJob?.cancel()
        moveJob?.cancel()
        if (pointStreamId == 0) playPositional()   // 鳴っていなければ現在位置から再生開始
        val start = currentPos
        moveJob = scope.launch {
            val steps = (durationMs / 33).toInt().coerceAtLeast(1)
            for (i in 1..steps) {
                val f = i / steps.toFloat()
                currentPos = Vector3(
                    start.x + (target.x - start.x) * f,
                    start.y + (target.y - start.y) * f,
                    start.z + (target.z - start.z) * f,
                )
                soundSourceEntity.setPose(Pose(currentPos))
                applyGain()
                delay(33)
            }
        }
    }

    fun stopPositional() {
        orbitJob?.cancel()
        moveJob?.cancel()
        if (pointStreamId != 0) {
            soundPool?.stop(pointStreamId)
            pointStreamId = 0
        }
    }

    /** 5.1 サラウンド。センターチャンネルをメインパネルに配置 */
    fun playSurround() {
        if (!hasSpatialAudio) {
            Log.w(TAG, "Spatial audio is not supported")
            return
        }
        stopMedia()

        val player = MediaPlayer()
        context.assets.openFd("sounds/aac_51.ogg").use { fd ->
            player.setDataSource(fd)
        }
        SpatialMediaPlayer.setPointSourceParams(
            session,
            player,
            PointSourceParams(),
            entity = session.scene.mainPanelEntity,
        )
        player.setAudioAttributes(mediaAudioAttributes())
        player.isLooping = true
        player.prepare()
        player.start()
        mediaPlayer = player
    }

    /** 1次アンビソニックス (全周の音場。Entity 指定は不要) */
    fun playAmbisonic() {
        if (!hasSpatialAudio) {
            Log.w(TAG, "Spatial audio is not supported")
            return
        }
        stopMedia()

        val player = MediaPlayer()
        context.assets.openFd("sounds/ambix_16bit.wav").use { fd ->
            player.setDataSource(fd)
        }
        SpatialMediaPlayer.setSoundFieldAttributes(
            session,
            player,
            SoundFieldAttributes(SpatializerConstants.AmbisonicsOrder.FIRST_ORDER),
        )
        player.setAudioAttributes(mediaAudioAttributes())
        player.isLooping = true
        player.prepare()
        player.start()
        mediaPlayer = player
    }

    fun stopMedia() {
        mediaPlayer?.run {
            runCatching { stop() }
            release()
        }
        mediaPlayer = null
    }

    fun stopAll() {
        stopPositional()
        stopMedia()
    }

    fun release() {
        stopAll()
        soundPool?.release()
        soundPool = null
    }

    private fun mediaAudioAttributes() = AudioAttributes.Builder()
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .build()
}

@Composable
fun MySpatialContent(
    audioController: SpatialAudioController?,
    onRequestHomeSpace: () -> Unit,
) {
    SpatialPanel(SubspaceModifier.width(1280.dp).height(800.dp).resizable().movable()) {
        Surface {
            MainContent(
                audioController = audioController,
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
    audioController: SpatialAudioController?,
    onRequestFullSpace: () -> Unit,
) {
    Surface {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MainContent(audioController = audioController, modifier = Modifier.padding(48.dp))
            // Preview does not current support XR sessions.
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
    modifier: Modifier = Modifier,
    audioController: SpatialAudioController? = null,
) {
    val scope = rememberCoroutineScope()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(text = stringResource(R.string.hello_android_xr))

        if (audioController != null) {
            // 距離表示は一番上 (ボタン群の上)
            Text("音源までの距離: ${"%.1f".format(audioController.distanceM)} m")

            Button(onClick = { audioController.playPositional() }) {
                Text("位置指定によるオーディオを再生 (右)")
            }
            Button(onClick = { audioController.playPositionalOrbit(scope) }) {
                Text("【テスト】位置指定: 周回")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = { audioController.moveCloser(scope) }) {
                    Text("【テスト】近づく (-1m)")
                }
                Button(onClick = { audioController.moveFarther(scope) }) {
                    Text("【テスト】遠のく (+1m)")
                }
            }
            Button(onClick = { audioController.playSurround() }) {
                Text("5.1 サラウンドを再生 (パネル中心)")
            }
            Button(onClick = { audioController.playAmbisonic() }) {
                Text("アンビソニックスを再生 (全周)")
            }
            OutlinedButton(onClick = { audioController.stopAll() }) {
                Text("すべて停止")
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
    OnePlanetAndroidXRSample261218SpatialAudioTheme {
        My2DContent(audioController = null) {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261218SpatialAudioTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261218SpatialAudioTheme {
        HomeSpaceIconButton(onClick = {})
    }
}