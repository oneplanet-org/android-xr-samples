package com.example.oneplanetandroidxrsample261221vr180vr360videoplayer

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.Surface as AndroidSurface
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
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.RawResourceDataSource
import androidx.media3.exoplayer.ExoPlayer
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
import androidx.xr.scenecore.SurfaceEntity
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261221vr180vr360videoplayer.ui.theme.OnePlanetAndroidXRSample261221Vr180Vr360VideoPlayerTheme
import kotlinx.coroutines.delay
import java.util.Locale

private const val TAG = "SphericalVideoPlayer"
private const val POSITION_UPDATE_INTERVAL_MS = 250L

/**
 * 球面スクリーンの投影種別。
 * - VR180: res/raw/vr180_sbs.mp4（180度・左右分割想定）
 * - VR360_MONO: res/raw/vr360_mono.webm（360度・モノラル正距円筒想定）
 * - VR360_SBS: res/raw/vr360_sbs.mp4（360度・左右分割正距円筒想定）
 */
enum class SphericalVideoSource(
    @RawRes val rawRes: Int,
    @StringRes val labelRes: Int,
    val is180: Boolean,
    val stereoMode: SurfaceEntity.StereoMode,
) {
    VR180(
        rawRes = R.raw.vr180_sbs,
        labelRes = R.string.video_vr180,
        is180 = true,
        stereoMode = SurfaceEntity.StereoMode.SIDE_BY_SIDE,
    ),
    VR360_MONO(
        rawRes = R.raw.vr360_mono,
        labelRes = R.string.video_vr360_mono,
        is180 = false,
        stereoMode = SurfaceEntity.StereoMode.MONO,
    ),
    VR360_SBS(
        rawRes = R.raw.vr360_sbs,
        labelRes = R.string.video_vr360_sbs,
        is180 = false,
        stereoMode = SurfaceEntity.StereoMode.SIDE_BY_SIDE,
    ),
}

@OptIn(UnstableApi::class)
class SphericalVideoController(context: Context) {

    val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build().apply {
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
    var errorMessage by mutableStateOf<String?>(null)
        private set

    private var boundSurface: AndroidSurface? = null
    private var released = false

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            this@SphericalVideoController.isPlaying = isPlaying
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
                durationMs = player.duration.coerceAtLeast(0L)
            }
            syncPosition()
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "Playback error: ${error.errorCodeName}", error)
            errorMessage = "${error.errorCodeName}: ${error.message}"
        }
    }

    init {
        player.addListener(listener)
    }

    fun startPlayback(surface: AndroidSurface, @RawRes rawRes: Int) {
        if (released) return

        errorMessage = null
        positionMs = 0L
        durationMs = 0L
        boundSurface = surface

        player.setVideoSurface(surface)
        player.setMediaItem(
            MediaItem.fromUri(RawResourceDataSource.buildRawResourceUri(rawRes))
        )
        player.prepare()
        player.play()
    }

    fun stopPlayback(surface: AndroidSurface) {
        if (released || boundSurface !== surface) return

        boundSurface = null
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
        if (!released) player.pause()
    }

    fun seekTo(targetMs: Long) {
        val clamped = targetMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
        player.seekTo(clamped)
        positionMs = clamped
    }

    fun setVolume(value: Float) {
        currentVolume = value.coerceIn(0f, 1f)
        if (currentVolume > 0f) muteEnabled = false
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
        boundSurface = null
        player.removeListener(listener)
        player.release()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261221Vr180Vr360VideoPlayerTheme {
                val session = LocalSession.current
                if (LocalSpatialCapabilities.current.isSpatialUiEnabled && session != null) {
                    Subspace {
                        MySpatialContent(
                            session = session,
                            onRequestHomeSpace = { session.scene.requestHomeSpace() },
                        )
                    }
                } else {
                    My2DContent(
                        hasSession = session != null,
                        onRequestFullSpace = { session?.scene?.requestFullSpace() },
                    )
                }
            }
        }
    }
}

