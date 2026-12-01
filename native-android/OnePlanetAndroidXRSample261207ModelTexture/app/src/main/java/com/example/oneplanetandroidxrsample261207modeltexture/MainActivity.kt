package com.example.oneplanetandroidxrsample261207modeltexture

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
import androidx.xr.scenecore.AlphaMode
import androidx.xr.scenecore.GltfModel
import androidx.xr.scenecore.GltfModelEntity
import androidx.xr.scenecore.KhronosPbrMaterial
import androidx.xr.scenecore.Texture
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261207modeltexture.ui.theme.OnePlanetAndroidXRSample261207ModelTextureTheme
import java.nio.file.Paths

private data class TextureOption(
    val name: String,
    val assetPath: String
)

private val textureOptions = listOf(
    TextureOption(
        name = "木目",
        assetPath = "textures/wood.png"
    ),
    TextureOption(
        name = "石目",
        assetPath = "textures/stone.png"
    ),
    TextureOption(
        name = "チェック",
        assetPath = "textures/checker.png"
    )
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261207ModelTextureTheme {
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

    var meshNode by remember(session) {
        mutableStateOf<androidx.xr.scenecore.GltfModelNode?>(null)
    }

    var pbrMaterial by remember(session) {
        mutableStateOf<KhronosPbrMaterial?>(null)
    }

    var loadedTextures by remember(session) {
        mutableStateOf<Map<String, Texture>>(emptyMap())
    }

    var selectedTexture by remember(session) {
        mutableStateOf(textureOptions.first().name)
    }

    var isTextureApplied by remember(session) {
        mutableStateOf(false)
    }

    var hasMaterialOverride by remember(session) {
        mutableStateOf(false)
    }

    var modelStatus by remember(session) {
        mutableStateOf("3Dモデルを読み込み中...")
    }

    var textureStatus by remember(session) {
        mutableStateOf("テクスチャを読み込み中...")
    }

    // GLBモデル、PBRマテリアル、PNGテクスチャを読み込む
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

            gltfModel = model
            gltfEntity = entity

            val node = entity.nodes.firstOrNull {
                it.index == 1
            }

            if (node == null) {
                modelStatus = "メッシュノードを取得できません"
                return@LaunchedEffect
            }

            meshNode = node
            modelStatus = "Box.glb の読み込みが完了しました"

            val material = KhronosPbrMaterial.create(
                session = session,
                alphaMode = AlphaMode.OPAQUE
            )

            pbrMaterial = material

            val textures = mutableMapOf<String, Texture>()

            for (option in textureOptions) {
                textures[option.name] = Texture.create(
                    session = session,
                    path = Paths.get(option.assetPath)
                )
            }

            loadedTextures = textures
            textureStatus = "3種類のテクスチャを読み込みました"

        } catch (exception: Exception) {
            val message = exception.message
                ?: exception.javaClass.simpleName

            modelStatus = "読み込みエラー: $message"
            textureStatus = "テクスチャを読み込めませんでした"
        }
    }

    // 選択されたテクスチャをマテリアルに適用
    LaunchedEffect(
        meshNode,
        pbrMaterial,
        loadedTextures,
        selectedTexture,
        isTextureApplied
    ) {
        val node = meshNode ?: return@LaunchedEffect
        val material = pbrMaterial ?: return@LaunchedEffect

        if (isTextureApplied) {
            val texture = loadedTextures[selectedTexture]
                ?: return@LaunchedEffect

            material.setBaseColorTexture(texture)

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

    val canApplyTexture =
        meshNode != null &&
                pbrMaterial != null &&
                loadedTextures.isNotEmpty()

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
                textureStatus = textureStatus,
                selectedTexture = selectedTexture,
                canApplyTexture = canApplyTexture,
                isTextureApplied = isTextureApplied,
                onSelectTexture = {
                    selectedTexture = it
                    isTextureApplied = true
                },
                onResetTexture = {
                    isTextureApplied = false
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
    textureStatus: String = "",
    selectedTexture: String = "",
    canApplyTexture: Boolean = false,
    isTextureApplied: Boolean = false,
    onSelectTexture: (String) -> Unit = {},
    onResetTexture: () -> Unit = {}
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "3Dモデルのテクスチャ変更"
        )

        Text(
            text = modelStatus
        )

        Text(
            text = textureStatus
        )

        Spacer(
            modifier = Modifier.height(8.dp)
        )

        Text(
            text = "テクスチャを選択"
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    onSelectTexture("木目")
                },
                enabled = canApplyTexture
            ) {
                Text("木目")
            }

            Button(
                onClick = {
                    onSelectTexture("石目")
                },
                enabled = canApplyTexture
            ) {
                Text("石目")
            }

            Button(
                onClick = {
                    onSelectTexture("チェック")
                },
                enabled = canApplyTexture
            ) {
                Text("チェック")
            }
        }

        Spacer(
            modifier = Modifier.height(8.dp)
        )

        Text(
            text = "選択中: $selectedTexture"
        )

        Button(
            onClick = onResetTexture,
            enabled = canApplyTexture && isTextureApplied
        ) {
            Text("元のマテリアルに戻す")
        }

        Text(
            text = if (isTextureApplied) {
                "カスタムテクスチャを適用中"
            } else {
                "モデル本来のマテリアルを表示中"
            }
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
    OnePlanetAndroidXRSample261207ModelTextureTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261207ModelTextureTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261207ModelTextureTheme {
        HomeSpaceIconButton(onClick = {})
    }
}