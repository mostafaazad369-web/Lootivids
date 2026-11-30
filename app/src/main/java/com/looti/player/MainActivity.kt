package com.looti.player

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

private val bg = Color(0xFF09070F)
private val surface = Color(0xFF191321)
private val purple = Color(0xFF9B5CFF)
private val muted = Color(0xFFB7AFC5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LootiApp() }
    }
}

private data class Film(val title: String, val type: String, val year: String)

private val catalogue = listOf(
    Film("فراتر از تاریکی", "فیلم", "۲۰۲۶"),
    Film("آخرین ایستگاه", "سریال", "۲۰۲۵"),
    Film("مدار صفر", "فیلم", "۲۰۲۴")
)

@Composable
private fun LootiApp() {
    var tab by remember { mutableStateOf("خانه") }
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Film?>(null) }

    MaterialTheme(colorScheme = darkColorScheme(primary = purple, background = bg, surface = surface)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Scaffold(
                containerColor = bg,
                bottomBar = {
                    NavigationBar(containerColor = surface) {
                        listOf(
                            "خانه" to Icons.Default.Home,
                            "جستجو" to Icons.Default.Search,
                            "کتابخانه" to Icons.Default.Bookmarks,
                            "حساب" to Icons.Default.Person
                        ).forEach { (label, icon) ->
                            NavigationBarItem(
                                selected = tab == label,
                                onClick = { tab = label },
                                icon = { Icon(icon, null) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            ) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    Row(
                        Modifier.fillMaxWidth().padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("LOOTI", color = purple, fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                            Text("دنیای تماشای تو", color = muted, fontSize = 12.sp)
                        }
                        IconButton(onClick = { tab = "اعلان‌ها" }) {
                            Icon(Icons.Default.NotificationsNone, null, tint = Color.White)
                        }
                    }

                    if (tab == "جستجو") {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                            placeholder = { Text("نام فیلم یا سریال…") },
                            singleLine = true
                        )
                    }

                    Column(Modifier.fillMaxSize()) {
                        Box(
                            Modifier.fillMaxWidth().padding(16.dp).height(220.dp)
                                .background(Brush.linearGradient(listOf(Color(0xFF51268A), surface, bg)), RoundedCornerShape(24.dp))
                                .padding(22.dp)
                        ) {
                            Column(Modifier.align(Alignment.CenterStart)) {
                                Text("انتخاب ویژه لوتی", color = Color(0xFFD8BCFF))
                                Text("قصه‌ای که\nفراموش نمی‌کنی", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                Spacer(Modifier.height(12.dp))
                                Button(onClick = { selected = catalogue.first() }) {
                                    Icon(Icons.Default.PlayArrow, null)
                                    Text("تماشا")
                                }
                            }
                            Icon(Icons.Default.Movie, null, Modifier.align(Alignment.CenterEnd).size(80.dp), tint = Color.White.copy(alpha = .15f))
                        }

                        listOf("تازه‌ها", "پیشنهاد لوتی", "فیلم و سریال").forEach { section ->
                            Text(
                                section,
                                Modifier.padding(start = 20.dp, top = 12.dp, bottom = 10.dp),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(catalogue.filter { search.isBlank() || it.title.contains(search) }) { film ->
                                    Column(Modifier.width(140.dp).clickable { selected = film }) {
                                        Box(
                                            Modifier.fillMaxWidth().height(166.dp)
                                                .background(Brush.linearGradient(listOf(Color(0xFF39234F), surface)), RoundedCornerShape(14.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Theaters, null, tint = purple, modifier = Modifier.size(46.dp))
                                        }
                                        Text(film.title, color = Color.White, fontWeight = FontWeight.SemiBold)
                                        Text(film.year + " • " + film.type, color = muted, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            selected?.let { film ->
                PlayerDialog(title = film.title, onDismiss = { selected = null })
            }
        }
    }
}

@Composable
private fun PlayerDialog(title: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var source by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var isPrepared by remember { mutableStateOf(false) }
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = false
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(.92f).padding(12.dp)
                .background(surface, RoundedCornerShape(22.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, null, tint = Color.White) }
            }

            AndroidView(
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        this.player = player
                        useController = true
                        setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    }
                },
                update = { it.player = player },
                modifier = Modifier.fillMaxWidth().weight(1f).background(Color.Black, RoundedCornerShape(12.dp))
            )

            Text("منبع پخش مجاز", color = Color.White, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = source,
                onValueChange = { source = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("نشانی HTTPS یا HLS (m3u8)") },
                supportingText = { Text("نشانی محتوایی را وارد کنید که اجازهٔ پخش آن را دارید.") }
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            Button(
                onClick = {
                    val uri = runCatching { Uri.parse(source.trim()) }.getOrNull()
                    if (uri == null || uri.scheme !in listOf("https", "http") || uri.host.isNullOrBlank()) {
                        error = "نشانی معتبر HTTP یا HTTPS وارد کنید."
                    } else {
                        runCatching {
                            player.setMediaItem(MediaItem.fromUri(uri))
                            player.prepare()
                            player.playWhenReady = true
                            isPrepared = true
                            error = null
                        }.onFailure {
                            error = "آماده‌سازی پخش انجام نشد. نشانی و دسترسی منبع را بررسی کنید."
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.PlayArrow, null)
                Spacer(Modifier.width(8.dp))
                Text(if (isPrepared) "بارگذاری دوباره" else "شروع پخش")
            }
        }
    }
}
