
package com.example.oneplanetandroidxrsample261209planarembeddedsubspace

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.xr.compose.spatial.PlanarEmbeddedSubspace
import androidx.xr.compose.spatial.Subspace
import androidx.xr.compose.subspace.SpatialGltfModel
import androidx.xr.compose.subspace.SpatialGltfModelSource
import androidx.xr.compose.subspace.SpatialGltfModelState
import androidx.xr.compose.subspace.rememberSpatialGltfModelState
import androidx.xr.compose.subspace.SpatialPanel
import androidx.xr.compose.subspace.layout.SubspaceModifier
import androidx.xr.compose.subspace.layout.height
import androidx.xr.compose.subspace.layout.movable
import androidx.xr.compose.subspace.layout.offset
import androidx.xr.compose.subspace.layout.size
import androidx.xr.compose.subspace.layout.width
import androidx.xr.compose.platform.requestFullSpace
import androidx.xr.compose.platform.requestHomeSpace
import java.nio.file.Paths
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                ShowroomRoot()
            }
        }
    }
}

private enum class ModelPlacement {
    Independent,
    Embedded
}

@Composable
private fun ShowroomRoot() {

    val spatialCapabilities =
        androidx.xr.compose.platform.LocalSpatialCapabilities.current

    if (spatialCapabilities.isSpatialUiEnabled) {
        SpatialShowroom()
    } else {
        HomeSpaceEntry()
    }
}

/**
 * Home Space表示
 */
@Composable
private fun HomeSpaceEntry() {

    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val coroutineScope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101820)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = "SPATIAL SHOWROOM",
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "空間型3Dショールーム",
                color = Color(0xFFB8C5D1),
                fontSize = 18.sp
            )

            Button(
                onClick = {
                    activity?.let {
                        coroutineScope.launch {
                            it.requestFullSpace()
                        }
                    }
                }
            ) {
                Text("空間モードへ")
            }
        }
    }
}

/**
 * 空間型3Dショールーム
 */
@Composable
private fun SpatialShowroom() {

    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val coroutineScope = rememberCoroutineScope()

    // assets/models/avocado.glb を読み込む
    val modelState = rememberSpatialGltfModelState(
        source = SpatialGltfModelSource.fromPath(
            Paths.get("models", "Avocado.glb")
        )
    )

    var placement by remember {
        mutableStateOf(ModelPlacement.Independent)
    }

    // メインのショールームパネル
    Subspace {
        SpatialPanel(
            modifier = SubspaceModifier
                .width(1280.dp)
                .height(800.dp)
                .movable()
        ) {
            ShowroomPanelContent(
                placement = placement,
                onPlacementChanged = {
                    placement = it
                },
                modelState = modelState,
                onHomeSpace = {
                    activity?.let {
                        coroutineScope.launch {
                            it.requestHomeSpace()
                        }
                    }
                }
            )
        }
    }

    // 独立配置モード
    // メインパネルとは独立したSubspaceにモデルを配置する
    if (placement == ModelPlacement.Independent) {
        Subspace {
            SpatialGltfModel(
                state = modelState,
                modifier = SubspaceModifier
                    .size(440.dp)
                    .offset(
                        x = 280.dp,
                        y = -280.dp,
                        z = 130.dp
                    )
            )
        }
    }
}

/**
 * ショールームのパネルコンテンツ
 */
@Composable
private fun ShowroomPanelContent(
    placement: ModelPlacement,
    onPlacementChanged: (ModelPlacement) -> Unit,
    modelState: SpatialGltfModelState,
    onHomeSpace: () -> Unit
) {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101820))
            .padding(32.dp)
    ) {

        // ヘッダー
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "ONEPLANET",
                    color = Color(0xFF8DA9C4),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(5.dp))

                Text(
                    text = "SPATIAL SHOWROOM",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = onHomeSpace
            ) {
                Text("Home Space")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // 配置方式の切り替え
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    onPlacementChanged(ModelPlacement.Independent)
                },
                enabled = placement != ModelPlacement.Independent
            ) {
                Text("独立配置")
            }

            Button(
                onClick = {
                    onPlacementChanged(ModelPlacement.Embedded)
                },
                enabled = placement != ModelPlacement.Embedded
            ) {
                Text("パネル内に埋め込む")
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 商品情報と展示領域
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {

            ProductInformation(
                modifier = Modifier
                    .weight(0.38f)
                    .fillMaxHeight()
            )

            Spacer(modifier = Modifier.width(24.dp))

            Column(
                modifier = Modifier
                    .weight(0.62f)
                    .fillMaxHeight()
            ) {

                Text(
                    text = "3D PRODUCT DISPLAY",
                    color = Color(0xFF8DA9C4),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(
                            color = Color(0xFF1B2936),
                            shape = RoundedCornerShape(20.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {

                    if (placement == ModelPlacement.Embedded) {

                        PlanarEmbeddedSubspace(
                            modifier = SubspaceModifier.offset(
                                z = 180.dp
                            )
                        ) {
                            SpatialGltfModel(
                                state = modelState,
                                modifier = SubspaceModifier
                                    .size(440.dp)
                                    .offset(
                                        x = 0.dp,
                                        y = -150.dp,
                                        z = -100.dp
                                    )
                                
                            )
                        }

                    } else {
                        // 独立配置時の説明表示
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "3D MODEL",
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                text = "商品モデルはパネル外の独立した空間にあります。",
                                color = Color(0xFFB8C5D1),
                                fontSize = 15.sp
                            )

                            Text(
                                text = "メインパネルを移動してもモデルは追従しません。",
                                color = Color(0xFF8DA9C4),
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = when (placement) {
                ModelPlacement.Independent ->
                    "独立配置：商品モデルはメインパネルとは別のSubspaceに配置されています。"

                ModelPlacement.Embedded ->
                    "埋め込み配置：商品モデルはPlanarEmbeddedSubspaceを通じてパネルに配置されています。"
            },
            color = Color(0xFFB8C5D1),
            fontSize = 14.sp
        )
    }
}

/**
 * 商品情報
 */
@Composable
private fun ProductInformation(
    modifier: Modifier = Modifier
) {

    Column(
        modifier = modifier
            .background(
                color = Color(0xFF1B2936),
                shape = RoundedCornerShape(20.dp)
            )
            .padding(24.dp)
    ) {

        Text(
            text = "FEATURED OBJECT",
            color = Color(0xFF8DA9C4),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "Avocado",
            color = Color.White,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "3D Natural Object",
            color = Color(0xFFB8C5D1),
            fontSize = 17.sp
        )

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = "PRODUCT DETAILS",
            color = Color(0xFF8DA9C4),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(12.dp))

        ProductDetailRow(
            label = "FORMAT",
            value = "glTF 2.0 / GLB"
        )

        ProductDetailRow(
            label = "MODEL",
            value = "Avocado"
        )

        ProductDetailRow(
            label = "SOURCE",
            value = "Khronos Sample Assets"
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "空間内に配置した3D商品を、立体的に鑑賞できます。",
            color = Color(0xFFB8C5D1),
            fontSize = 14.sp
        )

        Spacer(modifier = Modifier.weight(1f))

        Text(
            text = "DRAG THE PANEL TO MOVE",
            color = Color(0xFF8DA9C4),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ProductDetailRow(
    label: String,
    value: String
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = Color(0xFF8DA9C4),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(3.dp))

        Text(
            text = value,
            color = Color.White,
            fontSize = 13.sp
        )
    }
}
