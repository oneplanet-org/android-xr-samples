
package com.example.oneplanetandroidxrsample261216videoplayer

import android.content.Context
import android.media.MediaCodecList
import android.os.Bundle
import android.util.Log
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.RawResourceDataSource
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.xr.compose.platform.LocalSession
import androidx.xr.compose.platform.LocalSpatialCapabilities
import androidx.xr.compose.spatial.Orbiter
import androidx.xr.compose.spatial.OrbiterAnchorPoint
import androidx.xr.compose.spatial.Subspace
import androidx.xr.compose.subspace.SpatialColumn
import androidx.xr.compose.subspace.SpatialExternalSurface
import androidx.xr.compose.subspace.SpatialPanel
import androidx.xr.compose.subspace.StereoMode
import androidx.xr.compose.subspace.layout.SpatialRoundedCornerShape
import androidx.xr.compose.subspace.layout.SubspaceModifier
import androidx.xr.compose.subspace.layout.height
import androidx.xr.compose.subspace.layout.movable
import androidx.xr.compose.subspace.layout.resizable
import androidx.xr.compose.subspace.layout.width
import androidx.xr.compose.unit.DpVolumeOffset
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261216videoplayer.ui.theme.OnePlanetAndroidXRSample261216VideoPlayerTheme
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.min

private const val TAG = "SpatialVideoPlayer"
private const val DIAG_TAG = "MVHEVC_CHECK"

private const val POSITION_UPDATE_INTERVAL_MS = 250L

private const val DEFAULT_ASPECT_RATIO = 16f / 9f

/**
 * 通常動画・空間ビデオの動画パネル幅。
 */
private val VIDEO_PANEL_WIDTH = 1280.dp

/**
 * 動画パネルの最大高さ。
 * 縦横比を維持したまま、この高さに収まるように調整する。
 */
private val VIDEO_PANEL_MAX_HEIGHT = 720.dp

/**
 * フレーム内の映像の並び方。
 */
enum class FrameLayout {
    /**
     * 1フレームに1つの映像。
     */
    SINGLE,

    /**
     * 1フレームの左半分と右半分に映像を配置。
     */
    SIDE_BY_SIDE,
}

/**
 * 再生できる動画の種類。
 *
 * NORMAL:
 * res/raw/normal_video.mp4
 *
 * STEREOSCOPIC:
 * res/raw/stereo_video.mp4
 *
 * SPATIAL:
 * res/raw/spatial_video.mov
 */
enum class VideoSource(
    @RawRes val rawRes: Int,
    @StringRes val labelRes: Int,
    val stereoMode: StereoMode,
    val frameLayout: FrameLayout,
) {
    NORMAL(
        rawRes = R.raw.normal_video,
        labelRes = R.string.video_normal,
        stereoMode = StereoMode.Mono,
        frameLayout = FrameLayout.SINGLE,
    ),

    STEREOSCOPIC(
        rawRes = R.raw.stereo_video,
        labelRes = R.string.video_stereoscopic,
        stereoMode = StereoMode.SideBySide,
        frameLayout = FrameLayout.SIDE_BY_SIDE,
    ),

    SPATIAL(
        rawRes = R.raw.spatial_video,
        labelRes = R.string.video_spatial,
        stereoMode = StereoMode.MultiviewLeftPrimary,
        frameLayout = FrameLayout.SINGLE,
    );

    /**
     * 片目あたりの縦横比。
     */
    fun eyeAspectRatio(size: VideoSize): Float {
        if (size.width <= 0 || size.height <= 0) {
            return DEFAULT_ASPECT_RATIO
        }

        val width = size.width * size.pixelWidthHeightRatio
        val height = size.height.toFloat()

        return when (frameLayout) {
            FrameLayout.SIDE_BY_SIDE -> (width / 2f) / height
            FrameLayout.SINGLE -> width / height
        }
    }
}

/**
 * ExoPlayerと再生状態を管理するクラス。
 */
