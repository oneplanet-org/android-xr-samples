package com.example.oneplanetandroidxrsample261210followtarget

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.xr.compose.platform.LocalSession
import androidx.xr.compose.platform.LocalSpatialCapabilities
import androidx.xr.compose.spatial.ExperimentalFollowingSubspaceApi
import androidx.xr.compose.spatial.Subspace
import androidx.xr.compose.subspace.ExperimentalSpatialGltfModelApi
import androidx.xr.compose.subspace.SpatialGltfModel
import androidx.xr.compose.subspace.SpatialGltfModelSource
import androidx.xr.compose.subspace.SpatialPanel
import androidx.xr.compose.subspace.animation.follow.FollowMode
import androidx.xr.compose.subspace.animation.follow.FollowTarget
import androidx.xr.compose.subspace.layout.SubspaceModifier
import androidx.xr.compose.subspace.layout.height
import androidx.xr.compose.subspace.layout.movable
import androidx.xr.compose.subspace.layout.offset
import androidx.xr.compose.subspace.layout.resizable
import androidx.xr.compose.subspace.layout.size
import androidx.xr.compose.subspace.layout.width
import androidx.xr.compose.subspace.rememberSpatialGltfModelState
import androidx.xr.runtime.Config
import androidx.xr.runtime.DeviceTrackingMode
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261210followtarget.ui.theme.OnePlanetAndroidXRSample261210FollowTargetTheme
import java.nio.file.Paths

private const val HEAD_TRACKING_PERMISSION =
    "android.permission.HEAD_TRACKING"

// HUDパネル内のレイアウト寸法に適用する縮小率。
private const val FOLLOW_CONTENT_SCALE = 0.9f

// 縮小後のHUDパネルサイズ
private val FOLLOW_PANEL_WIDTH = 432.dp
private val FOLLOW_PANEL_HEIGHT = 234.dp

// 縮小後の3Dモデルサイズ
private val FOLLOW_MODEL_SIZE = 90.dp

