package com.example.oneplanetandroidxrsample261201sceneviewer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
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
import com.example.oneplanetandroidxrsample261201sceneviewer.ui.theme.OnePlanetAndroidXRSample261201SceneViewerTheme

private const val TAG = "SceneViewerLaunch"
// Scene Viewer 起動用のベースエンドポイント
private const val SCENE_VIEWER_BASE_URL = "https://arvr.google.com/scene-viewer/1.2"
// 外部 HTTPS URL の .glb モデル（単一ファイル）
private const val SAMPLE_GLB_URL =
    "https://modelviewer.dev/shared-assets/models/RobotExpressive.glb"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261201SceneViewerTheme {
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

/**
 * 外部 HTTPS URL の .glb ファイルを指定して Scene Viewer を起動する。
 * setDataAndType ではなく setData(intentUri) を使用し、MIME タイプ未指定で発行する。
 */
fun launchSceneViewer(
    context: Context,
    glbUrl: String = SAMPLE_GLB_URL,
    modelTitle: String = "Robot",
    mode: String = "3d_preferred",
) {
    // Android KTX の String.toUri() でベース URL を Uri 化し、クエリパラメータを付与する
    val intentUri = SCENE_VIEWER_BASE_URL.toUri()
        .buildUpon()
        .appendQueryParameter("file", glbUrl)
        .appendQueryParameter("mode", mode)
        .appendQueryParameter("title", modelTitle)
        .build()

    // MIME タイプを指定せず ACTION_VIEW インテントを発行する
    val intent = Intent(Intent.ACTION_VIEW).apply {
        data = intentUri
    }

    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Log.e(TAG, "Scene Viewer を起動できるハンドラが見つかりません: $intentUri", e)
        Toast.makeText(context, "Scene Viewer を起動できませんでした", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun MySpatialContent(onRequestHomeSpace: () -> Unit) {
    SpatialPanel(SubspaceModifier.width(1280.dp).height(800.dp).resizable().movable()) {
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
                modifier = Modifier.size(56.dp)
            )
        }
    }
}

@Composable
fun My2DContent(onRequestFullSpace: () -> Unit) {
    Surface {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MainContent(modifier = Modifier.padding(48.dp))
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
fun MainContent(modifier: Modifier = Modifier) {
    val context = LocalContext.current

    Column(modifier = modifier) {
        // タイトルを大きく表示
        Text(
            text = stringResource(R.string.title),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(32.dp))
        // タップ時に Scene Viewer Intent を発行して 3D モデルを開く大きなボタン
        Button(
            onClick = {
                launchSceneViewer(
                    context = context,
                    glbUrl = SAMPLE_GLB_URL,
                    modelTitle = "Robot",
                )
            },
            modifier = Modifier
                .widthIn(min = 360.dp)
                .heightIn(min = 84.dp),
            contentPadding = PaddingValues(horizontal = 44.dp, vertical = 24.dp),
        ) {
            // ボタンラベルの文字サイズと太さを拡大
            Text(
                text = "Open in Scene Viewer",
                style = MaterialTheme.typography.headlineSmall,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun FullSpaceIconButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            painter = painterResource(id = R.drawable.ic_full_space_switch),
            contentDescription = stringResource(R.string.switch_to_full_space),
        )
    }
}

@Composable
fun HomeSpaceIconButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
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
    OnePlanetAndroidXRSample261201SceneViewerTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261201SceneViewerTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261201SceneViewerTheme {
        HomeSpaceIconButton(onClick = {})
    }
}