@OptIn(UnstableApi::class)
class VideoPlayerController(context: Context) {

    val player: ExoPlayer =
        ExoPlayer.Builder(context.applicationContext).build().apply {

            addAnalyticsListener(
                object : AnalyticsListener {

                    override fun onVideoDecoderInitialized(
                        eventTime: AnalyticsListener.EventTime,
                        decoderName: String,
                        initializationDurationMs: Long,
                    ) {
                        Log.i(
                            DIAG_TAG,
                            "Selected decoder=$decoderName"
                        )
                    }

                    override fun onVideoInputFormatChanged(
                        eventTime: AnalyticsListener.EventTime,
                        format: Format,
                        decoderReuseEvaluation: DecoderReuseEvaluation?,
                    ) {
                        Log.i(
                            DIAG_TAG,
                            "Input format: mime=${format.sampleMimeType}, " +
                                    "codecs=${format.codecs}, " +
                                    "size=${format.width}x${format.height}"
                        )
                    }
                }
            )

            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )

            repeatMode = Player.REPEAT_MODE_OFF
        }

    var isPlaying by mutableStateOf(false)
        private set

    var positionMs by mutableLongStateOf(0L)
        private set

    var durationMs by mutableLongStateOf(0L)
        private set

    var currentVolume by mutableFloatStateOf(1f)
        private set

    var muteEnabled by mutableStateOf(false)
        private set

    var videoSize by mutableStateOf(VideoSize.UNKNOWN)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    private var currentSurface: Surface? = null
    private var released = false

    private val listener = object : Player.Listener {

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            this@VideoPlayerController.isPlaying = isPlaying
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (
                playbackState == Player.STATE_READY ||
                playbackState == Player.STATE_ENDED
            ) {
                durationMs = player.duration.coerceAtLeast(0L)
            }

            syncPosition()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            this@VideoPlayerController.videoSize = videoSize
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "Playback error: ${error.errorCodeName}", error)
            errorMessage = "${error.errorCodeName}: ${error.message}"
        }
    }

    init {
        player.addListener(listener)
    }

    /**
     * Surfaceを出力先に設定してから動画を読み込む。
     */
    fun startPlayback(
        surface: Surface,
        @RawRes rawRes: Int,
    ) {
        if (released) return

        errorMessage = null
        videoSize = VideoSize.UNKNOWN
        positionMs = 0L
        durationMs = 0L

        currentSurface = surface

        player.setVideoSurface(surface)
        player.setMediaItem(
            MediaItem.fromUri(
                RawResourceDataSource.buildRawResourceUri(rawRes)
            )
        )
        player.prepare()
        player.play()
    }

    /**
     * 現在の出力先である場合だけ再生を停止する。
     */
    fun stopPlayback(surface: Surface) {
        if (released || currentSurface !== surface) return

        currentSurface = null

        player.stop()
        player.clearMediaItems()
        player.clearVideoSurface(surface)
    }

    fun togglePlayPause() {
        when {
            player.isPlaying -> player.pause()

            player.playbackState == Player.STATE_ENDED -> {
                player.seekTo(0L)
                player.play()
            }

            else -> player.play()
        }
    }

    fun pause() {
        if (!released) {
            player.pause()
        }
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceIn(
            0L,
            durationMs.coerceAtLeast(0L)
        )

        player.seekTo(target)
        this.positionMs = target
    }

    fun setVolume(value: Float) {
        currentVolume = value.coerceIn(0f, 1f)

        if (currentVolume > 0f) {
            muteEnabled = false
        }

        applyVolume()
    }

    fun setMuted(muted: Boolean) {
        muteEnabled = muted
        applyVolume()
    }

    private fun applyVolume() {
        player.volume = if (muteEnabled) 0f else currentVolume
    }

    fun syncPosition() {
        if (!released) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
        }
    }

    fun release() {
        if (released) return

        released = true
        player.removeListener(listener)
        player.release()
    }
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        logVideoDecoders()

        setContent {
            OnePlanetAndroidXRSample261216VideoPlayerTheme {

                val session = LocalSession.current

                if (LocalSpatialCapabilities.current.isSpatialUiEnabled) {
                    Subspace {
                        MySpatialContent {
                            session?.scene?.requestHomeSpace()
                        }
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

/**
 * 端末が公開しているHEVC / MV-HEVCデコーダーをログに出す。
 */
private fun logVideoDecoders() {
    MediaCodecList(MediaCodecList.ALL_CODECS)
        .codecInfos
        .filterNot { it.isEncoder }
        .forEach { codec ->

            codec.supportedTypes
                .filter {
                    it.equals("video/mv-hevc", ignoreCase = true) ||
                            it.equals("video/hevc", ignoreCase = true)
                }
                .forEach { type ->
                    Log.i(
                        DIAG_TAG,
                        "Decoder=${codec.name}, MIME=$type"
                    )
                }
        }
}

/**
 * Full Space側。
 * 動画と操作パネルを縦に配置する。
 */
@Composable
fun MySpatialContent(onRequestHomeSpace: () -> Unit) {

    val context = LocalContext.current

    val controller = remember {
        VideoPlayerController(context)
    }

    var selected by rememberSaveable {
        mutableStateOf(VideoSource.NORMAL)
    }

    DisposableEffect(controller) {
        onDispose {
            controller.release()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, controller) {

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                controller.pause()
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(controller.isPlaying) {

        controller.syncPosition()

        while (controller.isPlaying) {
            delay(POSITION_UPDATE_INTERVAL_MS)
            controller.syncPosition()
        }
    }

    // 動画の縦横比
    val aspectRatio = selected.eyeAspectRatio(controller.videoSize)

    // 動画の幅を1280dp、高さを720dp以内に収める。
    // 縦横比は維持する。
    val videoWidth = minOf(
        VIDEO_PANEL_WIDTH,
        VIDEO_PANEL_MAX_HEIGHT * aspectRatio,
    )

    val videoHeight = videoWidth / aspectRatio

    SpatialColumn {

        // 動画の種類ごとにSurfaceを作り直す。
        key(selected) {

            val source = selected

            val createdSurface = remember {
                arrayOfNulls<Surface>(1)
            }

            SpatialExternalSurface(
                modifier = SubspaceModifier
                    .width(videoWidth)
                    .height(videoHeight),
                stereoMode = source.stereoMode,
            ) {

                onSurfaceCreated { surface ->

                    createdSurface[0] = surface

                    controller.startPlayback(
                        surface,
                        source.rawRes
                    )
                }

                onSurfaceDestroyed {

                    createdSurface[0]?.let {
                        controller.stopPlayback(it)
                    }

                    createdSurface[0] = null
                }
            }
        }

        // 操作パネル
        SpatialPanel(
            SubspaceModifier
                .width(VIDEO_PANEL_WIDTH)
                .height(380.dp)
                .resizable()
                .movable()
        ) {

            Surface {

                PlayerControls(
                    controller = controller,
                    selected = selected,
                    onSelect = {
                        selected = it
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                )
            }

            Orbiter(
                anchorPoint = OrbiterAnchorPoint.TopEnd,
                offset = DpVolumeOffset(y = 20.dp),
                shape = SpatialRoundedCornerShape(
                    CornerSize(28.dp)
                ),
            ) {

                HomeSpaceIconButton(
                    onClick = onRequestHomeSpace,
                    modifier = Modifier.size(56.dp),
                )
            }
        }
    }
}

/**
 * 動画の切り替えと再生操作。
 */
@Composable
private fun PlayerControls(
    controller: VideoPlayerController,
    selected: VideoSource,
    onSelect: (VideoSource) -> Unit,
    modifier: Modifier = Modifier,
) {

    var isSeeking by remember {
        mutableStateOf(false)
    }

    var seekFraction by remember {
        mutableFloatStateOf(0f)
    }

    val duration = controller.durationMs

    val playbackFraction =
        if (duration > 0L) {
            controller.positionMs.toFloat() / duration
        } else {
            0f
        }

    val shownFraction = (
            if (isSeeking) seekFraction else playbackFraction
            ).coerceIn(0f, 1f)

    val shownPositionMs =
        if (isSeeking) {
            (seekFraction * duration).toLong()
        } else {
            controller.positionMs
        }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {

        // 動画の切り替え
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            VideoSource.entries.forEach { source ->

                FilterChip(
                    selected = source == selected,
                    onClick = {
                        onSelect(source)
                    },
                    label = {
                        Text(stringResource(source.labelRes))
                    },
                )
            }
        }

        controller.errorMessage?.let { message ->

            Text(
                text = stringResource(
                    R.string.playback_error,
                    message
                ),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        // シークバー
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {

            Text(
                formatTime(shownPositionMs),
                style = MaterialTheme.typography.bodyLarge
            )

            Slider(
                value = shownFraction,
                onValueChange = {
                    isSeeking = true
                    seekFraction = it
                },
                onValueChangeFinished = {
                    controller.seekTo(
                        (seekFraction * duration).toLong()
                    )
                    isSeeking = false
                },
                enabled = duration > 0L,
                modifier = Modifier.weight(1f),
            )

            Text(
                formatTime(duration),
                style = MaterialTheme.typography.bodyLarge
            )
        }

        // 再生・一時停止、ミュート、音量
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {

            Button(
                onClick = {
                    controller.togglePlayPause()
                }
            ) {
                Text(
                    stringResource(
                        if (controller.isPlaying) {
                            R.string.pause
                        } else {
                            R.string.play
                        }
                    )
                )
            }

            OutlinedButton(
                onClick = {
                    controller.setMuted(!controller.muteEnabled)
                }
            ) {
                Text(
                    stringResource(
                        if (controller.muteEnabled) {
                            R.string.unmute
                        } else {
                            R.string.mute
                        }
                    )
                )
            }

            Text(
                stringResource(R.string.volume),
                style = MaterialTheme.typography.bodyLarge
            )

            Slider(
                value = if (controller.muteEnabled) {
                    0f
                } else {
                    controller.currentVolume
                },
                onValueChange = {
                    controller.setVolume(it)
                },
                valueRange = 0f..1f,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * ミリ秒を「分:秒」に変換する。
 */
private fun formatTime(millis: Long): String {

    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)

    return String.format(
        Locale.ROOT,
        "%d:%02d",
        totalSeconds / 60,
        totalSeconds % 60
    )
}

/**
 * Home Space側の2D UI。
 */
@Composable
fun My2DContent(onRequestFullSpace: () -> Unit) {

    Surface {

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {

            MainContent(
                modifier = Modifier.padding(48.dp)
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
fun MainContent(modifier: Modifier = Modifier) {

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Text(
            text = stringResource(R.string.video_player_title),
            style = MaterialTheme.typography.headlineMedium,
        )

        if (LocalSession.current != null) {

            Text(
                text = stringResource(R.string.switch_to_full_space_guide),
                style = MaterialTheme.typography.bodyLarge,
            )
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
        modifier = modifier
    ) {

        Icon(
            painter = painterResource(
                id = R.drawable.ic_full_space_switch
            ),
            contentDescription = stringResource(
                R.string.switch_to_full_space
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
        modifier = modifier
    ) {

        Icon(
            painter = painterResource(
                id = R.drawable.ic_home_space_switch
            ),
            contentDescription = stringResource(
                R.string.switch_to_home_space
            ),
        )
    }
}

@PreviewLightDark
@Composable
fun My2dContentPreview() {

    OnePlanetAndroidXRSample261216VideoPlayerTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {

    OnePlanetAndroidXRSample261216VideoPlayerTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {

    OnePlanetAndroidXRSample261216VideoPlayerTheme {
        HomeSpaceIconButton(onClick = {})
    }
}
