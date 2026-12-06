package com.example.oneplanetandroidxrsample261217tiltgesture

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.xr.arcore.ArDevice
import androidx.xr.arcore.ExperimentalGesturesApi
import androidx.xr.arcore.TiltGesture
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
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261217tiltgesture.ui.theme.OnePlanetAndroidXRSample261217TiltGestureTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/** 検証画面に表示する値。 */
class HeadDebugState {
    // --- 自前計算（TiltGesture ではない） ---
    var rollDeg by mutableFloatStateOf(0f)
    var pitchDeg by mutableFloatStateOf(0f)
    var quat by mutableStateOf("-")
    var rollFireDeg by mutableFloatStateOf(18f)
    val rollLog = mutableStateListOf<String>()

    // --- TiltGesture（公式API）の出力そのまま ---
    var tilt by mutableStateOf("-")
    var tiltProgress by mutableFloatStateOf(0f)

    /** 直近の UP -> DOWN の切り替え（そのときの自前計算 pitch を併記） */
    var switchToDown by mutableStateOf("-")

    /** 直近の DOWN -> UP の切り替え */
    var switchToUp by mutableStateOf("-")

    /** Tilt または progress が変化したときの記録（新しい順） */
    val stateLog = mutableStateListOf<String>()

    // --- モデルの向き（Tilt の状態とロールのイベントで決まる） ---
    var modelPitchDeg by mutableFloatStateOf(0f)
    var modelYawDeg by mutableFloatStateOf(0f)
    var modelStatus by mutableStateOf("-")
    var recenterCount by mutableIntStateOf(0)

    var error by mutableStateOf("")

    /** FIRE を超えたあと、この値以下に戻るまで再発火しない。 */
    val rollResetDeg: Float get() = rollFireDeg * 0.45f
}

private fun MutableList<String>.push(line: String, max: Int) {
    add(0, line)
    if (size > max) removeAt(lastIndex)
}

private fun now(): String = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261217TiltGestureTheme {
                val session = LocalSession.current
                val capabilities = LocalSpatialCapabilities.current
                val ready = rememberHeadTrackingReady(session)
                val debug = remember { HeadDebugState() }

                HeadDebugEffects(session, ready, debug)

                // 3Dモデルは Full Space でしか表示できないので、起動後に一度だけ自動で切り替える。
                // （ホームスペースへ戻したあとは、再び要求しない）
                var autoRequested by remember { mutableStateOf(false) }
                LaunchedEffect(session, capabilities.isContent3dEnabled) {
                    if (session != null && !capabilities.isContent3dEnabled && !autoRequested) {
                        autoRequested = true
                        session.scene.requestFullSpace()
                    }
                }

                // 3Dモデルは Full Space（isContent3dEnabled）でだけ表示する
                if (session != null && ready && capabilities.isContent3dEnabled) {
                    HeadControlledModel(session, debug)
                }

                if (capabilities.isSpatialUiEnabled) {
                    Subspace {
                        MySpatialContent(
                            debug = debug,
                            hasSession = session != null,
                            ready = ready,
                            onRequestHomeSpace = { session?.scene?.requestHomeSpace() },
                        )
                    }
                } else {
                    My2DContent(
                        debug = debug,
                        hasSession = session != null,
                        ready = ready,
                        onRequestFullSpace = { session?.scene?.requestFullSpace() },
                    )
                }
            }
        }
    }
}

