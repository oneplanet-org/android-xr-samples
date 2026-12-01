
package com.example.oneplanetandroidxrsample261208animation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.xr.compose.subspace.SceneCoreEntity
import androidx.xr.compose.subspace.SpatialPanel
import androidx.xr.compose.subspace.layout.SpatialRoundedCornerShape
import androidx.xr.compose.subspace.layout.SubspaceModifier
import androidx.xr.compose.subspace.layout.absoluteOffset
import androidx.xr.compose.subspace.layout.height
import androidx.xr.compose.subspace.layout.movable
import androidx.xr.compose.subspace.layout.resizable
import androidx.xr.compose.subspace.layout.width
import androidx.xr.compose.unit.DpVolumeOffset
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Quaternion
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.ExperimentalGltfAnimationApi
import androidx.xr.scenecore.GltfAnimation
import androidx.xr.scenecore.GltfAnimationStartOptions
import androidx.xr.scenecore.GltfModel
import androidx.xr.scenecore.GltfModelEntity
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261208animation.ui.theme.OnePlanetAndroidXRSample261208AnimationTheme
import java.nio.file.Paths

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261208AnimationTheme {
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

@OptIn(ExperimentalGltfAnimationApi::class)
@Composable
fun MySpatialContent(
    onRequestHomeSpace: () -> Unit
) {
    val session = LocalSession.current ?: return

    var gltfEntity by remember(session) {
        mutableStateOf<GltfModelEntity?>(null)
    }

    var animations by remember(session) {
        mutableStateOf<List<GltfAnimation>>(emptyList())
    }

    var selectedAnimationIndex by remember(session) {
        mutableStateOf(0)
    }

    var isAnimationPlaying by remember(session) {
        mutableStateOf(false)
    }

    var isLooping by remember(session) {
        mutableStateOf(true)
    }

    var playbackSpeed by remember(session) {
        mutableStateOf(1.0f)
    }

    var modelStatus by remember(session) {
        mutableStateOf("3Dモデルを読み込み中...")
    }

    var animationStatus by remember(session) {
        mutableStateOf("アニメーションを読み込み中...")
    }

    // GLBモデルとアニメーションを読み込む
    LaunchedEffect(session) {
        try {
            val model = GltfModel.create(
                session = session,
                path = Paths.get("models", "Fox.glb")
            )

            val entity = GltfModelEntity.create(
                session,
                model,
                Pose(
                    Vector3(0.0f, 0.0f, 0.0f),
                    Quaternion.Identity
                )
            )

            entity.setScale(0.005f)

            gltfEntity = entity

            val loadedAnimations = entity.getAnimations()

            animations = loadedAnimations
            selectedAnimationIndex = 0

            modelStatus = "Fox.glb の読み込みが完了しました"

            animationStatus = if (loadedAnimations.isNotEmpty()) {
                "${loadedAnimations.size}個のアニメーションを取得しました"
            } else {
                "このモデルにはアニメーションがありません"
            }

        } catch (exception: Exception) {
            val message = exception.message
                ?: exception.javaClass.simpleName

            modelStatus = "読み込みエラー: $message"
            animationStatus = "アニメーションを読み込めませんでした"
        }
    }

    val selectedAnimation = animations.getOrNull(
        selectedAnimationIndex
    )

    // アニメーションを選択
    fun selectAnimation(index: Int) {
        if (index == selectedAnimationIndex) return

        val wasPlaying = isAnimationPlaying

        // 現在のアニメーションを停止
        animations.forEach { animation ->
            animation.stop()
        }

        selectedAnimationIndex = index

        // 切り替え前に再生中なら、新しいアニメーションを自動再生
        if (wasPlaying) {
            val nextAnimation = animations.getOrNull(index)

            nextAnimation?.start(
                GltfAnimationStartOptions(
                    shouldLoop = isLooping,
                    speed = playbackSpeed
                )
            )

            isAnimationPlaying = nextAnimation != null

            animationStatus = if (nextAnimation != null) {
                "アニメーションを切り替えて再生中"
            } else {
                "アニメーションを選択しました"
            }
        } else {
            animationStatus = "アニメーションを選択しました"
        }
    }

    // 再生速度を変更
    fun changePlaybackSpeed(speed: Float) {
        playbackSpeed = speed

        // 再生中の場合は、再起動せずに速度だけを変更
        if (isAnimationPlaying) {
            selectedAnimation?.speed = playbackSpeed
            animationStatus = "再生速度を${speed}倍に変更しました"
        }
    }

    // アニメーションを再生
    fun playAnimation() {
        val animation = selectedAnimation ?: return

        animation.start(
            GltfAnimationStartOptions(
                shouldLoop = isLooping,
                speed = playbackSpeed
            )
        )

        isAnimationPlaying = true
        animationStatus = "アニメーションを再生中"
    }

    // アニメーションを一時停止
    fun pauseAnimation() {
        val animation = selectedAnimation ?: return

        animation.pause()

        isAnimationPlaying = false
        animationStatus = "アニメーションを一時停止しました"
    }

    // 一時停止したアニメーションを再開
    fun resumeAnimation() {
        val animation = selectedAnimation ?: return

        animation.resume()

        isAnimationPlaying = true
        animationStatus = "アニメーションを再開しました"
    }

    // アニメーションを停止
    fun stopAnimation() {
        val animation = selectedAnimation ?: return

        animation.stop()

        isAnimationPlaying = false
        animationStatus = "アニメーションを停止しました"
    }

    SpatialPanel(
        SubspaceModifier
            .width(1280.dp)
            .height(800.dp)
            .resizable()
            .movable()
    ) {
        Surface {
            MainContent(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(48.dp),
                modelStatus = modelStatus,
                animationStatus = animationStatus,
                animations = animations,
                selectedAnimationIndex = selectedAnimationIndex,
                isAnimationPlaying = isAnimationPlaying,
                isLooping = isLooping,
                playbackSpeed = playbackSpeed,
                onSelectAnimation = { index ->
                    selectAnimation(index)
                },
                onLoopChanged = {
                    isLooping = it
                },
                onSpeedChanged = {
                    changePlaybackSpeed(it)
                },
                onPlay = {
                    playAnimation()
                },
                onPause = {
                    pauseAnimation()
                },
                onResume = {
                    resumeAnimation()
                },
                onStop = {
                    stopAnimation()
                }
            )
        }

        Orbiter(
            anchorPoint = OrbiterAnchorPoint.TopEnd,
            offset = DpVolumeOffset(y = 20.dp),
            shape = SpatialRoundedCornerShape(CornerSize(28.dp))
        ) {
            HomeSpaceIconButton(
                onClick = onRequestHomeSpace,
                modifier = Modifier.size(56.dp)
            )
        }
    }

    // 3Dモデルをパネルの右側に配置
    val loadedEntity = gltfEntity

    if (loadedEntity != null) {
        SceneCoreEntity(
            factory = {
                loadedEntity
            },
            modifier = SubspaceModifier.absoluteOffset(
                x = 800.dp,
                y = 0.dp,
                z = 0.dp
            )
        )
    }
}

@Composable
fun My2DContent(
    onRequestFullSpace: () -> Unit
) {
    Surface {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MainContent(
                modifier = Modifier.padding(48.dp)
            )

            // Preview does not currently support XR sessions.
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
    modelStatus: String = "空間モードに切り替えてください",
    animationStatus: String = "",
    animations: List<GltfAnimation> = emptyList(),
    selectedAnimationIndex: Int = 0,
    isAnimationPlaying: Boolean = false,
    isLooping: Boolean = true,
    playbackSpeed: Float = 1.0f,
    onSelectAnimation: (Int) -> Unit = {},
    onLoopChanged: (Boolean) -> Unit = {},
    onSpeedChanged: (Float) -> Unit = {},
    onPlay: () -> Unit = {},
    onPause: () -> Unit = {},
    onResume: () -> Unit = {},
    onStop: () -> Unit = {}
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "3Dモデルのアニメーション制御"
        )

        Text(
            text = modelStatus
        )

        Text(
            text = animationStatus
        )

        Spacer(
            modifier = Modifier.height(8.dp)
        )

        Text(
            text = "アニメーションを選択"
        )

        if (animations.isEmpty()) {
            Text(
                text = "アニメーションがありません"
            )
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                animations.forEachIndexed { index, animation ->
                    Button(
                        onClick = {
                            onSelectAnimation(index)
                        }
                    ) {
                        Text(
                            text = animation.name
                                ?: "アニメーション ${index + 1}"
                        )
                    }
                }
            }

            Text(
                text = "選択中: ${
                    animations.getOrNull(selectedAnimationIndex)?.name
                        ?: "アニメーション ${selectedAnimationIndex + 1}"
                }"
            )
        }

        Spacer(
            modifier = Modifier.height(8.dp)
        )

        Text(
            text = "再生設定"
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(
                checked = isLooping,
                onCheckedChange = onLoopChanged
            )

            Text(
                text = "ループ再生"
            )
        }

        Text(
            text = "再生速度: ${playbackSpeed}倍"
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    onSpeedChanged(0.5f)
                }
            ) {
                Text("0.5倍")
            }

            Button(
                onClick = {
                    onSpeedChanged(1.0f)
                }
            ) {
                Text("1倍")
            }

            Button(
                onClick = {
                    onSpeedChanged(2.0f)
                }
            ) {
                Text("2倍")
            }

            Button(
                onClick = {
                    onSpeedChanged(10.0f)
                }
            ) {
                Text("10倍")
            }

            Button(
                onClick = {
                    onSpeedChanged(50.0f)
                }
            ) {
                Text("50倍")
            }
        }

        Spacer(
            modifier = Modifier.height(8.dp)
        )

        Text(
            text = "再生操作"
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onPlay,
                enabled = animations.isNotEmpty()
            ) {
                Text("再生")
            }

            Button(
                onClick = onPause,
                enabled = isAnimationPlaying
            ) {
                Text("一時停止")
            }

            Button(
                onClick = onResume,
                enabled = !isAnimationPlaying && animations.isNotEmpty()
            ) {
                Text("再開")
            }

            Button(
                onClick = onStop,
                enabled = isAnimationPlaying
            ) {
                Text("停止")
            }
        }

        Text(
            text = if (isAnimationPlaying) {
                "再生中"
            } else {
                "停止中または一時停止中"
            }
        )

        Text(
            text = "再生速度の変更は再生中にも即時反映されます"
        )
    }
}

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

@PreviewLightDark
@Composable
fun My2dContentPreview() {
    OnePlanetAndroidXRSample261208AnimationTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261208AnimationTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261208AnimationTheme {
        HomeSpaceIconButton(onClick = {})
    }
}
