package com.example.oneplanetandroidxrsample261216jetpackcomposeglimmer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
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
import androidx.xr.glimmer.Button
import androidx.xr.glimmer.Card
import androidx.xr.glimmer.GlimmerTheme
import androidx.xr.glimmer.Icon
import androidx.xr.glimmer.IconButton
import androidx.xr.glimmer.Text
import androidx.xr.glimmer.ToggleButton
import androidx.xr.scenecore.scene

// ---------------------------------------------------------------------------
// アクセントカラーのプリセット
// surface / outline は公式が変更を非推奨としているため、いじらない。
// glow はパネル背景グラデーションの下側の色（暗い色味）。
// ---------------------------------------------------------------------------
enum class AccentPreset(
    val label: String,
    val primary: Color,
    val secondary: Color,
    val positive: Color,
    val negative: Color,
    val glow: Color,
) {
    Blue(
        "Blue",
        Color(0xFF9BBFFF), Color(0xFF4C88E9), Color(0xFF63FEA8), Color(0xFFFFA7A0),
        Color(0xFF0B1220),
    ),
    Green(
        "Green",
        Color(0xFF8EE6B0), Color(0xFF3FB27A), Color(0xFFB8F08A), Color(0xFFFFA7A0),
        Color(0xFF081A12),
    ),
    Amber(
        "Amber",
        Color(0xFFF2C57C), Color(0xFFE09A3A), Color(0xFF63FEA8), Color(0xFFFFA7A0),
        Color(0xFF1F1405),
    ),
    Violet(
        "Violet",
        Color(0xFFD6B4FF), Color(0xFF9B6BE8), Color(0xFF63FEA8), Color(0xFFFFA7A0),
        Color(0xFF160B24),
    ),
}

private fun panelBrush(preset: AccentPreset) =
    Brush.verticalGradient(listOf(Color.Black, preset.glow))

/** GlimmerTheme の accent 4役割だけをプリセットで差し替える。 */
@Composable
fun AppGlimmerTheme(preset: AccentPreset, content: @Composable () -> Unit) {
    val colors = GlimmerTheme.colors.copy(
        primary = preset.primary,
        secondary = preset.secondary,
        positive = preset.positive,
        negative = preset.negative,
    )
    GlimmerTheme(colors = colors, content = content)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val session = LocalSession.current
            // 2D <-> Full Space を切り替えても保持される
            var preset by remember { mutableStateOf(AccentPreset.Blue) }

            if (LocalSpatialCapabilities.current.isSpatialUiEnabled) {
                Subspace {
                    MySpatialContent(
                        preset = preset,
                        onPresetChange = { preset = it },
                        onRequestHomeSpace = { session?.scene?.requestHomeSpace() },
                    )
                }
            } else {
                AppGlimmerTheme(preset) {
                    ProfileShowcase(
                        preset = preset,
                        onPresetChange = { preset = it },
                        modifier = Modifier
                            .fillMaxSize()
                            .background(panelBrush(preset))
                            .padding(24.dp),
                        onRequestFullSpace = if (session != null) {
                            { session.scene.requestFullSpace() }
                        } else null,
                    )
                }
            }
        }
    }
}

@Composable
fun MySpatialContent(
    preset: AccentPreset,
    onPresetChange: (AccentPreset) -> Unit,
    onRequestHomeSpace: () -> Unit,
) {
    SpatialPanel(SubspaceModifier.width(1100.dp).height(700.dp).resizable().movable()) {
        AppGlimmerTheme(preset) {
            ProfileShowcase(
                preset = preset,
                onPresetChange = onPresetChange,
                modifier = Modifier
                    .fillMaxSize()
                    .background(panelBrush(preset))
                    .padding(32.dp),
            )
        }
        Orbiter(
            anchorPoint = OrbiterAnchorPoint.TopEnd,
            offset = DpVolumeOffset(y = 20.dp),
            shape = SpatialRoundedCornerShape(CornerSize(28.dp)),
        ) {
            AppGlimmerTheme(preset) {
                HomeSpaceIconButton(onClick = onRequestHomeSpace)
            }
        }
    }
}

@Composable
fun ProfileShowcase(
    preset: AccentPreset,
    onPresetChange: (AccentPreset) -> Unit,
    modifier: Modifier = Modifier,
    onRequestFullSpace: (() -> Unit)? = null,
) {
    var tab by remember { mutableIntStateOf(0) }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            // ---- 左: プロフィール ----
            ProfileColumn(
                modifier = Modifier.width(280.dp).fillMaxSize(),
            )

            // ---- 右: タブ + 内容 ----
            Column(
                modifier = Modifier.weight(1f).fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Row(
                    modifier = Modifier.padding(
                        end = if (onRequestFullSpace != null) 72.dp else 0.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    listOf("Overview", "Activity", "Settings").forEachIndexed { i, label ->
                        ToggleButton(checked = tab == i, onCheckedChange = { tab = i }) {
                            Text(label)
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    when (tab) {
                        0 -> OverviewTab()
                        1 -> ActivityTab()
                        else -> SettingsTab(preset, onPresetChange)
                    }
                }
            }
        }

        // 2D表示のときだけ、右上にFull Space切替アイコン
        if (onRequestFullSpace != null) {
            FullSpaceIconButton(
                onClick = onRequestFullSpace,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}

@Composable
private fun ProfileColumn(modifier: Modifier) {
    val colors = GlimmerTheme.colors
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.profile_photo),
            contentDescription = "Profile photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(160.dp)
                .clip(CircleShape)
                .border(2.dp, colors.primary.copy(alpha = 0.7f), CircleShape),
        )
        Text("Sadao Tokuyama", style = GlimmerTheme.typography.titleMedium)
        Text("@tokufxug", style = GlimmerTheme.typography.caption.copy(color = colors.primary))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(colors.positive))
            Text("Online", style = GlimmerTheme.typography.bodySmall)
        }

        Card {
            Text("Developers of spatial computing devices and AR glasses, such as the XREAL AURA for Android XR and Apple Vision Pro.")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(
                onClick = {},
                leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
            ) { Text("Follow") }
            IconButton(onClick = {}) {
                Icon(Icons.Rounded.Share, contentDescription = "Share")
            }
            IconButton(onClick = {}) {
                Icon(Icons.Rounded.Email, contentDescription = "Message")
            }
        }
    }
}

