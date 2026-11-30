
package com.example.oneplanetandroidxrsample261204modelnodestructure

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.xr.compose.subspace.SpatialGltfModel
import androidx.xr.compose.subspace.SpatialGltfModelSource
import androidx.xr.compose.subspace.SpatialGltfModelStatus
import androidx.xr.compose.subspace.SpatialPanel
import androidx.xr.compose.subspace.SpatialRow
import androidx.xr.compose.subspace.layout.SpatialRoundedCornerShape
import androidx.xr.compose.subspace.layout.SubspaceModifier
import androidx.xr.compose.subspace.layout.height
import androidx.xr.compose.subspace.layout.movable
import androidx.xr.compose.subspace.layout.resizable
import androidx.xr.compose.subspace.layout.width
import androidx.xr.compose.subspace.rememberSpatialGltfModelState
import androidx.xr.compose.unit.DpVolumeOffset
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261204modelnodestructure.ui.theme.OnePlanetAndroidXRSample261204ModelNodeStructureTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.nio.file.Paths

// ------------------------------------------------------------
// モデル定義
// ------------------------------------------------------------

private data class ModelItem(
    val id: String,
    val displayName: String,
    val fileName: String
)

private val modelItems = listOf(
    ModelItem(
        id = "truck",
        displayName = "Cesium Milk Truck",
        fileName = "CesiumMilkTruck.glb"
    ),
    ModelItem(
        id = "duck",
        displayName = "Duck",
        fileName = "Duck.glb"
    ),
    ModelItem(
        id = "fox",
        displayName = "Fox",
        fileName = "Fox.glb"
    )
)

// ------------------------------------------------------------
// GLBノード情報
// ------------------------------------------------------------

private data class GltfNodeInfo(
    val index: Int,
    val name: String?,
    val meshIndex: Int?,
    val children: List<GltfNodeInfo>
)

private data class GltfDocument(
    val nodes: List<GltfNodeInfo>,
    val rootNodes: List<GltfNodeInfo>
)

// ------------------------------------------------------------
// GLB JSONチャンク読み込み
// ------------------------------------------------------------

private fun loadGltfDocument(
    activity: ComponentActivity,
    fileName: String
): GltfDocument {

    val assetPath = "models/$fileName"

    val bytes = activity.assets.open(assetPath).use {
        it.readBytes()
    }

    val buffer = ByteBuffer.wrap(bytes)
        .order(ByteOrder.LITTLE_ENDIAN)

    require(bytes.size >= 20) {
        "GLBファイルのサイズが不正です。"
    }

    val magic = buffer.getInt(0)

    require(magic == 0x46546C67) {
        "GLBファイルではありません。"
    }

    val version = buffer.getInt(4)

    require(version == 2) {
        "glTF 2.0形式ではありません。"
    }

    val totalLength = buffer.getInt(8)

    require(totalLength <= bytes.size && totalLength >= 20) {
        "GLBファイルの長さが不正です。"
    }

    var offset = 12
    var jsonText: String? = null

    // GLBのチャンクを順番に確認する
    while (offset + 8 <= totalLength) {

        val chunkLength = buffer.getInt(offset)
        val chunkType = buffer.getInt(offset + 4)

        val dataStart = offset + 8
        val dataEnd = dataStart + chunkLength

        require(chunkLength >= 0 && dataEnd <= totalLength) {
            "GLBチャンクの範囲が不正です。"
        }

        // JSONチャンク
        if (chunkType == 0x4E4F534A) {

            jsonText = String(
                bytes,
                dataStart,
                chunkLength,
                StandardCharsets.UTF_8
            ).trimEnd('\u0000', ' ', '\n', '\r', '\t')

            break
        }

        offset = dataEnd
    }

    val json = JSONObject(
        requireNotNull(jsonText) {
            "GLB内にJSONチャンクがありません。"
        }
    )

    val jsonNodes = json.optJSONArray("nodes")
        ?: return GltfDocument(emptyList(), emptyList())

    // すべてのノード情報を配列に格納
    val rawNodes = ArrayList<GltfNodeInfo>(jsonNodes.length())

    for (index in 0 until jsonNodes.length()) {

        val node = jsonNodes.getJSONObject(index)

        val meshIndex = if (
            node.has("mesh") && !node.isNull("mesh")
        ) {
            node.getInt("mesh")
        } else {
            null
        }

        rawNodes.add(
            GltfNodeInfo(
                index = index,
                name = node.optString("name").takeIf {
                    it.isNotBlank()
                },
                meshIndex = meshIndex,
                children = emptyList()
            )
        )
    }

    // 子ノードのインデックスを取得
    val childIndices = Array(rawNodes.size) {
        mutableListOf<Int>()
    }

    val parentIndices = mutableSetOf<Int>()

    for (index in 0 until jsonNodes.length()) {

        val node = jsonNodes.getJSONObject(index)
        val children = node.optJSONArray("children")

        if (children != null) {

            for (childPosition in 0 until children.length()) {

                val childIndex = children.getInt(childPosition)

                if (childIndex in rawNodes.indices) {
                    childIndices[index].add(childIndex)
                    parentIndices.add(childIndex)
                }
            }
        }
    }

    // glTFのsceneからルートノードを取得
    val scenes = json.optJSONArray("scenes")

    val sceneIndex = json.optInt("scene", 0)

    val sceneRoots = if (
        scenes != null && sceneIndex in 0 until scenes.length()
    ) {
        scenes.getJSONObject(sceneIndex)
            .optJSONArray("nodes")
    } else {
        null
    }

    val rootIndices = mutableListOf<Int>()

    if (sceneRoots != null) {

        for (index in 0 until sceneRoots.length()) {
            rootIndices.add(sceneRoots.getInt(index))
        }

    } else {

        // sceneが取得できない場合は親を持たないノードをルートにする
        for (index in rawNodes.indices) {
            if (index !in parentIndices) {
                rootIndices.add(index)
            }
        }
    }

    // 親子関係を再帰的に構築
    fun buildNodeTree(
        index: Int,
        visited: MutableSet<Int>
    ): GltfNodeInfo {

        require(index !in visited) {
            "ノード構造に循環参照があります。"
        }

        visited.add(index)

        val source = rawNodes[index]

        val children = childIndices[index].map { childIndex ->
            buildNodeTree(childIndex, visited)
        }

        visited.remove(index)

        return source.copy(
            children = children
        )
    }

    val roots = rootIndices
        .filter { it in rawNodes.indices }
        .map { buildNodeTree(it, mutableSetOf()) }

    return GltfDocument(
        nodes = rawNodes,
        rootNodes = roots
    )
}

