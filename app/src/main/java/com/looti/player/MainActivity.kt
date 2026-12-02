package com.looti.player

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

private val bg = Color(0xFF09070F)
private val surface = Color(0xFF191321)
private val purple = Color(0xFF9B5CFF)
private val muted = Color(0xFFB7AFC5)
private val http = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .build()
private val mainHandler = Handler(Looper.getMainLooper())
private const val CATALOG_URL = "https://raw.githubusercontent.com/mostafaazad369-web/Lootivids/development/looti-player-rebuild/catalog/catalog.json"
private const val CATALOG_EDIT_URL = "https://github.com/mostafaazad369-web/Lootivids/edit/development/looti-player-rebuild/catalog/catalog.json"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LootiApp() }
    }
}

private data class Film(val id: String, val title: String, val type: String, val year: String, val streamUrl: String?)
private data class Season(val id: String, val seriesId: String, val number: Int, val title: String)
private data class Episode(val id: String, val seasonId: String, val number: Int, val title: String, val duration: Int?, val streamUrl: String?)

@Composable
private fun LootiApp() {
    val context = LocalContext.current
    var tab by remember { mutableStateOf("خانه") }
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Film?>(null) }
    var showAdminEditor by remember { mutableStateOf(false) }
    var films by remember { mutableStateOf<List<Film>>(emptyList()) }
    var seasons by remember { mutableStateOf<List<Season>>(emptyList()) }
    var episodes by remember { mutableStateOf<List<Episode>>(emptyList()) }
    var catalogJson by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun parseCatalog(payload: String) {
        val root = JSONObject(payload)
        val itemRows = root.optJSONArray("items") ?: JSONArray()
        films = (0 until itemRows.length()).mapNotNull { i ->
            itemRows.optJSONObject(i)?.takeIf { it.optBoolean("published", true) }?.let { item ->
                val url = item.optString("stream_url").takeIf { it.startsWith("https://") }
                Film(item.optString("id"), item.optString("title"), item.optString("kind"),
                    item.optInt("release_year").takeIf { it > 0 }?.toString() ?: "", url)
            }
        }.filter { it.type == "movie" || it.type == "series" }
        val seasonRows = root.optJSONArray("seasons") ?: JSONArray()
        seasons = (0 until seasonRows.length()).mapNotNull { i ->
            seasonRows.optJSONObject(i)?.let { row ->
                Season(row.optString("id"), row.optString("series_id"), row.optInt("season_number"), row.optString("title"))
            }
        }
        val episodeRows = root.optJSONArray("episodes") ?: JSONArray()
        episodes = (0 until episodeRows.length()).mapNotNull { i ->
            episodeRows.optJSONObject(i)?.takeIf { it.optBoolean("published", true) }?.let { row ->
                Episode(row.optString("id"), row.optString("season_id"), row.optInt("episode_number"),
                    row.optString("title"), row.optInt("duration_seconds").takeIf { it > 0 },
                    row.optString("stream_url").takeIf { it.startsWith("https://") })
            }
        }
    }

    fun refreshCatalog() {
        loading = true
        val request = Request.Builder()
            .url("$CATALOG_URL?refresh=${System.currentTimeMillis()}")
            .header("Cache-Control", "no-cache")
            .get().build()
        http.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                mainHandler.post { loading = false; error = "دریافت فهرست ممکن نشد؛ اتصال اینترنت را بررسی کنید." }
            }
            override fun onResponse(call: Call, response: Response) {
                val status = response.code
                val payload = response.use { it.body?.string().orEmpty() }
                mainHandler.post {
                    loading = false
                    if (status !in 200..299) error = "فهرست محتوا در دسترس نیست."
                    else runCatching {
                        parseCatalog(payload)
                        catalogJson = JSONObject(payload).toString(2)
                        error = null
                    }.onFailure { error = "فایل کاتالوگ معتبر نیست." }
                }
            }
        })
    }

    LaunchedEffect(Unit) { refreshCatalog() }

    MaterialTheme(colorScheme = darkColorScheme(primary = purple, background = bg, surface = surface)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Scaffold(containerColor = bg, bottomBar = {
                NavigationBar(containerColor = surface) {
                    listOf("خانه" to Icons.Default.Home, "جستجو" to Icons.Default.Search,
                        "کتابخانه" to Icons.Default.Bookmarks).forEach { (label, icon) ->
                        NavigationBarItem(selected = tab == label, onClick = { tab = label },
                            icon = { Icon(icon, null) }, label = { Text(label) })
                    }
                }
            }) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.pointerInput(Unit) {
                            detectTapGestures(onLongPress = { if (catalogJson.isNotBlank()) showAdminEditor = true })
                        }) {
                            Text("LOOTI", color = purple, fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                            Text("دنیای تماشای تو", color = muted, fontSize = 12.sp)
                        }
                        IconButton(onClick = { refreshCatalog() }) {
                            Icon(Icons.Default.Refresh, null, tint = Color.White)
                        }
                    }
                    if (tab == "جستجو") OutlinedTextField(search, { search = it },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                        placeholder = { Text("نام فیلم یا سریال…") }, singleLine = true)
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = purple)
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
                    if (films.isEmpty() && !loading) {
                        Text("هنوز محتوای منتشرشده‌ای در کاتالوگ نیست.", color = muted, modifier = Modifier.padding(20.dp))
                    }
                    listOf("تازه‌ها", "فیلم و سریال").forEach { section ->
                        Text(section, Modifier.padding(start = 20.dp, top = 12.dp, bottom = 10.dp),
                            fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(films.filter { search.isBlank() || it.title.contains(search, ignoreCase = true) }, key = { it.id }) { film ->
                                Column(Modifier.width(140.dp).clickable { selected = film }) {
                                    Box(Modifier.fillMaxWidth().height(166.dp)
                                        .background(Brush.linearGradient(listOf(Color(0xFF39234F), surface)), RoundedCornerShape(14.dp)),
                                        contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Theaters, null, tint = purple, modifier = Modifier.size(46.dp))
                                    }
                                    Text(film.title, color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text((if (film.year.isNotBlank()) film.year + " • " else "") +
                                        if (film.type == "series") "سریال" else "فیلم", color = muted, fontSize = 11.sp)
                                    if (film.type == "movie" && film.streamUrl != null) Text("آماده پخش", color = purple, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
            if (showAdminEditor) {
                AdminEditorDialog(
                    initialCatalog = catalogJson,
                    onDismiss = { showAdminEditor = false },
                    onOpenGitHub = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(CATALOG_EDIT_URL))
                        context.startActivity(intent)
                    }
                )
            }
            selected?.let { film ->
                when {
                    film.type == "movie" && film.streamUrl != null ->
                        PlayerDialog(film.title, film.streamUrl, onDismiss = { selected = null })
                    film.type == "series" ->
                        SeriesDialog(film, seasons.filter { it.seriesId == film.id }, episodes,
                            onPlay = { episode ->
                                if (episode.streamUrl != null) selected = Film(episode.id, episode.title, "episode", "", episode.streamUrl)
                            }, onDismiss = { selected = null })
                    film.type == "episode" && film.streamUrl != null ->
                        PlayerDialog(film.title, film.streamUrl, onDismiss = { selected = null })
                    else -> AlertDialog(onDismissRequest = { selected = null }, title = { Text(film.title) },
                        text = { Text("لینک مستقیم پخش برای این محتوا هنوز ثبت نشده است.") },
                        confirmButton = { TextButton(onClick = { selected = null }) { Text("باشه") } })
                }
            }
        }
    }
}

