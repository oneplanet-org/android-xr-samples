
package com.example.oneplanetandroidxrsample261222dynamicmesh

import android.os.Bundle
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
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
import androidx.xr.runtime.SpatialApiVersionHelper
import androidx.xr.runtime.math.BoundingBox
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Vector3
import androidx.xr.runtime.math.Vector4
import androidx.xr.scenecore.AlphaMode
import androidx.xr.scenecore.ByteBufferRegion
import androidx.xr.scenecore.CustomMesh
import androidx.xr.scenecore.KhronosUnlitMaterial
import androidx.xr.scenecore.MeshBuffer
import androidx.xr.scenecore.MeshEntity
import androidx.xr.scenecore.MeshSubset
import androidx.xr.scenecore.MeshSubsetTopology
import androidx.xr.scenecore.Texture
import androidx.xr.scenecore.TextureSampler
import androidx.xr.scenecore.VertexAttribute
import androidx.xr.scenecore.VertexAttributeType
import androidx.xr.scenecore.VertexLayout
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261222dynamicmesh.ui.theme.OnePlanetAndroidXRSample261222DynamicMeshTheme
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Paths
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ----------------------------------------------------
// Constants
// ----------------------------------------------------

private const val GRID_SIZE = 10
private const val VERTEX_COUNT = GRID_SIZE * GRID_SIZE

// Each cell is drawn twice (front and back winding).
// 81 cells * 4 triangles * 3 indices = 972.
private const val INDEX_COUNT = (GRID_SIZE - 1) * (GRID_SIZE - 1) * 12

// POSITION (FLOAT3, 12 bytes)
// + TEXCOORD_0 (FLOAT2, 8 bytes)
// + COLOR (UBYTE4_NORM, 4 bytes) = 24 bytes.
private const val VERTEX_STRIDE_BYTES =
    3 * Float.SIZE_BYTES + 2 * Float.SIZE_BYTES + 4

// Relative to app/src/main/assets/
private const val TEXTURE_ASSET_PATH = "textures/image.jpg"

private const val PLANE_SIZE = 0.6f

// Slider ranges / defaults
private const val WAVE_AMPLITUDE = 0.15f
private const val MAX_WAVE_AMPLITUDE = 0.25f
private const val WAVE_SPEED_RAD_PER_SEC = 3.0f
private const val MAX_WAVE_SPEED = 8.0f
private const val DEFAULT_WAVE_COUNT = 1f
private const val MAX_WAVE_COUNT = 4f

// Plane tilt angle
private const val TILT_DEGREES = 55.0

// MeshBuffer.createDynamic requires Spatial API V4.
private const val REQUIRED_SPATIAL_API_VERSION = 4