// ------------------------------------------------------------
// MainActivity
// ------------------------------------------------------------

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261204ModelNodeStructureTheme {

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

// ------------------------------------------------------------
// 空間UI
// ------------------------------------------------------------

@Composable
fun MySpatialContent(
    onRequestHomeSpace: () -> Unit
) {

    var selectedModel by remember {
        mutableStateOf(modelItems[0])
    }

    key(selectedModel.id) {

        // 選択中モデルのGLBを読み込む
        val modelState = rememberSpatialGltfModelState(
            source = SpatialGltfModelSource.fromPath(
                Paths.get(
                    "models",
                    selectedModel.fileName
                )
            )
        )

        SpatialRow {

            // 左側：3Dモデル
            SpatialGltfModel(
                state = modelState,
                modifier = SubspaceModifier
                    .width(600.dp)
                    .height(600.dp)
            )

            // 右側：モデル・ノード情報
            SpatialPanel(
                SubspaceModifier
                    .width(680.dp)
                    .height(800.dp)
                    .resizable()
                    .movable()
            ) {

                Surface {

                    NodeExplorerContent(
                        model = selectedModel,
                        modelState = modelState,
                        onModelSelected = {
                            selectedModel = it
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp)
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
        }
    }
}

// ------------------------------------------------------------
// ノードエクスプローラー
// ------------------------------------------------------------

@Composable
private fun NodeExplorerContent(
    model: ModelItem,
    modelState: androidx.xr.compose.subspace.SpatialGltfModelState,
    onModelSelected: (ModelItem) -> Unit,
    modifier: Modifier = Modifier
) {

    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as ComponentActivity

    var document by remember(model.id) {
        mutableStateOf<GltfDocument?>(null)
    }

    var loadError by remember(model.id) {
        mutableStateOf<String?>(null)
    }

    var selectedNodeIndex by remember(model.id) {
        mutableStateOf<Int?>(null)
    }

    var showNodeTree by remember(model.id) {
        mutableStateOf(true)
    }

    val expandedNodes = remember(model.id) {
        mutableStateMapOf<Int, Boolean>()
    }

    // GLBのJSONチャンクをバックグラウンドで解析
    LaunchedEffect(model.id) {

        document = null
        loadError = null

        try {

            document = withContext(Dispatchers.IO) {
                loadGltfDocument(
                    activity = activity,
                    fileName = model.fileName
                )
            }

        } catch (exception: Exception) {

            loadError = exception.message
                ?: "GLBファイルの解析に失敗しました。"
        }
    }

    Column(
        modifier = modifier
    ) {

        Text(
            text = "3D Model Node Explorer",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(12.dp))

        // モデル切り替え
        Text(
            text = "MODEL",
            style = MaterialTheme.typography.labelMedium
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {

            modelItems.forEach { item ->

                if (item.id == model.id) {

                    Button(
                        onClick = {
                            onModelSelected(item)
                        }
                    ) {
                        Text(item.displayName)
                    }

                } else {

                    TextButton(
                        onClick = {
                            onModelSelected(item)
                        }
                    ) {
                        Text(item.displayName)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = model.displayName,
            style = MaterialTheme.typography.titleMedium
        )

        Spacer(modifier = Modifier.height(8.dp))

        // ノード数
        Text(
            text = "Nodes: ${document?.nodes?.size ?: "-"}",
            style = MaterialTheme.typography.titleMedium
        )

        Text(
            text = when (modelState.status) {
                SpatialGltfModelStatus.Loading ->
                    "3Dモデル読み込み中..."

                SpatialGltfModelStatus.Loaded ->
                    "3Dモデル読み込み完了"

                else ->
                    "3Dモデルの読み込み状態を確認してください"
            },
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(modifier = Modifier.height(8.dp))

        // ノードツリー表示切り替え
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {

            Text(
                text = "NODE HIERARCHY",
                style = MaterialTheme.typography.titleSmall
            )

            TextButton(
                onClick = {
                    showNodeTree = !showNodeTree
                }
            ) {
                Text(
                    if (showNodeTree) {
                        "一覧を非表示"
                    } else {
                        "一覧を表示"
                    }
                )
            }
        }

        if (loadError != null) {

            Text(
                text = "GLB解析エラー: $loadError",
                color = MaterialTheme.colorScheme.error
            )

        } else if (document == null) {

            Text("ノード情報を読み込んでいます...")

        } else if (showNodeTree) {

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {

                document!!.rootNodes.forEach { node ->

                    NodeTreeItem(
                        node = node,
                        depth = 0,
                        selectedNodeIndex = selectedNodeIndex,
                        expandedNodes = expandedNodes,
                        onNodeSelected = {
                            selectedNodeIndex = it
                        }
                    )
                }
            }

        } else {

            Spacer(
                modifier = Modifier.weight(1f)
            )
        }

        // 選択ノードの詳細
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "SELECTED NODE",
            style = MaterialTheme.typography.titleSmall
        )

        Spacer(modifier = Modifier.height(6.dp))

        val selectedNode = document
            ?.nodes
            ?.find { it.index == selectedNodeIndex }

        if (selectedNode != null) {

            val sdkNode = modelState.nodes.find {
                it.index == selectedNode.index
            }

            Text("Index: ${selectedNode.index}")

            Text(
                "Name: ${selectedNode.name ?: "(名前なし)"}"
            )

            Text(
                "Mesh: ${
                    if (selectedNode.meshIndex != null) {
                        "あり (Index: ${selectedNode.meshIndex})"
                    } else {
                        "なし"
                    }
                }"
            )

            Text(
                "SDK Node: ${
                    if (sdkNode != null) "取得済み" else "未取得"
                }"
            )

        } else {

            Text(
                "ノードを選択してください。",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

// ------------------------------------------------------------
// ノードツリー表示
// ------------------------------------------------------------

@Composable
private fun NodeTreeItem(
    node: GltfNodeInfo,
    depth: Int,
    selectedNodeIndex: Int?,
    expandedNodes: MutableMap<Int, Boolean>,
    onNodeSelected: (Int) -> Unit
) {

    val hasChildren = node.children.isNotEmpty()

    val expanded = expandedNodes[node.index] ?: true

    val selected = selectedNodeIndex == node.index

    Column {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = (depth * 20).dp,
                    top = 3.dp,
                    bottom = 3.dp
                )
                .background(
                    if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                )
                .clickable {
                    onNodeSelected(node.index)

                    if (hasChildren) {
                        expandedNodes[node.index] = !expanded
                    }
                }
                .padding(
                    horizontal = 8.dp,
                    vertical = 9.dp
                ),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            Text(
                text = when {
                    !hasChildren -> "　"
                    expanded -> "▼"
                    else -> "▶"
                }
            )

            Text(
                text = "[${node.index}]"
            )

            Text(
                text = node.name ?: "(名前なし)",
                modifier = Modifier.weight(1f)
            )

            Text(
                text = if (node.meshIndex != null) {
                    "Mesh"
                } else {
                    ""
                },
                style = MaterialTheme.typography.labelSmall
            )
        }

        if (hasChildren && expanded) {

            node.children.forEach { child ->

                NodeTreeItem(
                    node = child,
                    depth = depth + 1,
                    selectedNodeIndex = selectedNodeIndex,
                    expandedNodes = expandedNodes,
                    onNodeSelected = onNodeSelected
                )
            }
        }
    }
}

// ------------------------------------------------------------
// 2D UI
// ------------------------------------------------------------

@Composable
fun My2DContent(
    onRequestFullSpace: () -> Unit
) {

    Surface {

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {

            Column(
                modifier = Modifier.padding(48.dp)
            ) {

                Text(
                    text = "3D Model Node Explorer",
                    style = MaterialTheme.typography.headlineMedium
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "空間UIに切り替えると3Dモデルとノード構造を確認できます。"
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

// ------------------------------------------------------------
// 空間切り替えボタン
// ------------------------------------------------------------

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

// ------------------------------------------------------------
// Preview
// ------------------------------------------------------------

@PreviewLightDark
@Composable
fun My2dContentPreview() {

    OnePlanetAndroidXRSample261204ModelNodeStructureTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {

    OnePlanetAndroidXRSample261204ModelNodeStructureTheme {
        FullSpaceIconButton(
            onClick = {}
        )
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {

    OnePlanetAndroidXRSample261204ModelNodeStructureTheme {
        HomeSpaceIconButton(
            onClick = {}
        )
    }
}
