
package com.example.oneplanetandroidxrsample261205modeltransform

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.xr.compose.subspace.SpatialPanel
import androidx.xr.compose.subspace.layout.SpatialRoundedCornerShape
import androidx.xr.compose.subspace.layout.SubspaceModifier
import androidx.xr.compose.subspace.layout.height
import androidx.xr.compose.subspace.layout.movable
import androidx.xr.compose.subspace.layout.resizable
import androidx.xr.compose.subspace.layout.width
import androidx.xr.compose.unit.DpVolumeOffset
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Quaternion
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.GltfModel
import androidx.xr.scenecore.GltfModelEntity
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261205modeltransform.ui.theme.OnePlanetAndroidXRSample261205ModelTransformTheme
import java.nio.file.Paths

private const val MODEL_PATH = "models/Duck.glb"

private const val INITIAL_X = 0f
private const val INITIAL_Y = -0.5f
private const val INITIAL_Z = 0.5f
private const val INITIAL_SCALE = 0.5f

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261205ModelTransformTheme {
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

@Composable
fun MySpatialContent(
    onRequestHomeSpace: () -> Unit
) {
    val session = LocalSession.current

    var modelEntity by remember {
        mutableStateOf<GltfModelEntity?>(null)
    }

    var loadError by remember {
        mutableStateOf<String?>(null)
    }

    // Position
    var positionX by remember { mutableFloatStateOf(INITIAL_X) }
    var positionY by remember { mutableFloatStateOf(INITIAL_Y) }
    var positionZ by remember { mutableFloatStateOf(INITIAL_Z) }

    // Rotation
    var rotationX by remember { mutableFloatStateOf(0f) }
    var rotationY by remember { mutableFloatStateOf(0f) }
    var rotationZ by remember { mutableFloatStateOf(0f) }

    // Scale
    var scale by remember {
        mutableFloatStateOf(INITIAL_SCALE)
    }

    // GLB読み込み
    LaunchedEffect(session) {
        if (session != null) {
            try {
                val model = GltfModel.create(
                    session,
                    Paths.get(MODEL_PATH)
                )

                val entity = GltfModelEntity.create(
                    session = session,
                    model = model,
                    pose = Pose(
                        Vector3(
                            INITIAL_X,
                            INITIAL_Y,
                            INITIAL_Z
                        ),
                        Quaternion.Identity
                    ),
                    parent = session.scene.activitySpace
                )

                entity.setScale(INITIAL_SCALE)
                entity.setEnabled(true)

                modelEntity = entity

            } catch (e: Exception) {
                loadError = e.message ?: "Unknown error"
            }
        }
    }

    // Position・Rotationの変更
    LaunchedEffect(
        modelEntity,
        positionX,
        positionY,
        positionZ,
        rotationX,
        rotationY,
        rotationZ
    ) {
        modelEntity?.setPose(
            Pose(
                Vector3(
                    positionX,
                    positionY,
                    positionZ
                ),
                Quaternion.fromEulerAngles(
                    rotationX,
                    rotationY,
                    rotationZ
                )
            )
        )
    }

    // Scaleの変更
    LaunchedEffect(modelEntity, scale) {
        modelEntity?.setScale(scale)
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
                isModelLoaded = modelEntity != null,
                loadError = loadError,

                positionX = positionX,
                positionY = positionY,
                positionZ = positionZ,

                rotationX = rotationX,
                rotationY = rotationY,
                rotationZ = rotationZ,

                scale = scale,

                onPositionXChange = { positionX = it },
                onPositionYChange = { positionY = it },
                onPositionZChange = { positionZ = it },

                onRotationXChange = { rotationX = it },
                onRotationYChange = { rotationY = it },
                onRotationZChange = { rotationZ = it },

                onScaleChange = { scale = it },

                onReset = {
                    positionX = INITIAL_X
                    positionY = INITIAL_Y
                    positionZ = INITIAL_Z

                    rotationX = 0f
                    rotationY = 0f
                    rotationZ = 0f

                    scale = INITIAL_SCALE
                },

                modifier = Modifier
                    .fillMaxSize()
                    .padding(40.dp)
            )
        }

        Orbiter(
            anchorPoint = OrbiterAnchorPoint.TopEnd,
            offset = DpVolumeOffset(y = 20.dp),
            shape = SpatialRoundedCornerShape(
                androidx.compose.foundation.shape.CornerSize(28.dp)
            ),
        ) {
            HomeSpaceIconButton(
                onClick = onRequestHomeSpace,
                modifier = Modifier.size(56.dp)
            )
        }
    }
}