// ----------------------------------------------------
// Activity
// ----------------------------------------------------

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261222DynamicMeshTheme {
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

// ----------------------------------------------------
// Spatial content
// ----------------------------------------------------

@Composable
fun MySpatialContent(onRequestHomeSpace: () -> Unit) {

    val session = LocalSession.current

    val controllerState = remember(session) {
        mutableStateOf<DynamicMeshController?>(null)
    }

    val playingState = remember(session) {
        mutableStateOf(false)
    }

    val amplitudeState = remember(session) {
        mutableStateOf(WAVE_AMPLITUDE)
    }

    val speedState = remember(session) {
        mutableStateOf(WAVE_SPEED_RAD_PER_SEC)
    }

    val wavesState = remember(session) {
        mutableStateOf(DEFAULT_WAVE_COUNT)
    }

    val statusState = remember(session) {
        mutableStateOf("Dynamic Meshを初期化しています")
    }

    // Initialize the scene.
    // KhronosUnlitMaterial.create() and Texture.create() are suspend functions.
    LaunchedEffect(session) {

        if (session == null) {
            statusState.value = "XR Sessionが利用できません"
            return@LaunchedEffect
        }

        if (SpatialApiVersionHelper.spatialApiVersion <
            REQUIRED_SPATIAL_API_VERSION
        ) {
            statusState.value =
                "Spatial API V4以上の実行環境が必要です（現在: V${SpatialApiVersionHelper.spatialApiVersion}）"
            return@LaunchedEffect
        }

        try {
            val controller = MeshSceneHolder.getOrCreate(session)
            controllerState.value = controller

            statusState.value =
                "初期化完了：左=固定メッシュ / 右=動的メッシュ（テクスチャ付き）"

        } catch (e: Exception) {
            statusState.value = "初期化エラー: ${e.message}"
        }
    }

    // Animation loop.
    // MeshBuffer.updateVertexData is called on the main thread.
    LaunchedEffect(controllerState.value) {

        val controller = controllerState.value
            ?: return@LaunchedEffect

        var phase = 0f
        var lastNanos = withFrameNanos { it }

        var lastAmplitude = Float.NaN
        var lastPhase = Float.NaN
        var lastWaves = Float.NaN

        try {
            while (true) {

                withFrameNanos { nowNanos ->

                    val dt =
                        (nowNanos - lastNanos) / 1_000_000_000f

                    lastNanos = nowNanos

                    if (playingState.value) {
                        phase += dt * speedState.value
                    }

                    val amplitude = amplitudeState.value
                    val waves = wavesState.value

                    if (
                        amplitude != lastAmplitude ||
                        phase != lastPhase ||
                        waves != lastWaves
                    ) {
                        controller.updateWave(
                            amplitude,
                            phase,
                            waves
                        )

                        lastAmplitude = amplitude
                        lastPhase = phase
                        lastWaves = waves
                    }
                }
            }

        } catch (e: Exception) {

            if (e is kotlinx.coroutines.CancellationException) {
                throw e
            }

            statusState.value = "更新エラー: ${e.message}"
            playingState.value = false
        }
    }

    SpatialPanel(
        SubspaceModifier
            .width(900.dp)
            .height(720.dp)
            .resizable()
            .movable()
    ) {
        Surface {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(48.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {

                Text("Dynamic Mesh Sample")

                Text(
                    "10 x 10 grid / 100 vertices / 162 triangles (両面描画のため内部は324)"
                )

                Text(
                    "左: 更新しない固定メッシュ　右: 頂点を更新する動的メッシュ（同じテクスチャを使用）"
                )

                Button(
                    enabled = controllerState.value != null,
                    onClick = {
                        val next = !playingState.value

                        playingState.value = next

                        statusState.value =
                            if (next) {
                                "波をアニメーション中"
                            } else {
                                "一時停止"
                            }
                    }
                ) {
                    Text(
                        if (playingState.value) {
                            "一時停止"
                        } else {
                            "再生"
                        }
                    )
                }

                // Amplitude slider
                Text(
                    "振幅: ${"%.2f".format(amplitudeState.value)} m"
                )

                Slider(
                    value = amplitudeState.value,
                    onValueChange = {
                        amplitudeState.value = it
                    },
                    valueRange = 0f..MAX_WAVE_AMPLITUDE,
                    enabled = controllerState.value != null
                )

                // Speed slider
                Text(
                    "速さ: ${"%.1f".format(speedState.value)} rad/s"
                )

                Slider(
                    value = speedState.value,
                    onValueChange = {
                        speedState.value = it
                    },
                    valueRange = 0f..MAX_WAVE_SPEED,
                    enabled = controllerState.value != null
                )

                // Wave count slider
                Text(
                    "波の数: ${wavesState.value.toInt()}"
                )

                Slider(
                    value = wavesState.value,
                    onValueChange = {
                        wavesState.value = it.toInt().toFloat()
                    },
                    valueRange = 1f..MAX_WAVE_COUNT,
                    steps = 2,
                    enabled = controllerState.value != null
                )

                Text(statusState.value)

                Orbiter(
                    anchorPoint = OrbiterAnchorPoint.TopEnd,
                    offset = DpVolumeOffset(y = 20.dp),
                    shape = SpatialRoundedCornerShape(
                        CornerSize(28.dp)
                    )
                ) {
                    HomeSpaceIconButton(
                        onClick = onRequestHomeSpace,
                        modifier = Modifier.size(56.dp)
                    )
                }
            }
        }
    }
}

// ----------------------------------------------------
// Scene holder
// ----------------------------------------------------

// Reuse the scene for the same Session.
// This prevents duplicate entities when switching spaces.

private object MeshSceneHolder {

    private var cachedSession: Session? = null
    private var cachedController: DynamicMeshController? = null

    suspend fun getOrCreate(
        session: Session
    ): DynamicMeshController {

        val existing = cachedController

        if (
            existing != null &&
            cachedSession === session
        ) {
            return existing
        }

        val created = createDynamicMeshScene(session)

        cachedSession = session
        cachedController = created

        return created
    }
}

// ----------------------------------------------------
// Mesh creation
// ----------------------------------------------------

private suspend fun createDynamicMeshScene(
    session: Session
): DynamicMeshController {

    // Vertex layout:
    // POSITION (FLOAT3)
    // TEXCOORD_0 (FLOAT2)
    // COLOR (UBYTE4_NORM)

    val vertexLayout = VertexLayout.Builder()
        .addAttribute(
            VertexAttribute.POSITION,
            VertexAttributeType.FLOAT3
        )
        .addAttribute(
            VertexAttribute.UV0,
            VertexAttributeType.FLOAT2
        )
        .addAttribute(
            VertexAttribute.COLOR,
            VertexAttributeType.UBYTE4_NORM
        )
        .build()

    // Bounding box for culling.
    val half = PLANE_SIZE / 2f + MAX_WAVE_AMPLITUDE

    val bounds = BoundingBox.fromMinMax(
        Vector3(-half, -half, -half),
        Vector3(half, half, half)
    )

    // LEFT: static mesh.
    val staticMesh = CustomMesh.BuilderFromMeshData(
        session,
        vertexLayout
    )
        .addVertexData(createVertexRegion(0f))
        .setIndexData(createIndexRegion())
        .addSubset(
            MeshSubset(
                MeshSubsetTopology.TRIANGLES,
                0,
                INDEX_COUNT
            )
        )
        .setBounds(bounds)
        .build()

    // RIGHT: dynamic mesh.
    val dynamicMesh = CustomMesh.BuilderFromMeshData(
        session,
        vertexLayout,
        maxVertices = VERTEX_COUNT,
        maxIndices = INDEX_COUNT
    )
        .addVertexData(createVertexRegion(0f))
        .setIndexData(createIndexRegion())
        .addSubset(
            MeshSubset(
                MeshSubsetTopology.TRIANGLES,
                0,
                INDEX_COUNT
            )
        )
        .setBounds(bounds)
        .build()

    // Load texture from app/src/main/assets/.
    val texture = Texture.create(
        session,
        Paths.get(TEXTURE_ASSET_PATH)
    )

    val white = Vector4(1f, 1f, 1f, 1f)

    // Static mesh material.
    val staticMaterial = KhronosUnlitMaterial.create(
        session,
        AlphaMode.OPAQUE
    )

    staticMaterial.setBaseColorFactor(white)
    staticMaterial.setBaseColorTexture(
        texture,
        TextureSampler()
    )

    // Dynamic mesh material.
    val dynamicMaterial = KhronosUnlitMaterial.create(
        session,
        AlphaMode.OPAQUE
    )

    dynamicMaterial.setBaseColorFactor(white)
    dynamicMaterial.setBaseColorTexture(
        texture,
        TextureSampler()
    )

    // LEFT: static mesh entity.
    val staticEntity = MeshEntity.create(
        session = session,
        mesh = staticMesh,
        materials = listOf(staticMaterial),
        pose = Pose(
            Vector3(-0.4f, -0.45f, -0.5f)
        ),
        parent = session.scene.activitySpace
    )

    // RIGHT: dynamic mesh entity.
    val dynamicEntity = MeshEntity.create(
        session = session,
        mesh = dynamicMesh,
        materials = listOf(dynamicMaterial),
        pose = Pose(
            Vector3(0.4f, -0.45f, -0.5f)
        ),
        parent = session.scene.activitySpace
    )

    return DynamicMeshController(
        meshBuffer = dynamicMesh.meshBuffer,
        entities = listOf(
            staticEntity,
            dynamicEntity
        ),
        texture = texture
    )
}

// ----------------------------------------------------
// Controller
// ----------------------------------------------------

private class DynamicMeshController(
    private val meshBuffer: MeshBuffer,

    // Keep entities referenced.
    @Suppress("unused")
    private val entities: List<MeshEntity>,

    // Keep texture referenced.
    @Suppress("unused")
    private val texture: Texture
) {

    /**
     * Rewrite all 100 vertices.
     *
     * bufferIndex = 0
     * One interleaved vertex buffer.
     *
     * Index data does not change.
     */
    fun updateWave(
        amplitude: Float,
        phase: Float,
        waves: Float
    ) {

        meshBuffer.updateVertexData(
            bufferIndex = 0,
            vertexData = createVertexRegion(
                amplitude,
                phase,
                waves
            ),
            offsetInBytes = 0
        )
    }
}

// ----------------------------------------------------
// Vertex / index data
// ----------------------------------------------------

/**
 * 10 x 10 grid on a tilted plane.
 *
 * Position:
 * x * right + w * up + d * normal
 *
 * d = amplitude * sin(2*pi*waves*u - phase)
 *             * cos(2*pi*v)
 */
private fun createVertexRegion(
    amplitude: Float,
    phase: Float = 0f,
    waves: Float = DEFAULT_WAVE_COUNT
): ByteBufferRegion {

    val buffer = ByteBuffer
        .allocateDirect(
            VERTEX_COUNT * VERTEX_STRIDE_BYTES
        )
        .order(ByteOrder.nativeOrder())

    val tilt = Math.toRadians(TILT_DEGREES)

    val sinT = sin(tilt).toFloat()
    val cosT = cos(tilt).toFloat()

    for (row in 0 until GRID_SIZE) {

        for (col in 0 until GRID_SIZE) {

            val u =
                col.toFloat() / (GRID_SIZE - 1)

            val v =
                row.toFloat() / (GRID_SIZE - 1)

            val x = (u - 0.5f) * PLANE_SIZE
            val w = (v - 0.5f) * PLANE_SIZE

            // Traveling wave.
            val d = amplitude *
                    sin(
                        2.0 * PI * waves * u - phase
                    ).toFloat() *
                    cos(
                        2.0 * PI * v
                    ).toFloat()

            // POSITION
            val px = x
            val py = w * cosT + d * sinT
            val pz = -w * sinT + d * cosT

            buffer.putFloat(px)
            buffer.putFloat(py)
            buffer.putFloat(pz)

            // TEXCOORD_0
            buffer.putFloat(u)
            buffer.putFloat(1f - v)

            // COLOR
            val heightRatio =
                if (amplitude > 0f) {
                    (d / amplitude + 1f) / 2f
                } else {
                    0.5f
                }

            var brightness =
                0.6f + 0.4f * heightRatio

            if ((row + col) % 2 == 0) {
                brightness *= 0.88f
            }

            val c = (
                    brightness.coerceIn(0f, 1f) * 255f
                    ).toInt()

            buffer.put(c.toByte())       // R
            buffer.put(c.toByte())       // G
            buffer.put(c.toByte())       // B
            buffer.put(255.toByte())     // A
        }
    }

    buffer.flip()

    return ByteBufferRegion(
        buffer,
        0,
        buffer.remaining()
    )
}

/**
 * 32-bit unsigned indices.
 *
 * Two triangles per cell facing the plane normal,
 * plus two triangles with reversed winding.
 */
private fun createIndexRegion(): ByteBufferRegion {

    val buffer = ByteBuffer
        .allocateDirect(
            INDEX_COUNT * Int.SIZE_BYTES
        )
        .order(ByteOrder.nativeOrder())

    for (row in 0 until GRID_SIZE - 1) {

        for (col in 0 until GRID_SIZE - 1) {

            val a = row * GRID_SIZE + col
            val b = a + 1
            val c = a + GRID_SIZE
            val d = c + 1

            // Front
            buffer.putInt(a)
            buffer.putInt(b)
            buffer.putInt(c)

            buffer.putInt(b)
            buffer.putInt(d)
            buffer.putInt(c)

            // Back
            buffer.putInt(a)
            buffer.putInt(c)
            buffer.putInt(b)

            buffer.putInt(b)
            buffer.putInt(c)
            buffer.putInt(d)
        }
    }

    buffer.flip()

    return ByteBufferRegion(
        buffer,
        0,
        buffer.remaining()
    )
}

// ----------------------------------------------------
// 2D content
// ----------------------------------------------------

@Composable
fun My2DContent(onRequestFullSpace: () -> Unit) {

    Surface {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween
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
        modifier = modifier
    )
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

// ----------------------------------------------------
// Previews
// ----------------------------------------------------

@PreviewLightDark
@Composable
fun My2dContentPreview() {

    OnePlanetAndroidXRSample261222DynamicMeshTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {

    OnePlanetAndroidXRSample261222DynamicMeshTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {

    OnePlanetAndroidXRSample261222DynamicMeshTheme {
        HomeSpaceIconButton(onClick = {})
    }
}