/** 値の取得と記録。首を動かしている間は画面を見られないので、記録を残す。 */
@OptIn(ExperimentalGesturesApi::class)
@Composable
private fun HeadDebugEffects(session: Session?, ready: Boolean, debug: HeadDebugState) {
    // 切り替わりを音で知らせる（Tilt.DOWN: 1回、Tilt.UP: 2回、ロール: 低めの音）
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }.getOrNull() }
    DisposableEffect(Unit) { onDispose { tone?.release() } }

    // 1. 自前計算: 姿勢（ロール・ピッチ・クォータニオン）を 50ms ごとに更新
    LaunchedEffect(session, ready) {
        if (session == null || !ready) return@LaunchedEffect
        try {
            val arDevice = ArDevice.getInstance(session)
            while (true) {
                val q = arDevice.state.value.devicePose.rotation
                debug.rollDeg = rollDegrees(q.x, q.y, q.z, q.w)
                debug.pitchDeg = pitchDegrees(q.x, q.y, q.z, q.w)
                debug.quat = "x=%.3f y=%.3f z=%.3f w=%.3f".format(q.x, q.y, q.z, q.w)
                delay(50)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            debug.error = "pose: ${e.message}"
        }
    }

    // 2. TiltGesture（公式API）の出力をそのまま記録し、モデルの pitch に反映する
    LaunchedEffect(session, ready) {
        if (session == null || !ready) return@LaunchedEffect
        try {
            var prevTilt: String? = null
            var prevProgress = -1f
            TiltGesture.detect(session).collect { state ->
                val t = state.tilt.toString()
                val p = state.progress
                debug.tilt = t
                debug.tiltProgress = p

                // Tilt の状態 -> モデルの pitch（絶対値）
                debug.modelPitchDeg =
                    if (t.contains("DOWN")) MODEL_PITCH_WHEN_DOWN else MODEL_PITCH_WHEN_UP

                val tiltChanged = t != prevTilt
                if (tiltChanged || abs(p - prevProgress) >= 0.05f) {
                    debug.stateLog.push(
                        "${now()}  $t  progress=%.2f  (pitch=%.1f)".format(p, debug.pitchDeg),
                        14,
                    )
                    if (tiltChanged && prevTilt != null) {
                        val record = "$prevTilt -> $t  pitch=%.1f  progress=%.2f  ${now()}"
                            .format(debug.pitchDeg, p)
                        if (t.contains("DOWN")) {
                            debug.switchToDown = record
                            runCatching { tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 150) }
                        } else {
                            debug.switchToUp = record
                            runCatching { tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 150) }
                        }
                    }
                    prevTilt = t
                    prevProgress = p
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            debug.error = "TiltGesture: ${e.message}"
        }
    }

    // 3. 自前計算: ロールの発火を記録し、モデルの yaw に積み重ねる
    // 3. 自前計算: ロールの発火を記録し、モデルの yaw に積み重ねる
    RollGestureEffect(session, ready, debug.rollFireDeg, debug.rollResetDeg) { g ->
        debug.rollLog.push(
            "${now()}  $g  (roll=%.1f)".format(debug.rollDeg),
            6
        )

        when (g) {
            RollGesture.RollLeft -> {
                debug.modelYawDeg -= MODEL_YAW_STEP
            }

            RollGesture.RollRight -> {
                debug.modelYawDeg += MODEL_YAW_STEP
            }

            RollGesture.RollCenter -> {
                debug.modelYawDeg = 0f
            }
        }

        if (g != RollGesture.RollCenter) {
            runCatching {
                tone?.startTone(ToneGenerator.TONE_DTMF_0, 120)
            }
        }
    }
}

