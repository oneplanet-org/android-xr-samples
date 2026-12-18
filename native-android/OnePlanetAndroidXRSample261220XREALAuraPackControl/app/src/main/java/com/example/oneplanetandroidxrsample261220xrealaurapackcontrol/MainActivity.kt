
package com.example.oneplanetandroidxrsample261220xrealaurapackcontrol

import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height as dpHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261220xrealaurapackcontrol.ui.theme.OnePlanetAndroidXRSample261220XREALAuraPackControlTheme

class MainActivity : ComponentActivity() {

    private val trackpad = TrackpadState()

    // 通常のタッチ/ホバー/スクロール/ボタンを全て拾う
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        trackpad.record(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        trackpad.record(ev)
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // ポインタキャプチャ中は相対トラックパッドイベントがここに来る
        window.decorView.setOnCapturedPointerListener { _, e ->
            trackpad.record(e)
            true
        }

        val toggleCapture = {
            val v = window.decorView
            if (v.hasPointerCapture()) {
                v.releasePointerCapture()
            } else {
                v.requestPointerCapture()
            }
        }

        // センサー一覧を取得(Logcatタグ: SensorLister)
        trackpad.sensors.addAll(listSensors(this))

        setContent {
            OnePlanetAndroidXRSample261220XREALAuraPackControlTheme {
                val session = LocalSession.current

                if (LocalSpatialCapabilities.current.isSpatialUiEnabled) {
                    Subspace {
                        MySpatialContent(trackpad, toggleCapture) {
                            session?.scene?.requestHomeSpace()
                        }
                    }
                } else {
                    My2DContent(trackpad, toggleCapture) {
                        session?.scene?.requestFullSpace()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        trackpad.imu.start(this)
    }

    override fun onPause() {
        super.onPause()
        trackpad.imu.stop()
    }
}

@Composable
fun MySpatialContent(
    state: TrackpadState,
    onToggleCapture: () -> Unit,
    onRequestHomeSpace: () -> Unit,
) {
    SpatialPanel(
        SubspaceModifier
            .width(1280.dp)
            .height(800.dp)
            .resizable()
            .movable()
    ) {
        Surface {
            MainContent(
                state,
                onToggleCapture,
                Modifier.fillMaxSize().padding(48.dp)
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
    state: TrackpadState = TrackpadState(),
    onToggleCapture: () -> Unit = {},
    onRequestFullSpace: () -> Unit,
) {
    Surface {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MainContent(
                state,
                onToggleCapture,
                Modifier.padding(48.dp)
            )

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
    state: TrackpadState,
    onToggleCapture: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val imu = state.imu

    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("■ トラックパッド", style = MaterialTheme.typography.titleMedium)
            Text("今の操作　: ${state.action}")
            Text("入力の種類: ${state.source}")
            Text("位置　　　: %.0f, %.0f".format(state.x, state.y))
            Text("移動量　　: %.1f, %.1f".format(state.dx, state.dy))
            Text("スクロール: 縦 %+.1f / 横 %+.1f".format(state.scrollY, state.scrollX))
            Text("ボタン　　: ${buttonText(state.buttons)}　指の数: ${state.pointers}　離した回数: ${state.tapCount}")

            Button(onClick = onToggleCapture) {
                Text("ポインタキャプチャ ON/OFF")
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .dpHeight(120.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .offset(
                            x = (state.cursorX / 4).dp,
                            y = (state.cursorY / 8).dp
                        )
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.Red)
                )
            }

            Text("■ パックの傾き", style = MaterialTheme.typography.titleMedium)

            if (!imu.hasRotation) {
                Text("傾きセンサーが見つかりません")
            }

            Text("前後の傾き(ピッチ): %+.1f°".format(imu.pitch))
            Text("左右の傾き(ロール): %+.1f°".format(imu.roll))
            Text("水平の回転(ヨー)　: %+.1f°（起動時が基準）".format(imu.yaw))
            Text("更新回数: ${imu.count}（増え続けていれば動作中）")

            Text("■ 回転の速さ（ジャイロ）rad/s", style = MaterialTheme.typography.titleMedium)
            Text("X %+.2f　Y %+.2f　Z %+.2f".format(imu.gx, imu.gy, imu.gz))

            Text("■ 加速度 m/s²", style = MaterialTheme.typography.titleMedium)
            Text("X %+.2f　Y %+.2f　Z %+.2f".format(imu.ax, imu.ay, imu.az))

            val total = kotlin.math.sqrt(
                imu.ax * imu.ax +
                        imu.ay * imu.ay +
                        imu.az * imu.az
            )

            Text("合計 %.2f（静止中は重力の約9.8）".format(total))
        }

        LazyColumn(Modifier.weight(1f)) {
            item {
                Text("■ 操作ログ（新しい順）", style = MaterialTheme.typography.titleMedium)
            }

            items(state.log) {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }

            item {
                Text(
                    "\n■ 使えるセンサー（${state.sensors.size}件）",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            items(state.sensors) {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun FullSpaceIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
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
    modifier: Modifier = Modifier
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
    OnePlanetAndroidXRSample261220XREALAuraPackControlTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261220XREALAuraPackControlTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261220XREALAuraPackControlTheme {
        HomeSpaceIconButton(onClick = {})
    }
}
