package com.vybe.music

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Pink = Color(0xFFFF5C8A)
private fun tint(id: String) = Color.hsv((id.hashCode().mod(360)).toFloat(), 0.65f, 0.95f)

class MainActivity : ComponentActivity() {
    private val vm: PlayerViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(darkColorScheme(primary = Pink, background = Color.Black, surface = Color.Black)) {
                Surface(Modifier.fillMaxSize()) { App(vm) }
            }
        }
    }
}

@Composable
fun Disc(id: String, modifier: Modifier, spin: Boolean = false) {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(spin) {
        while (spin) {
            angle.animateTo(angle.value + 360f, tween(8000, easing = LinearEasing))
        }
    }
    Canvas(modifier.rotate(angle.value)) {
        drawCircle(Color(0xFF181818))
        for (i in 5..9) drawCircle(Color(0xFF333333), size.minDimension / 2 * i / 10, style = Stroke(1f))
        drawCircle(Brush.sweepGradient(listOf(tint(id), Color.White, tint(id))), size.minDimension / 5)
        drawCircle(Color.Black, size.minDimension / 30)
    }
}

@Composable
fun Btn(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) =
    IconButton(onClick) { Icon(icon, label, tint = if (active) Pink else Color.White) }

@Composable
fun App(vm: PlayerViewModel) {
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var full by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) vm.loadLocal() }
    val current = vm.tracks.find { it.id == vm.currentId }
    BackHandler(full) { full = false }

    Box {
        Scaffold(bottomBar = {
            Column {
                current?.let { t ->
                    Row(Modifier.fillMaxWidth().background(Color(0xFF141414)).clickable { full = true }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Disc(t.id, Modifier.size(44.dp), vm.playing)
                        Text(t.title, Modifier.weight(1f).padding(start = 12.dp), maxLines = 1)
                        Btn(if (vm.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause") { vm.toggle() }
                        Btn(Icons.Default.SkipNext, "Next") { vm.next() }
                    }
                }
                NavigationBar(containerColor = Color.Black) {
                    listOf("Home" to Icons.Default.Home, "Search" to Icons.Default.Search,
                        "Liked" to Icons.Default.Favorite).forEachIndexed { i, (name, icon) ->
                        NavigationBarItem(tab == i, { tab = i }, { Icon(icon, null) }, label = { Text(name) })
                    }
                }
            }
        }) { pad ->
            val list = when (tab) {
                1 -> vm.tracks.search(query)
                2 -> vm.tracks.filter { it.id in vm.liked }
                else -> vm.tracks
            }
            Column(Modifier.padding(pad).fillMaxSize()) {
                Text(listOf("Your vybe", "Search", "Liked songs")[tab], Modifier.padding(20.dp),
                    fontSize = 34.sp, fontWeight = FontWeight.Black)
                vm.error?.let { Text(it, Modifier.padding(horizontal = 20.dp), color = Pink) }
                if (tab == 0) TextButton({
                    ask.launch(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                        else Manifest.permission.READ_EXTERNAL_STORAGE)
                }, Modifier.padding(horizontal = 8.dp)) { Text("Add music from this phone") }
                if (tab == 1) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    placeholder = { Text("Song or artist") }, singleLine = true)
                if (list.isEmpty()) Text(if (tab == 2) "Tap a heart to save a song here." else "No songs match.",
                    Modifier.padding(20.dp))
                LazyColumn {
                    itemsIndexed(list, key = { _, t -> t.id }) { i, t ->
                        ListItem(
                            headlineContent = { Text(t.title, color = if (t.id == vm.currentId) Pink else Color.White) },
                            supportingContent = { Text(t.artist) },
                            leadingContent = { Disc(t.id, Modifier.size(48.dp)) },
                            trailingContent = {
                                Btn(if (t.id in vm.liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    "Like", t.id in vm.liked) { vm.like(t.id) }
                            },
                            modifier = Modifier.clickable { vm.play(list, i) }
                        )
                    }
                }
            }
        }
        AnimatedVisibility(full && current != null, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            current?.let { NowPlaying(vm, it) { full = false } }
        }
    }
}

@Composable
fun NowPlaying(vm: PlayerViewModel, t: Track, close: () -> Unit) {
    var drag by remember { mutableStateOf<Float?>(null) }
    fun time(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
    Column(Modifier.fillMaxSize()
        .background(Brush.verticalGradient(listOf(tint(t.id).copy(alpha = .35f), Color.Black)))
        .background(Color.Black.copy(alpha = .3f))
        .clickable(enabled = true, onClick = {})
        .systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Btn(Icons.Default.KeyboardArrowDown, "Close player", onClick = close)
        Disc(t.id, Modifier.weight(1f).aspectRatio(1f), vm.playing)
        Text(t.title, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(t.artist)
        Slider(drag ?: vm.position.toFloat(), { drag = it },
            valueRange = 0f..vm.duration.coerceAtLeast(1).toFloat(),
            onValueChangeFinished = { drag?.let { vm.seek(it.toLong()) }; drag = null })
        Text("${time(vm.position)} / ${time(vm.duration)}")
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            Btn(Icons.Default.Shuffle, "Shuffle", vm.shuffle) { vm.toggleShuffle() }
            Btn(Icons.Default.SkipPrevious, "Previous") { vm.previous() }
            FilledIconButton({ vm.toggle() }, Modifier.size(72.dp), shape = CircleShape) {
                Icon(if (vm.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause")
            }
            Btn(Icons.Default.SkipNext, "Next") { vm.next() }
            Btn(if (vm.repeat == 1) Icons.Default.RepeatOne else Icons.Default.Repeat, "Repeat", vm.repeat != 0) { vm.cycleRepeat() }
        }
        TextButton({ vm.cycleSpeed() }) { Text("Speed ${vm.speed}x") }
    }
}
