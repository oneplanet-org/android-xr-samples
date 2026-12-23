package com.example.oneplanetandroidxrsample261225localimagellm

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.xr.scenecore.scene
import com.example.oneplanetandroidxrsample261225localimagellm.ui.theme.OnePlanetAndroidXRSample261225LocalImageLLMTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            OnePlanetAndroidXRSample261225LocalImageLLMTheme {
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
            MainContent(modifier = Modifier.weight(1f).padding(48.dp))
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
    val viewModel: DescribeViewModel = viewModel()
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }

    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(Manifest.permission.CAMERA)
    }

    Row(modifier, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        if (granted) {
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CameraView(viewModel, Modifier.fillMaxWidth().aspectRatio(4f / 3f))
                Button(
                    onClick = viewModel::requestDescribe,
                    enabled = !viewModel.busy,
                ) { Text("これは何？") }
            }
        } else {
            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                Text("カメラを許可")
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            viewModel.photo?.let { photo ->
                Image(
                    bitmap = photo.asImageBitmap(),
                    contentDescription = "撮影した画像",
                    contentScale = ContentScale.Fit,
                    // カメラ映像の枠と同じ比率にして、上端と高さをそろえる
                    modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f),
                )
            }
            Text(
                viewModel.answer,
                style = MaterialTheme.typography.titleLarge.copy(
                    localeList = LocaleList("ja-JP"),
                    // 日本語を文節の区切りで改行する
                    lineBreak = LineBreak(
                        strategy = LineBreak.Strategy.HighQuality,
                        strictness = LineBreak.Strictness.Strict,
                        wordBreak = LineBreak.WordBreak.Phrase,
                    ),
                ),
            )
            if (viewModel.busy) {
                var elapsed by remember { mutableStateOf(0L) }
                LaunchedEffect(viewModel.startedAt) {
                    while (true) {
                        elapsed = SystemClock.elapsedRealtime() - viewModel.startedAt
                        delay(33)
                    }
                }
                Text("経過 ${formatSeconds(elapsed)}")
            }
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
    OnePlanetAndroidXRSample261225LocalImageLLMTheme {
        My2DContent {}
    }
}

@Preview(showBackground = true)
@Composable
fun FullSpaceButtonPreview() {
    OnePlanetAndroidXRSample261225LocalImageLLMTheme {
        FullSpaceIconButton(onClick = {})
    }
}

@PreviewLightDark
@Composable
fun HomeSpaceButtonPreview() {
    OnePlanetAndroidXRSample261225LocalImageLLMTheme {
        HomeSpaceIconButton(onClick = {})
    }
}