@Composable
fun MySpatialContent(
    session: Session,
    onRequestHomeSpace: () -> Unit,
) {
    val context = LocalContext.current
    val controller = remember { SphericalVideoController(context) }
    var selected by rememberSaveable { mutableStateOf(SphericalVideoSource.VR360_MONO) }
    var showScreen by rememberSaveable { mutableStateOf(true) }

    DisposableEffect(controller) {
        onDispose { controller.release() }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) controller.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(controller.isPlaying) {
        controller.syncPosition()
        while (controller.isPlaying) {
            delay(POSITION_UPDATE_INTERVAL_MS)
            controller.syncPosition()
        }
    }

    // 投影種別または表示状態が変わったら SurfaceEntity を作り直す。
    DisposableEffect(session, selected, showScreen) {
        if (!showScreen) {
            return@DisposableEffect onDispose {}
        }

        val shape = if (selected.is180) {
            SurfaceEntity.Shape.Hemisphere(8f)
        } else {
            SurfaceEntity.Shape.Sphere(8f)
        }

        // SceneCore 1.0.0-alpha15 以降は parent の既定値が null。
        // ActivitySpace を明示してシーングラフに追加する。
        val entity = SurfaceEntity.create(
            session = session,
            pose = Pose(Vector3(0f, 0f, 0f)),
            shape = shape,
            stereoMode = selected.stereoMode,
            parent = session.scene.activitySpace,
        )
        val videoSurface = entity.getSurface()

        controller.startPlayback(
            surface = videoSurface,
            rawRes = selected.rawRes,
        )

        onDispose {
            controller.stopPlayback(videoSurface)
            // Entity.dispose() は公開APIではない。親から切り離して参照を解放する。
            entity.parent = null
        }
    }

    SpatialPanel(
        SubspaceModifier
            .width(1280.dp)
            .height(380.dp)
            .resizable()
            .movable(),
    ) {
        Surface {
            SphericalPlayerControls(
                controller = controller,
                selected = selected,
                showScreen = showScreen,
                onSelect = { selected = it },
                onToggleScreen = { showScreen = !showScreen },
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
            HomeSpaceIconButton(
                onClick = onRequestHomeSpace,
                modifier = Modifier.size(56.dp),
            )
        }
    }
}

@Composable
private fun SphericalPlayerControls(
    controller: SphericalVideoController,
    selected: SphericalVideoSource,
    showScreen: Boolean,
    onSelect: (SphericalVideoSource) -> Unit,
    onToggleScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isSeeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }

    val duration = controller.durationMs
    val playbackFraction =
        if (duration > 0L) controller.positionMs.toFloat() / duration else 0f
    val shownFraction =
        (if (isSeeking) seekFraction else playbackFraction).coerceIn(0f, 1f)
    val shownPositionMs =
        if (isSeeking) (seekFraction * duration).toLong() else controller.positionMs

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SphericalVideoSource.entries.forEach { source ->
                FilterChip(
                    selected = source == selected,
                    onClick = { onSelect(source) },
                    label = { Text(stringResource(source.labelRes)) },
                )
            }
            OutlinedButton(onClick = onToggleScreen) {
                Text(if (showScreen) "球面を隠す" else "球面を表示")
            }
        }

        controller.errorMessage?.let { message ->
            Text(
                text = stringResource(R.string.playback_error, message),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                formatTime(shownPositionMs),
                style = MaterialTheme.typography.bodyLarge,
            )
            Slider(
                value = shownFraction,
                onValueChange = {
                    isSeeking = true
                    seekFraction = it
                },
                onValueChangeFinished = {
                    controller.seekTo((seekFraction * duration).toLong())
                    isSeeking = false
                },
                enabled = duration > 0L,
                modifier = Modifier.weight(1f),
            )
            Text(
                formatTime(duration),
                style = MaterialTheme.typography.bodyLarge,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Button(onClick = { controller.togglePlayPause() }) {
                Text(
                    stringResource(
                        if (controller.isPlaying) R.string.pause else R.string.play
                    )
                )
            }
            OutlinedButton(onClick = { controller.setMuted(!controller.muteEnabled) }) {
                Text(
                    stringResource(
                        if (controller.muteEnabled) R.string.unmute else R.string.mute
                    )
                )
            }
            Text(
                stringResource(R.string.volume),
                style = MaterialTheme.typography.bodyLarge,
            )
            Slider(
                value = if (controller.muteEnabled) 0f else controller.currentVolume,
                onValueChange = { controller.setVolume(it) },
                valueRange = 0f..1f,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun formatTime(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    return String.format(
        Locale.ROOT,
        "%d:%02d",
        totalSeconds / 60,
        totalSeconds % 60,
    )
}

@Composable
fun My2DContent(
    hasSession: Boolean,
    onRequestFullSpace: () -> Unit,
) {
    Surface {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.padding(48.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.video_player_title),
                    style = MaterialTheme.typography.headlineMedium,
                )
                if (hasSession) {
                    Text(
                        text = stringResource(R.string.switch_to_full_space_guide),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            if (hasSession) {
                FullSpaceIconButton(
                    onClick = onRequestFullSpace,
                    modifier = Modifier.padding(32.dp),
                )
            }
        }
    }
}

@Composable
fun FullSpaceIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            painter = painterResource(id = R.drawable.ic_full_space_switch),
            contentDescription = stringResource(R.string.switch_to_full_space),
        )
    }
}

@Composable
fun HomeSpaceIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
    OnePlanetAndroidXRSample261221Vr180Vr360VideoPlayerTheme {
        My2DContent(hasSession = false) {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261221Vr180Vr360VideoPlayerTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261221Vr180Vr360VideoPlayerTheme {
        HomeSpaceIconButton(onClick = {})
    }
}
