
package com.example.oneplanetandroidxrsample261206modelmaterial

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
import androidx.xr.runtime.math.Vector4
import androidx.xr.scenecore.AlphaMode
import androidx.xr.scenecore.GltfModel
import androidx.xr.scenecore.GltfModelEntity
import androidx.xr.scenecore.KhronosPbrMaterial
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261206modelmaterial.ui.theme.OnePlanetAndroidXRSample261206ModelMaterialTheme
import java.nio.file.Paths

private data class MaterialColor(
    val name: String,
    val red: Float,
    val green: Float,
    val blue: Float,
    val alpha: Float = 1.0f
)

private val redColor = MaterialColor(
    name = "赤",
    red = 1.0f,
    green = 0.0f,
    blue = 0.0f
)

private val blueColor = MaterialColor(
    name = "青",
    red = 0.0f,
    green = 0.15f,
    blue = 1.0f
)

private val greenColor = MaterialColor(
    name = "緑",
    red = 0.0f,
    green = 1.0f,
    blue = 0.1f
)

private val yellowColor = MaterialColor(
    name = "黄",
    red = 1.0f,
    green = 0.65f,
    blue = 0.0f
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261206ModelMaterialTheme {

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
    val session = LocalSession.current ?: return

    var gltfModel by remember(session) {
        mutableStateOf<GltfModel?>(null)
    }

    var gltfEntity by remember(session) {
        mutableStateOf<GltfModelEntity?>(null)
    }

    var loadError by remember(session) {
        mutableStateOf<String?>(null)
    }

    // GLBモデルの読み込み
    LaunchedEffect(session) {

        try {

            val model = GltfModel.create(
                session = session,
                path = Paths.get("models", "Fox.glb")
            )

            // モデルの初期位置は原点にする。
            // 実際の右方向への配置はSceneCoreEntityのabsoluteOffsetで行う。
            val entity = GltfModelEntity.create(
                session,
                model,
                Pose(
                    Vector3(0.0f, 0.0f, 0.0f),
                    Quaternion.Identity
                )
            )

            entity.setScale(0.005f)

            gltfModel = model
            gltfEntity = entity

        } catch (exception: Exception) {

            loadError = exception.message
                ?: exception.javaClass.simpleName
        }
    }

    // Fox.glbのノードを取得
    val meshNode = remember(gltfEntity) {

        gltfEntity
            ?.nodes
            ?.firstOrNull { it.index == 1 }
    }

    // マテリアル変更用の状態
    var pbrMaterial by remember(session) {
        mutableStateOf<KhronosPbrMaterial?>(null)
    }

    var selectedColor by remember(session) {
        mutableStateOf(blueColor)
    }

    var metallic by remember(session) {
        mutableStateOf(0.8f)
    }

    var roughness by remember(session) {
        mutableStateOf(0.2f)
    }

    var isMaterialOverrideEnabled by remember(session) {
        mutableStateOf(false)
    }

    var hasMaterialOverride by remember(meshNode) {
        mutableStateOf(false)
    }

    // PBRマテリアルの生成
    LaunchedEffect(session) {

        pbrMaterial = KhronosPbrMaterial.create(
            session = session,
            alphaMode = AlphaMode.OPAQUE
        )
    }

    // マテリアルの適用・解除
    LaunchedEffect(
        meshNode,
        pbrMaterial,
        isMaterialOverrideEnabled,
        selectedColor,
        metallic,
        roughness
    ) {

        val node = meshNode ?: return@LaunchedEffect
        val material = pbrMaterial ?: return@LaunchedEffect

        if (isMaterialOverrideEnabled) {

            material.setBaseColorFactor(
                Vector4(
                    x = selectedColor.red,
                    y = selectedColor.green,
                    z = selectedColor.blue,
                    w = selectedColor.alpha
                )
            )

            material.setMetallicFactor(metallic)
            material.setRoughnessFactor(roughness)

            node.setMaterialOverride(
                material = material,
                primitiveIndex = 0
            )

            hasMaterialOverride = true

        } else {

            if (hasMaterialOverride) {

                node.clearMaterialOverride(
                    primitiveIndex = 0
                )

                hasMaterialOverride = false
            }
        }
    }

    val modelStatus = when {

        loadError != null ->
            "モデル読み込みエラー: $loadError"

        gltfModel == null ->
            "Fox.glb を読み込み中..."

        meshNode == null ->
            "メッシュノードを取得できません"

        else ->
            "Fox.glb の読み込みが完了しました"
    }

    val canEditMaterial =
        gltfModel != null &&
                meshNode != null &&
                pbrMaterial != null

    // マテリアル操作パネル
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

                canEditMaterial = canEditMaterial,

                selectedColor = selectedColor,

                onColorSelected = {
                    selectedColor = it
                    isMaterialOverrideEnabled = true
                },

                metallic = metallic,

                onMetallicChanged = {
                    metallic = it
                    isMaterialOverrideEnabled = true
                },

                roughness = roughness,

                onRoughnessChanged = {
                    roughness = it
                    isMaterialOverrideEnabled = true
                },

                isMaterialOverrideEnabled =
                    isMaterialOverrideEnabled,

                onResetMaterial = {
                    isMaterialOverrideEnabled = false
                }
            )
        }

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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            // 空間モード切り替えボタン
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {

                Button(
                    onClick = onRequestFullSpace
                ) {
                    Text("空間モードへ")
                }
            }

            MainContent(
                modifier = Modifier.padding(16.dp),
                modelStatus = "空間モードに切り替えてください",
                canEditMaterial = false
            )
        }
    }
}