@Composable
private fun SeriesDialog(film: Film, seasons: List<Season>, episodes: List<Episode>,
    onPlay: (Episode) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.82f).background(surface, RoundedCornerShape(20.dp)).padding(18.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(film.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text("فصل‌ها و قسمت‌ها", color = muted, fontSize = 12.sp)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, null, tint = Color.White) }
            }
            if (seasons.isEmpty()) Text("هنوز فصلی برای این سریال منتشر نشده است.", color = muted, modifier = Modifier.padding(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(seasons, key = { it.id }) { season ->
                    Column(Modifier.fillMaxWidth().background(bg, RoundedCornerShape(12.dp)).padding(12.dp)) {
                        Text(season.title.ifBlank { "فصل ${season.number}" }, color = Color.White, fontWeight = FontWeight.Bold)
                        val rows = episodes.filter { it.seasonId == season.id }.sortedBy { it.number }
                        if (rows.isEmpty()) Text("قسمت منتشرشده‌ای وجود ندارد.", color = muted, fontSize = 12.sp)
                        rows.forEach { episode ->
                            Row(Modifier.fillMaxWidth().clickable { onPlay(episode) }.padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.PlayCircle, null, tint = purple)
                                Column(Modifier.weight(1f)) {
                                    Text("${episode.number}. ${episode.title}", color = Color.White)
                                    episode.duration?.let { Text("${it / 60} دقیقه", color = muted, fontSize = 11.sp) }
                                }
                                Text(if (episode.streamUrl != null) "پخش" else "به‌زودی", color = purple, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminEditorDialog(initialCatalog: String, onDismiss: () -> Unit, onOpenGitHub: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var draft by remember(initialCatalog) { mutableStateOf(initialCatalog) }
    var kind by remember { mutableStateOf("movie") }
    var title by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var movieUrl by remember { mutableStateOf("") }
    var selectedSeriesId by remember { mutableStateOf("") }
    var seasonNumber by remember { mutableStateOf("1") }
    var episodeNumber by remember { mutableStateOf("1") }
    var episodeTitle by remember { mutableStateOf("") }
    var episodeUrl by remember { mutableStateOf("") }
    var seriesMenu by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }

    fun root(): JSONObject = JSONObject(draft)
    fun validHttps(value: String): Boolean = runCatching {
        val uri = Uri.parse(value.trim())
        uri.scheme == "https" && !uri.host.isNullOrBlank()
    }.getOrDefault(false)
    fun saveDraft(updated: JSONObject, message: String) {
        draft = updated.toString(2)
        clipboard.setText(AnnotatedString(draft))
        notice = "$message؛ JSON کامل کاتالوگ کپی شد."
        failure = null
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.92f).padding(12.dp)
            .background(surface, RoundedCornerShape(20.dp)).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("افزودن محتوا", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text("بدون سرور؛ انتشار نهایی از GitHub", color = muted, fontSize = 11.sp)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, null, tint = Color.White) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = kind == "movie", onClick = { kind = "movie" }, label = { Text("فیلم") })
                FilterChip(selected = kind == "series", onClick = { kind = "series" }, label = { Text("سریال") })
            }
            OutlinedTextField(title, { title = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("عنوان") }, singleLine = true)
            OutlinedTextField(year, { year = it.filter(Char::isDigit).take(4) }, modifier = Modifier.fillMaxWidth(),
                label = { Text("سال انتشار (اختیاری)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            if (kind == "movie") {
                OutlinedTextField(movieUrl, { movieUrl = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("لینک مستقیم فیلم (MP4 / M3U8 / MPD)") }, singleLine = true)
                Button(enabled = title.isNotBlank() && validHttps(movieUrl), onClick = {
                    runCatching {
                        val data = root()
                        val items = data.optJSONArray("items") ?: JSONArray().also { data.put("items", it) }
                        val item = JSONObject().put("id", "movie-${UUID.randomUUID()}")
                            .put("kind", "movie").put("title", title.trim())
                            .put("stream_url", movieUrl.trim()).put("published", true)
                        year.toIntOrNull()?.let { item.put("release_year", it) }
                        items.put(item)
                        saveDraft(data, "فیلم به پیش‌نویس اضافه شد")
                        title = ""; year = ""; movieUrl = ""
                    }.onFailure { failure = "افزودن فیلم انجام نشد." }
                }, modifier = Modifier.fillMaxWidth()) { Text("افزودن فیلم به فهرست") }
            } else {
                Button(enabled = title.isNotBlank(), onClick = {
                    runCatching {
                        val data = root()
                        val items = data.optJSONArray("items") ?: JSONArray().also { data.put("items", it) }
                        val id = "series-${UUID.randomUUID()}"
                        val item = JSONObject().put("id", id).put("kind", "series")
                            .put("title", title.trim()).put("published", true)
                        year.toIntOrNull()?.let { item.put("release_year", it) }
                        items.put(item)
                        saveDraft(data, "سریال به پیش‌نویس اضافه شد")
                        selectedSeriesId = id
                        title = ""; year = ""
                    }.onFailure { failure = "افزودن سریال انجام نشد." }
                }, modifier = Modifier.fillMaxWidth()) { Text("افزودن سریال") }

                val rootData = runCatching { root() }.getOrNull()
                val seriesRows = rootData?.optJSONArray("items") ?: JSONArray()
                val series = (0 until seriesRows.length()).mapNotNull { i -> seriesRows.optJSONObject(i)?.takeIf { it.optString("kind") == "series" } }
                Box {
                    OutlinedButton(onClick = { seriesMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(series.firstOrNull { it.optString("id") == selectedSeriesId }?.optString("title") ?: "انتخاب سریال")
                    }
                    DropdownMenu(expanded = seriesMenu, onDismissRequest = { seriesMenu = false }) {
                        series.forEach { row ->
                            DropdownMenuItem(text = { Text(row.optString("title")) }, onClick = {
                                selectedSeriesId = row.optString("id"); seriesMenu = false
                            })
                        }
                    }
                }
                OutlinedTextField(seasonNumber, { seasonNumber = it.filter(Char::isDigit).take(3) },
                    modifier = Modifier.fillMaxWidth(), label = { Text("شماره فصل") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(episodeNumber, { episodeNumber = it.filter(Char::isDigit).take(4) },
                    modifier = Modifier.fillMaxWidth(), label = { Text("شماره قسمت") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(episodeTitle, { episodeTitle = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("عنوان قسمت") }, singleLine = true)
                OutlinedTextField(episodeUrl, { episodeUrl = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("لینک مستقیم قسمت (MP4 / M3U8 / MPD)") }, singleLine = true)
                Button(enabled = selectedSeriesId.isNotBlank() && seasonNumber.toIntOrNull() != null &&
                    episodeNumber.toIntOrNull() != null && episodeTitle.isNotBlank() && validHttps(episodeUrl),
                    onClick = {
                        runCatching {
                            val data = root()
                            val seasonRows = data.optJSONArray("seasons") ?: JSONArray().also { data.put("seasons", it) }
                            val number = seasonNumber.toInt()
                            var season = (0 until seasonRows.length()).mapNotNull { seasonRows.optJSONObject(it) }
                                .firstOrNull { it.optString("series_id") == selectedSeriesId && it.optInt("season_number") == number }
                            if (season == null) {
                                season = JSONObject().put("id", "season-${UUID.randomUUID()}")
                                    .put("series_id", selectedSeriesId).put("season_number", number)
                                    .put("title", "فصل $number")
                                seasonRows.put(season)
                            }
                            val episodeRows = data.optJSONArray("episodes") ?: JSONArray().also { data.put("episodes", it) }
                            episodeRows.put(JSONObject().put("id", "episode-${UUID.randomUUID()}")
                                .put("season_id", season.getString("id")).put("episode_number", episodeNumber.toInt())
                                .put("title", episodeTitle.trim()).put("stream_url", episodeUrl.trim()).put("published", true))
                            saveDraft(data, "قسمت به پیش‌نویس اضافه شد")
                            episodeNumber = (episodeNumber.toInt() + 1).toString()
                            episodeTitle = ""; episodeUrl = ""
                        }.onFailure { failure = "افزودن قسمت انجام نشد." }
                    }, modifier = Modifier.fillMaxWidth()) { Text("افزودن قسمت به سریال") }
            }
            notice?.let { Text(it, color = Color(0xFF75D69A), fontSize = 12.sp) }
            failure?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            Text("برای انتشار، ابتدا JSON کپی می‌شود؛ سپس فایل GitHub را باز کن، محتوای قبلی را جایگزین و Commit changes را بزن.", color = muted, fontSize = 11.sp)
            Button(enabled = draft.isNotBlank(), onClick = {
                clipboard.setText(AnnotatedString(draft))
                onOpenGitHub()
            }, modifier = Modifier.fillMaxWidth()) { Text("کپی فهرست و بازکردن GitHub برای انتشار") }
            OutlinedButton(onClick = {
                clipboard.setText(AnnotatedString(draft))
                notice = "JSON کامل کپی شد؛ هنوز در کاتالوگ عمومی منتشر نشده است."
            }, modifier = Modifier.fillMaxWidth()) { Text("فقط کپی JSON") }
        }
    }
}

@Composable
private fun PlayerDialog(title: String, streamUrl: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    val exoPlayer = remember { ExoPlayer.Builder(context).build().apply { playWhenReady = false } }
    DisposableEffect(exoPlayer) { onDispose { exoPlayer.release() } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.92f).padding(12.dp)
            .background(surface, RoundedCornerShape(22.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, null, tint = Color.White) }
            }
            AndroidView(factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = exoPlayer
                    useController = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                }
            }, update = { it.player = exoPlayer },
                modifier = Modifier.fillMaxWidth().weight(1f).background(Color.Black, RoundedCornerShape(12.dp)))
            LaunchedEffect(streamUrl) {
                val uri = runCatching { Uri.parse(streamUrl) }.getOrNull()
                if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank()) {
                    error = "نشانی پخش امن معتبر نیست."
                } else runCatching {
                    val path = uri.path.orEmpty().lowercase()
                    val item = when {
                        path.endsWith(".m3u8") -> MediaItem.Builder().setUri(uri).setMimeType("application/x-mpegURL").build()
                        path.endsWith(".mpd") -> MediaItem.Builder().setUri(uri).setMimeType("application/dash+xml").build()
                        else -> MediaItem.fromUri(uri)
                    }
                    exoPlayer.setMediaItem(item)
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                }.onFailure { error = "آماده‌سازی پخش انجام نشد؛ لینک مستقیم یا فرمت منبع پشتیبانی نمی‌شود." }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
        }
    }
}
