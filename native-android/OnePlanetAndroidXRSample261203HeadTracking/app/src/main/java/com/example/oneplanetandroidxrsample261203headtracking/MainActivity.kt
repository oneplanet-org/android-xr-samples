package com.example.oneplanetandroidxrsample261203headtracking

import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import androidx.xr.arcore.ArDevice
import androidx.xr.runtime.Config
import androidx.xr.runtime.DeviceTrackingMode
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionConfigureSuccess
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.GltfModel
import androidx.xr.scenecore.GltfModelEntity
import androidx.xr.scenecore.scene
import kotlinx.coroutines.delay
import java.nio.file.Paths
import com.example.oneplanetandroidxrsample261203headtracking.ui.theme.OnePlanetAndroidXRSample261203HeadTrackingTheme

private const val HEAD_TRACKING_PERMISSION = "android.permission.HEAD_TRACKING"

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261203HeadTrackingTheme {
                val session = LocalSession.current

                if (LocalSpatialCapabilities.current.isSpatialUiEnabled) {
                    Subspace {
                        MySpatialContent(
                            session = session,
                            onRequestHomeSpace = {
                                session?.scene?.requestHomeSpace()
                            }
                        )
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
}

@Composable
fun MySpatialContent(
    session: Session?,
    onRequestHomeSpace: () -> Unit,
) {
    val context = LocalContext.current
    val capabilities = LocalSpatialCapabilities.current

    // 1. Head tracking permission
    var hasPermission by remember {
        mutableStateOf(
            context.checkSelfPermission(HEAD_TRACKING_PERMISSION) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }
    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(HEAD_TRACKING_PERMISSION)
        }
    }

    // 2. Full Space
    LaunchedEffect(session, capabilities.isContent3dEnabled) {
        if (session != null && !capabilities.isContent3dEnabled) {
            session.scene.requestFullSpace()
        }
    }

    // 3. Enable device tracking (head pose)
    var trackingReady by remember(session) { mutableStateOf(false) }
    LaunchedEffect(session, hasPermission) {
        if (session == null || !hasPermission) return@LaunchedEffect
        try {
            val newConfig = Config.Builder(session.config)
                .setDeviceTracking(DeviceTrackingMode.SPATIAL)
                .build()
            val result = session.configure(newConfig)
            trackingReady = result is SessionConfigureSuccess
            if (!trackingReady) {
                Log.e("HeadTracking", "configure failed: $result")
            }
        } catch (e: Exception) {
            trackingReady = false
            Log.e("HeadTracking", "configure threw", e)
        }
    }

    // 4. Model that follows the head
    if (session != null && capabilities.isContent3dEnabled) {
        GltfModelHost(
            session = session,
            followHead = trackingReady
        )
    }

    SpatialPanel(
        modifier = SubspaceModifier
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
            )
        }

        Orbiter(
            anchorPoint = OrbiterAnchorPoint.TopEnd,
            offset = DpVolumeOffset(y = 20.dp),
            shape = SpatialRoundedCornerShape(CornerSize(28.dp)),
        ) {
            HomeSpaceIconButton(
                onClick = onRequestHomeSpace,
                modifier = Modifier
            )
        }
    }
}

@Composable
private fun GltfModelHost(
    session: Session,
    followHead: Boolean
) {
    var gltfEntity by remember { mutableStateOf<GltfModelEntity?>(null) }
    val assetPath = "models/Duck.glb"

    // Load the model (same as the working glTF sample)
    LaunchedEffect(session, assetPath) {
        try {
            val model = GltfModel.create(session, Paths.get(assetPath))

            val entity = GltfModelEntity.create(
                session = session,
                model = model,
                pose = Pose(Vector3(0.0f, 0.0f, 0.0f)),
                parent = session.scene.activitySpace
            )

            entity.setScale(0.25f)
            entity.setEnabled(true)

            gltfEntity = entity
        } catch (e: Exception) {
            Log.e("GltfModelHost", "Failed to load or create GLTF model", e)
        }
    }

    // Keep the model 1m in front of the head
    LaunchedEffect(gltfEntity, followHead) {
        val entity = gltfEntity ?: return@LaunchedEffect
        if (!followHead) return@LaunchedEffect

        val arDevice = ArDevice.getInstance(session)

        while (true) {
            try {
                val downOffset = 0.3f
                val devicePose = arDevice.state.value.devicePose
                val q = devicePose.rotation
                val t = devicePose.translation

                // forward = rotation * (0, 0, -1)
                val fx = -2f * (q.x * q.z + q.w * q.y)
                val fy = -2f * (q.y * q.z - q.w * q.x)
                val fz = -(1f - 2f * (q.x * q.x + q.y * q.y))

                val inPerception = Pose(
                    Vector3(t.x + fx, t.y + fy - downOffset, t.z + fz),
                    q
                )

                val inActivity = session.scene.perceptionSpace.transformPoseTo(
                    inPerception,
                    session.scene.activitySpace
                )
                entity.setPose(inActivity)
            } catch (e: Exception) {
                Log.e("HeadTracking", "update failed", e)
            }
            delay(16)
        }
    }

    DisposableEffect(gltfEntity) {
        val entity = gltfEntity
        onDispose {
            entity?.setEnabled(false)
            entity?.parent = null
        }
    }
}

@Composable
fun My2DContent(
    onRequestFullSpace: () -> Unit
) {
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
                    modifier = Modifier.padding(32.dp)
                )
            }
        }
    }
}

@Composable
fun MainContent(
    modifier: Modifier = Modifier
) {
    Text(
        text = stringResource(R.string.hello_android_xr),
        fontSize = 36.sp,
        modifier = modifier,
    )
}

@Composable
fun FullSpaceIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(onClick = onClick, modifier = modifier) {
        Text("Full Space")
    }
}

@Composable
fun HomeSpaceIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledTonalButton(onClick = onClick, modifier = modifier) {
        Text("Home Space")
    }
}

@PreviewLightDark
@Composable
fun My2dContentPreview() {
    OnePlanetAndroidXRSample261203HeadTrackingTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261203HeadTrackingTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261203HeadTrackingTheme {
        HomeSpaceIconButton(onClick = {})
    }
}