@Composable
fun MainContent(
    isModelLoaded: Boolean,
    loadError: String?,

    positionX: Float,
    positionY: Float,
    positionZ: Float,

    rotationX: Float,
    rotationY: Float,
    rotationZ: Float,

    scale: Float,

    onPositionXChange: (Float) -> Unit,
    onPositionYChange: (Float) -> Unit,
    onPositionZChange: (Float) -> Unit,

    onRotationXChange: (Float) -> Unit,
    onRotationYChange: (Float) -> Unit,
    onRotationZChange: (Float) -> Unit,

    onScaleChange: (Float) -> Unit,

    onReset: () -> Unit,

    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "3D Model Transform Controller",
            style = androidx.compose.material3.MaterialTheme.typography.headlineSmall
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(text = "Model: Duck.glb")

        Spacer(modifier = Modifier.height(12.dp))

        when {
            isModelLoaded -> {
                Text(text = "Model loaded")
            }

            loadError != null -> {
                Text(text = "Model loading failed: $loadError")
            }

            else -> {
                Text(text = "Loading 3D model...")
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        Divider()

        // Position
        Text(
            text = "Position",
            style = androidx.compose.material3.MaterialTheme.typography.titleLarge
        )

        TransformSlider(
            label = "X",
            value = positionX,
            valueRange = -2f..2f,
            onValueChange = onPositionXChange
        )

        TransformSlider(
            label = "Y",
            value = positionY,
            valueRange = -2f..2f,
            onValueChange = onPositionYChange
        )

        TransformSlider(
            label = "Z",
            value = positionZ,
            valueRange = -2f..2f,
            onValueChange = onPositionZChange
        )

        Spacer(modifier = Modifier.height(12.dp))
        Divider()

        // Rotation
        Text(
            text = "Rotation",
            style = androidx.compose.material3.MaterialTheme.typography.titleLarge
        )

        TransformSlider(
            label = "X",
            value = rotationX,
            valueRange = -180f..180f,
            onValueChange = onRotationXChange
        )

        TransformSlider(
            label = "Y",
            value = rotationY,
            valueRange = -180f..180f,
            onValueChange = onRotationYChange
        )

        TransformSlider(
            label = "Z",
            value = rotationZ,
            valueRange = -180f..180f,
            onValueChange = onRotationZChange
        )

        Spacer(modifier = Modifier.height(12.dp))
        Divider()

        // Scale
        Text(
            text = "Scale",
            style = androidx.compose.material3.MaterialTheme.typography.titleLarge
        )

        TransformSlider(
            label = "Uniform",
            value = scale,
            valueRange = 0.1f..2f,
            onValueChange = onScaleChange
        )

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = onReset,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = "Reset Transform")
        }
    }
}

@Composable
fun TransformSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label)

            Text(
                text = String.format("%.2f", value)
            )
        }

        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange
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
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.padding(48.dp)
            ) {
                Text(
                    text = "3D Model Transform Controller"
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Switch to Full Space to use the 3D model controls."
                )
            }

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
            ),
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
            ),
        )
    }
}

@PreviewLightDark
@Composable
fun My2dContentPreview() {
    OnePlanetAndroidXRSample261205ModelTransformTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261205ModelTransformTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261205ModelTransformTheme {
        HomeSpaceIconButton(onClick = {})
    }
}