// マテリアル操作UI
@Composable
private fun MainContent(
    modifier: Modifier = Modifier,
    modelStatus: String = "",
    canEditMaterial: Boolean = false,
    selectedColor: MaterialColor = blueColor,
    onColorSelected: (MaterialColor) -> Unit = {},
    metallic: Float = 0.8f,
    onMetallicChanged: (Float) -> Unit = {},
    roughness: Float = 0.2f,
    onRoughnessChanged: (Float) -> Unit = {},
    isMaterialOverrideEnabled: Boolean = false,
    onResetMaterial: () -> Unit = {}
) {

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Text(
            text = "3Dモデルのマテリアル変更"
        )

        Text(
            text = modelStatus
        )

        Spacer(
            modifier = Modifier.height(8.dp)
        )

        // Base Color
        Text(
            text = "Base Color: ${selectedColor.name}"
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            Button(
                onClick = {
                    onColorSelected(redColor)
                },
                enabled = canEditMaterial
            ) {
                Text("赤")
            }

            Button(
                onClick = {
                    onColorSelected(blueColor)
                },
                enabled = canEditMaterial
            ) {
                Text("青")
            }

            Button(
                onClick = {
                    onColorSelected(greenColor)
                },
                enabled = canEditMaterial
            ) {
                Text("緑")
            }

            Button(
                onClick = {
                    onColorSelected(yellowColor)
                },
                enabled = canEditMaterial
            ) {
                Text("黄")
            }
        }

        Spacer(
            modifier = Modifier.height(8.dp)
        )

        // Metallic
        Text(
            text = "Metallic: ${"%.2f".format(metallic)}"
        )

        Slider(
            modifier = Modifier.fillMaxWidth(),
            value = metallic,
            onValueChange = onMetallicChanged,
            valueRange = 0.0f..1.0f,
            enabled = canEditMaterial
        )

        Spacer(
            modifier = Modifier.height(8.dp)
        )

        // Roughness
        Text(
            text = "Roughness: ${"%.2f".format(roughness)}"
        )

        Slider(
            modifier = Modifier.fillMaxWidth(),
            value = roughness,
            onValueChange = onRoughnessChanged,
            valueRange = 0.0f..1.0f,
            enabled = canEditMaterial
        )

        Spacer(
            modifier = Modifier.height(16.dp)
        )

        // マテリアルを元に戻す
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Button(
                onClick = onResetMaterial,
                enabled = canEditMaterial &&
                        isMaterialOverrideEnabled
            ) {
                Text("元のマテリアルに戻す")
            }
        }

        Text(
            text = if (isMaterialOverrideEnabled) {
                "カスタムマテリアルを適用中"
            } else {
                "モデル本来のマテリアルを表示中"
            }
        )
    }
}

// Full Space切り替えボタン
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

// Home Space切り替えボタン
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

// Preview
@PreviewLightDark
@Composable
fun My2dContentPreview() {

    OnePlanetAndroidXRSample261206ModelMaterialTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {

    OnePlanetAndroidXRSample261206ModelMaterialTheme {
        FullSpaceIconButton(
            onClick = {}
        )
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {

    OnePlanetAndroidXRSample261206ModelMaterialTheme {
        HomeSpaceIconButton(
            onClick = {}
        )
    }
}