@Composable
fun MySpatialContent(
    debug: HeadDebugState,
    hasSession: Boolean,
    ready: Boolean,
    onRequestHomeSpace: () -> Unit,
) {
    SpatialPanel(SubspaceModifier.width(1500.dp).height(1000.dp).resizable().movable()) {
        Surface {
            HeadDebugContent(
                debug = debug,
                hasSession = hasSession,
                ready = ready,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(40.dp),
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
    debug: HeadDebugState,
    hasSession: Boolean,
    ready: Boolean,
    onRequestFullSpace: () -> Unit,
) {
    Surface {
        // アイコンを内容の上に重ねて、画面の右上に必ず表示する
        Box(modifier = Modifier.fillMaxSize()) {
            HeadDebugContent(
                debug = debug,
                hasSession = hasSession,
                ready = ready,
                modifier = Modifier.padding(40.dp),
            )
            if (hasSession) {
                FullSpaceIconButton(
                    onClick = onRequestFullSpace,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                )
            }
        }
    }
}

@Composable
fun HeadDebugContent(
    debug: HeadDebugState,
    hasSession: Boolean,
    ready: Boolean,
    modifier: Modifier = Modifier,
) {
    val mono = FontFamily.Monospace
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Head gestures verification", fontSize = 28.sp)
        Text("session: $hasSession   tracking ready: $ready", fontFamily = mono, fontSize = 20.sp)

        Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            // ===== 左: TiltGesture（公式API）の出力そのまま =====
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("TiltGesture（公式API・上下のみ）", fontSize = 24.sp)
                Text(
                    "現在: ${debug.tilt}   progress=%.2f".format(debug.tiltProgress),
                    fontFamily = mono, fontSize = 22.sp,
                )
                Text("切り替わった瞬間（自前計算の pitch を併記）:", fontSize = 18.sp)
                Text("→DOWN: ${debug.switchToDown}", fontFamily = mono, fontSize = 17.sp)
                Text("→UP  : ${debug.switchToUp}", fontFamily = mono, fontSize = 17.sp)
                Text("Tilt / progress の変化（新しい順）:", fontSize = 18.sp)
                debug.stateLog.forEach { Text(it, fontFamily = mono, fontSize = 16.sp) }
            }

            // ===== 右: 自前計算 + モデル =====
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("自前計算（devicePose.rotation から）", fontSize = 24.sp)
                Text(
                    "roll : %7.1f deg  (+ = 首を左に傾けた)".format(debug.rollDeg),
                    fontFamily = mono, fontSize = 20.sp,
                )
                Text(
                    "pitch: %7.1f deg  (+ = 上を向いた)".format(debug.pitchDeg),
                    fontFamily = mono, fontSize = 20.sp,
                )
                Text(debug.quat, fontFamily = mono, fontSize = 17.sp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "roll FIRE: %.0f (reset %.1f)".format(debug.rollFireDeg, debug.rollResetDeg),
                        fontFamily = mono, fontSize = 18.sp,
                    )
                    Button(onClick = { debug.rollFireDeg = (debug.rollFireDeg - 2f).coerceAtLeast(6f) }) { Text("-") }
                    Button(onClick = { debug.rollFireDeg = (debug.rollFireDeg + 2f).coerceAtMost(40f) }) { Text("+") }
                }
                Text("ロールの発火（新しい順）:", fontSize = 18.sp)
                debug.rollLog.forEach { Text(it, fontFamily = mono, fontSize = 16.sp) }

                // ----- モデル -----
                Text("モデル（Duck.glb）の向き", fontSize = 24.sp)
                Text(
                    "Tilt.UP→pitch %+.0f / Tilt.DOWN→pitch %+.0f".format(
                        MODEL_PITCH_WHEN_UP, MODEL_PITCH_WHEN_DOWN,
                    ),
                    fontFamily = mono, fontSize = 16.sp,
                )
                Text(
                    "RollLeft→yaw %+.0f / RollRight→yaw %+.0f（積算）".format(
                        -MODEL_YAW_STEP, MODEL_YAW_STEP,
                    ),
                    fontFamily = mono, fontSize = 16.sp,
                )
                Text(
                    "現在: pitch=%+.0f yaw=%+.0f   [${debug.modelStatus}]".format(
                        debug.modelPitchDeg, debug.modelYawDeg,
                    ),
                    fontFamily = mono, fontSize = 18.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { debug.recenterCount += 1 }) { Text("Recenter") }
                    Button(onClick = { debug.modelYawDeg = 0f }) { Text("Reset yaw") }
                }
            }
        }

        if (debug.error.isNotEmpty()) {
            Text("error: ${debug.error}", fontFamily = mono, fontSize = 18.sp)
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