private enum class HudFollowMode(
    val label: String,
    val description: String,
) {
    SOFT(
        label = "Soft",
        description = "視点の移動に滑らかに追従します。"
    ),
    TIGHT(
        label = "Tight",
        description = "視点の移動に素早く追従します。"
    ),
    SNAP(
        label = "Snap",
        description = "配置した位置に固定（追従なし）。"
    )
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261210FollowTargetTheme {
                val session = LocalSession.current
                val isSpatial =
                    LocalSpatialCapabilities.current.isSpatialUiEnabled

                if (isSpatial) {
                    FollowTargetSpatialContent(
                        onRequestHomeSpace = {
                            session?.scene?.requestHomeSpace()
                        }
                    )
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
}

@OptIn(
    ExperimentalFollowingSubspaceApi::class,
    ExperimentalSpatialGltfModelApi::class
)
@Composable
private fun FollowTargetSpatialContent(
    onRequestHomeSpace: () -> Unit,
) {
    val session = LocalSession.current
    val context = LocalContext.current
    val baseDensity = LocalDensity.current

    var selectedMode by remember {
        mutableStateOf(HudFollowMode.SOFT)
    }

    // セッションの空間トラッキング設定が完了したかどうか。
    var trackingReady by remember(session) {
        mutableStateOf(false)
    }

    // アプリ内 assets/models/Avocado.glb を読み込む。
    val modelState = rememberSpatialGltfModelState(
        source = SpatialGltfModelSource.fromPath(
            Paths.get("models/Avocado.glb")
        )
    )

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->

            if (granted && session != null) {
                session.configure(
                    config = Config.Builder(session.config)
                        .setDeviceTracking(DeviceTrackingMode.SPATIAL)
                        .build()
                )

                trackingReady = true
            }
        }

    // 空間トラッキングの初期化。
    LaunchedEffect(session) {
        trackingReady = false

        if (session != null) {
            val permissionGranted =
                ContextCompat.checkSelfPermission(
                    context,
                    HEAD_TRACKING_PERMISSION
                ) == PackageManager.PERMISSION_GRANTED

            if (permissionGranted) {
                session.configure(
                    config = Config.Builder(session.config)
                        .setDeviceTracking(DeviceTrackingMode.SPATIAL)
                        .build()
                )

                trackingReady = true
            } else {
                permissionLauncher.launch(
                    HEAD_TRACKING_PERMISSION
                )
            }
        }
    }

    // トラッキング設定後にフォロー対象を生成する。
    if (trackingReady) {

        key(selectedMode) {
            Subspace(
                follow = FollowTarget.view(
                    mode = when (selectedMode) {
                        HudFollowMode.SOFT -> FollowMode.soft()
                        HudFollowMode.TIGHT -> FollowMode.tight()
                        HudFollowMode.SNAP -> FollowMode.snap()
                    }
                )
            ) {

                // HUDパネル
                SpatialPanel(
                    SubspaceModifier
                        .width(FOLLOW_PANEL_WIDTH)
                        .height(FOLLOW_PANEL_HEIGHT)
                ) {
                    // パネル内部のレイアウト寸法を縮小する。
                    CompositionLocalProvider(
                        LocalDensity provides Density(
                            density = baseDensity.density * FOLLOW_CONTENT_SCALE,
                            fontScale = baseDensity.fontScale * FOLLOW_CONTENT_SCALE
                        )
                    ) {
                        HudPanel(
                            selectedMode = selectedMode
                        )
                    }
                }

                // HUDと同じFollowTarget内に配置する3Dモデル。
                // パネルと一緒に追従し、サイズも60%に縮小する。
                SpatialGltfModel(
                    state = modelState,
                    modifier = SubspaceModifier
                        .size(FOLLOW_MODEL_SIZE)
                        .offset(
                            x = 165.dp,
                            y = (-63).dp,
                            z = 30.dp
                        )
                )
            }
        }
    }

    // 操作パネルはHUDとは別のSubspaceに配置する。
    // 縮小処理の対象外。ドラッグとサイズ変更も維持する。
    Subspace {
        SpatialPanel(
            SubspaceModifier
                .width(720.dp)
                .height(390.dp)
                .resizable()
                .movable()
        ) {
            ControllerPanel(
                selectedMode = selectedMode,
                onSelectMode = {
                    selectedMode = it
                },
                onRequestHomeSpace = onRequestHomeSpace
            )
        }
    }
}

@Composable
private fun ControllerPanel(
    selectedMode: HudFollowMode,
    onSelectMode: (HudFollowMode) -> Unit,
    onRequestHomeSpace: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "FollowTarget Controller",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "HUDと3Dモデルの追従モードを切り替えます。",
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onRequestHomeSpace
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FollowModeButton(
                    mode = HudFollowMode.SOFT,
                    selectedMode = selectedMode,
                    onClick = {
                        onSelectMode(HudFollowMode.SOFT)
                    },
                    modifier = Modifier.weight(1f)
                )

                FollowModeButton(
                    mode = HudFollowMode.TIGHT,
                    selectedMode = selectedMode,
                    onClick = {
                        onSelectMode(HudFollowMode.TIGHT)
                    },
                    modifier = Modifier.weight(1f)
                )

                FollowModeButton(
                    mode = HudFollowMode.SNAP,
                    selectedMode = selectedMode,
                    onClick = {
                        onSelectMode(HudFollowMode.SNAP)
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "選択中：${selectedMode.label}",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = selectedMode.description,
                        fontSize = 15.sp
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "操作パネルは視点追従しません。ドラッグして位置を変更できます。",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HudPanel(
    selectedMode: HudFollowMode,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF101C2B)
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            // フッター用の高さを先に確保し、HUD ACTIVE行が切れないようにする。
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxSize()
                    .padding(
                        start = 24.dp,
                        top = 10.dp,
                        end = 24.dp,
                        bottom = 36.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = "SPATIAL HUD",
                            color = Color(0xFF8ED8FF),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = "FollowTarget",
                            color = Color.White,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Surface(
                        color = Color(0xFF1F4965),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = selectedMode.label.uppercase(),
                            color = Color.White,
                            modifier = Modifier.padding(
                                horizontal = 12.dp,
                                vertical = 6.dp
                            ),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HudInfoCard(
                        title = "POSITION",
                        value = "FOLLOW",
                        detail = "View target",
                        modifier = Modifier.weight(1f)
                    )

                    HudInfoCard(
                        title = "TRACKING",
                        value = "6DoF",
                        detail = "Device tracking",
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp),
                    color = Color(0xFF1A2D40),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .background(
                                    color = Color(0xFF63E6BE),
                                    shape = RoundedCornerShape(50)
                                )
                        )

                        Column(
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = "HUD ACTIVE",
                                color = Color(0xFF63E6BE),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )

                            Text(
                                text = "パネルとモデルが一緒に追従します。",
                                color = Color.White,
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // FollowTarget.view() は独立したフッターとしてパネル内下端に配置。
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 24.dp, end = 24.dp, bottom = 5.dp),
                color = Color(0xFF1F4965),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "FollowTarget.view()",
                    modifier = Modifier.padding(
                        horizontal = 10.dp,
                        vertical = 3.dp
                    ),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun HudInfoCard(
    title: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxHeight(),
        color = Color(0xFF1A2D40),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = 10.dp,
                vertical = 7.dp
            ),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                color = Color(0xFF8ED8FF),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = value,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = detail,
                color = Color(0xFFB8C8D8),
                fontSize = 9.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FollowModeButton(
    mode: HudFollowMode,
    selectedMode: HudFollowMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (mode == selectedMode) {
        FilledTonalButton(
            onClick = onClick,
            modifier = modifier.height(56.dp)
        ) {
            Text(
                text = mode.label,
                fontWeight = FontWeight.Bold
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.height(56.dp)
        ) {
            Text(text = mode.label)
        }
    }
}

@Composable
private fun My2DContent(
    onRequestFullSpace: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = "FollowTarget Sample",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "空間モードに切り替えると、視点に追従するHUDと3Dモデルを表示します。"
            )

            Button(
                onClick = onRequestFullSpace
            ) {
                Text("空間モードへ")
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun My2dContentPreview() {
    OnePlanetAndroidXRSample261210FollowTargetTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
private fun HudPanelPreview() {
    OnePlanetAndroidXRSample261210FollowTargetTheme {
        HudPanel(
            selectedMode = HudFollowMode.SOFT
        )
    }
}