@Composable
private fun OverviewTab() {
    val colors = GlimmerTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        StatCard("128", "Posts", colors.primary, Modifier.weight(1f))
        StatCard("2.4k", "Followers", colors.positive, Modifier.weight(1f))
        StatCard("312", "Following", colors.secondary, Modifier.weight(1f))
    }
    // 写真はCardの外に置き、Cardと縦に並べる
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(
            painter = painterResource(R.drawable.profile_photo),
            contentDescription = "Cover photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(24.dp)),
        )
        Card(
            title = { Text("Weekend in Osaka", style = GlimmerTheme.typography.titleMedium) },
            subtitle = { Text("Photo · 2 days ago", style = GlimmerTheme.typography.caption) },
            leadingIcon = { Icon(Icons.Rounded.Place, contentDescription = null) },
        ) {
            Text("Early in the morning, I took a stroll around Osaka Castle.")
        }
    }
}

@Composable
private fun ActivityTab() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SectionLabel("Today")
        Text(
            "2 new",
            style = GlimmerTheme.typography.caption.copy(color = GlimmerTheme.colors.negative),
        )
    }
    ActivityCard(Icons.Rounded.Favorite, "Liked your photo", "Mika · 5 min ago")
    ActivityCard(Icons.Rounded.Person, "New follower", "Ken · 1 hour ago")
    ActivityCard(Icons.Rounded.Star, "Added to favorites", "Sora · Yesterday")
    ActivityCard(Icons.Rounded.Email, "New message", "Rin · 2 days ago")
}

@Composable
private fun SettingsTab(
    preset: AccentPreset,
    onPresetChange: (AccentPreset) -> Unit,
) {
    var notifications by remember { mutableStateOf(true) }
    var dnd by remember { mutableStateOf(false) }
    var location by remember { mutableStateOf(true) }

    // ---- アクセントカラーの切り替え ----
    SectionLabel("Accent color")
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        AccentPreset.entries.forEach { p ->
            val selected = preset == p
            ToggleButton(
                checked = selected,
                onCheckedChange = { onPresetChange(p) },
            ) {
                // 選択中は背景が明るくなるので黒文字、未選択はそのプリセットの色
                Text(
                    p.label,
                    style = GlimmerTheme.typography.bodySmall.copy(
                        color = if (selected) Color.Black else p.primary
                    ),
                )
            }
        }
    }

    SectionLabel("Preferences")
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        ToggleButton(
            checked = notifications,
            onCheckedChange = { notifications = it },
            leadingIcon = { Icon(Icons.Rounded.Notifications, contentDescription = null) },
        ) { Text(if (notifications) "Alerts on" else "Alerts off") }
        ToggleButton(
            checked = dnd,
            onCheckedChange = { dnd = it },
            leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
        ) { Text("Do not disturb") }
    }
    ToggleButton(
        checked = location,
        onCheckedChange = { location = it },
        leadingIcon = { Icon(Icons.Rounded.Place, contentDescription = null) },
    ) { Text(if (location) "Location shared" else "Location hidden") }
}

/** 操作できない見出し。面を持たない色付き文字にして、ボタンと区別する。 */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = GlimmerTheme.typography.titleSmall.copy(color = GlimmerTheme.colors.primary),
    )
}

@Composable
private fun StatCard(value: String, label: String, accent: Color, modifier: Modifier) {
    Card(modifier = modifier) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = GlimmerTheme.typography.titleMedium.copy(color = accent))
            Text(label, style = GlimmerTheme.typography.caption)
        }
    }
}

@Composable
private fun ActivityCard(icon: ImageVector, title: String, subtitle: String) {
    Card(
        title = { Text(title, style = GlimmerTheme.typography.titleSmall) },
        subtitle = { Text(subtitle, style = GlimmerTheme.typography.caption) },
        leadingIcon = { Icon(icon, contentDescription = null) },
    ) {}
}

@Composable
fun HomeSpaceIconButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.size(56.dp)) {
        Icon(
            ImageVector.vectorResource(R.drawable.ic_home_space_switch),
            contentDescription = stringResource(R.string.switch_to_home_space),
        )
    }
}

@Composable
fun FullSpaceIconButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.size(56.dp)) {
        Icon(
            ImageVector.vectorResource(R.drawable.ic_full_space_switch),
            contentDescription = stringResource(R.string.switch_to_full_space),
        )
    }
}