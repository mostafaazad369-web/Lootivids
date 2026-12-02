package com.looti.player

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

private val bg = Color(0xFF09070F)
private val surface = Color(0xFF191321)
private val purple = Color(0xFF9B5CFF)
private val muted = Color(0xFFB7AFC5)
private val apiClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(10, TimeUnit.SECONDS)
    .build()
private val mainHandler = Handler(Looper.getMainLooper())
private const val STATIC_CATALOG_URL = "https://raw.githubusercontent.com/mostafaazad369-web/Lootivids/development/looti-player-rebuild/catalog/catalog.json"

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
    var tab by remember { mutableStateOf("خانه") }
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Film?>(null) }
    var showAdminLogin by remember { mutableStateOf(false) }
    var adminToken by remember { mutableStateOf<String?>(null) }
    var userToken by remember { mutableStateOf<String?>(null) }
    var username by remember { mutableStateOf<String?>(null) }
    var accessGranted by remember { mutableStateOf(false) }
    var films by remember { mutableStateOf<List<Film>>(emptyList()) }
    var seasons by remember { mutableStateOf<List<Season>>(emptyList()) }
    var episodes by remember { mutableStateOf<List<Episode>>(emptyList()) }
    var catalogLoading by remember { mutableStateOf(false) }
    var catalogError by remember { mutableStateOf<String?>(null) }

    fun refreshCatalog() {
        catalogLoading = true
        val request = Request.Builder().url(STATIC_CATALOG_URL).get().build()
        apiClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                mainHandler.post { catalogLoading = false; catalogError = "دریافت فهرست عمومی ممکن نشد؛ اتصال اینترنت را بررسی کنید." }
            }
            override fun onResponse(call: Call, response: Response) {
                val status = response.code
                val payload = response.use { it.body?.string().orEmpty() }
                mainHandler.post {
                    catalogLoading = false
                    if (status !in 200..299) catalogError = "فهرست محتوا در دسترس نیست."
                    else runCatching {
                        val root = JSONObject(payload)
                        val items = root.optJSONArray("items")
                        films = if (items == null) emptyList() else (0 until items.length()).mapNotNull { i ->
                            items.optJSONObject(i)?.takeIf { it.optBoolean("published", true) }?.let { item ->
                                val stream = item.optString("stream_url").takeIf { it.startsWith("https://") }
                                Film(item.optString("id"), item.optString("title"), item.optString("kind"),
                                    item.optInt("release_year").takeIf { it > 0 }?.toString() ?: "", stream)
                            }
                        }
                        val seasonRows = root.optJSONArray("seasons")
                        seasons = if (seasonRows == null) emptyList() else (0 until seasonRows.length()).mapNotNull { i ->
                            seasonRows.optJSONObject(i)?.let { row ->
                                Season(row.optString("id"), row.optString("series_id"), row.optInt("season_number"), row.optString("title"))
                            }
                        }
                        val episodeRows = root.optJSONArray("episodes")
                        episodes = if (episodeRows == null) emptyList() else (0 until episodeRows.length()).mapNotNull { i ->
                            episodeRows.optJSONObject(i)?.takeIf { it.optBoolean("published", true) }?.let { row ->
                                Episode(row.optString("id"), row.optString("season_id"), row.optInt("episode_number"),
                                    row.optString("title"), row.optInt("duration_seconds").takeIf { it > 0 },
                                    row.optString("stream_url").takeIf { it.startsWith("https://") })
                            }
                        }
                        accessGranted = true
                        catalogError = null
                    }.onFailure { catalogError = "ساختار فایل کاتالوگ معتبر نیست." }
                }
            }
        })
    }

    LaunchedEffect(Unit) { refreshCatalog() }

    MaterialTheme(colorScheme = darkColorScheme(primary = purple, background = bg, surface = surface)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            if (adminToken != null) {
                AdminDashboard(token = adminToken!!, onLogout = { adminToken = null })
            } else {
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
                            Column(Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { showAdminLogin = true }) }) {
                                Text("LOOTI", color = purple, fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                                Text("دنیای تماشای تو", color = muted, fontSize = 12.sp)
                            }
                            IconButton(onClick = { refreshCatalog() }) {
                                Icon(Icons.Default.Refresh, null, tint = Color.White)
                            }
                        }
                        if (tab == "حساب") {
                            UserAccountPanel(userToken, username, accessGranted,
                                onAuthenticated = { token, name -> userToken = token; username = name; tab = "حساب" },
                                onLogout = { userToken = null; username = null; films = emptyList(); accessGranted = false },
                                onAccessGranted = { userToken?.let(::refreshCatalog) })
                        } else {
                            if (tab == "جستجو") OutlinedTextField(search, { search = it },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                                placeholder = { Text("نام فیلم یا سریال…") }, singleLine = true)
                            if (false) {
                                Card(Modifier.fillMaxWidth().padding(16.dp), colors = CardDefaults.cardColors(containerColor = surface)) {
                                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("برای تماشای محتوای لوتی وارد حساب شوید", color = Color.White, fontWeight = FontWeight.Bold)
                                        Text("پس از ورود، کد دسترسی خود را در بخش حساب فعال کنید.", color = muted)
                                        Button(onClick = { tab = "حساب" }) { Text("ورود و فعال‌سازی") }
                                    }
                                }
                            } else {
                                if (catalogLoading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = purple)
                                catalogError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
                                if (films.isEmpty() && !catalogLoading) Text("هنوز محتوای منتشرشده‌ای در کاتالوگ نیست.", color = muted, modifier = Modifier.padding(20.dp))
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
                    }
                }
                if (showAdminLogin) {
                    val context = LocalContext.current
                    AlertDialog(
                        onDismissRequest = { showAdminLogin = false },
                        title = { Text("مدیریت کاتالوگ") },
                        text = { Text("برای افزودن یا ویرایش لینک‌ها، فایل عمومی کاتالوگ را در GitHub ویرایش کنید. این روش هیچ سرور یا دیتابیسی لازم ندارد.") },
                        confirmButton = {
                            TextButton(onClick = {
                                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/mostafaazad369-web/Lootivids/edit/development/looti-player-rebuild/catalog/catalog.json")))
                                showAdminLogin = false
                            }) { Text("ویرایش کاتالوگ") }
                        },
                        dismissButton = { TextButton(onClick = { showAdminLogin = false }) { Text("بستن") } }
                    )
                }
                selected?.let { film ->
                    if ((film.type == "movie" || film.type == "episode") && film.streamUrl != null)
                        PlayerDialog(film.title, film.streamUrl, onDismiss = { selected = null })
                    else if (film.type == "series") {
                        SeriesDialog(film, seasons.filter { it.seriesId == film.id }, episodes,
                            onPlay = { episode ->
                                selected = null
                                if (episode.streamUrl != null) selected = Film(episode.id, episode.title, "episode", "", episode.streamUrl)
                            }, onDismiss = { selected = null })
                    } else AlertDialog(onDismissRequest = { selected = null }, title = { Text(film.title) },
                        text = { Text("نشانی پخش برای این فیلم هنوز ثبت نشده است.") },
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
                        val seasonEpisodes = episodes.filter { it.seasonId == season.id }.sortedBy { it.number }
                        if (seasonEpisodes.isEmpty()) Text("قسمت منتشرشده‌ای وجود ندارد.", color = muted, fontSize = 12.sp)
                        seasonEpisodes.forEach { episode ->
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
private fun UserAccountPanel(
    token: String?, currentUsername: String?, accessGranted: Boolean,
    onAuthenticated: (String, String) -> Unit, onLogout: () -> Unit, onAccessGranted: () -> Unit
) {
    var registerMode by remember { mutableStateOf(false) }
    var username by remember(token) { mutableStateOf(currentUsername.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var accessCode by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("حساب کاربری", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (token == null) {
            Text(if (registerMode) "ساخت حساب جدید" else "ورود به لوتی", color = muted)
            OutlinedTextField(username, { username = it; error = null }, modifier = Modifier.fillMaxWidth(),
                label = { Text("نام کاربری") }, singleLine = true)
            OutlinedTextField(password, { password = it; error = null }, modifier = Modifier.fillMaxWidth(),
                label = { Text("رمز عبور") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(enabled = !busy && username.trim().length >= 3 && password.length >= 8, onClick = {
                if (!validHttpsBaseUrl(BuildConfig.API_BASE_URL)) {
                    error = "نشانی امن سرور تنظیم نشده است؛ امکان ثبت‌نام یا ورود وجود ندارد."
                    return@Button
                }
                busy = true; error = null
                val route = if (registerMode) "/api/auth/register" else "/api/auth/login"
                val body = JSONObject().put("username", username.trim()).put("password", password)
                    .toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder().url(BuildConfig.API_BASE_URL.trimEnd('/') + route).post(body).build()
                apiClient.newCall(request).enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) { mainHandler.post { busy = false; error = "ارتباط با سرور برقرار نشد." } }
                    override fun onResponse(call: Call, response: Response) {
                        val status = response.code; val payload = response.use { it.body?.string().orEmpty() }
                        mainHandler.post {
                            busy = false; val data = runCatching { JSONObject(payload) }.getOrNull()
                            val authToken = data?.optString("token")?.takeIf { it.isNotBlank() }
                            if (status in 200..299 && authToken != null) {
                                onAuthenticated(authToken, data?.optJSONObject("user")?.optString("username") ?: username.trim())
                                message = if (registerMode) "ثبت‌نام با موفقیت انجام شد. اکنون کد دسترسی را وارد کنید." else "ورود با موفقیت انجام شد."
                                registerMode = false
                                password = ""
                            } else error = data?.optString("error")?.takeIf { it.isNotBlank() } ?: "ورود یا ثبت‌نام ناموفق بود."
                        }
                    }
                })
            }) { Text(if (busy) "در حال بررسی…" else if (registerMode) "ثبت‌نام" else "ورود") }
            TextButton(onClick = { registerMode = !registerMode; error = null }) {
                Text(if (registerMode) "قبلاً حساب دارم؛ ورود" else "حساب ندارم؛ ثبت‌نام")
            }
        } else {
            Text("کاربر: " + (currentUsername ?: "حساب فعال"), color = Color.White)
            Text(if (accessGranted) "دسترسی محتوا فعال است" else "برای تماشای محتوا کد دسترسی لازم است",
                color = if (accessGranted) Color(0xFF75D69A) else muted)
            if (!accessGranted) {
                OutlinedTextField(accessCode, { value -> accessCode = value.filter(Char::isDigit).take(6); error = null },
                    modifier = Modifier.fillMaxWidth(), label = { Text("کد دسترسی شش‌رقمی") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Button(enabled = !busy && accessCode.length == 6, onClick = {
                    busy = true; error = null
                    val body = JSONObject().put("code", accessCode).toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                    val request = Request.Builder().url(BuildConfig.API_BASE_URL.trimEnd('/') + "/api/access-codes/redeem")
                        .header("Authorization", "Bearer " + token).post(body).build()
                    apiClient.newCall(request).enqueue(object : Callback {
                        override fun onFailure(call: Call, e: IOException) { mainHandler.post { busy = false; error = "ارتباط با سرور برقرار نشد." } }
                        override fun onResponse(call: Call, response: Response) {
                            val payload = response.use { it.body?.string().orEmpty() }
                            mainHandler.post {
                                busy = false
                                if (response.isSuccessful) { accessCode = ""; message = "کد با موفقیت فعال شد."; onAccessGranted() }
                                else error = runCatching { JSONObject(payload).optString("error") }.getOrNull()
                                    ?.takeIf { it.isNotBlank() } ?: "فعال‌سازی کد انجام نشد."
                            }
                        }
                    })
                }) { Text(if (busy) "در حال بررسی…" else "فعال‌سازی کد") }
            }
            message?.let { Text(it, color = Color(0xFF75D69A)) }
            TextButton(onClick = onLogout) { Text("خروج از حساب") }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun AdminLoginDialog(
    apiBaseUrl: String,
    onDismiss: () -> Unit,
    onAuthenticated: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val endpointConfigured = validHttpsBaseUrl(apiBaseUrl)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ورود مدیر") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (endpointConfigured) "احراز هویت مستقیماً توسط سرور انجام می‌شود."
                    else "نشانی امن Backend در تنظیمات Build تعریف نشده است.",
                    color = muted
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    label = { Text("رمز مدیر") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = endpointConfigured && password.length >= 12 && !loading,
                onClick = {
                    loading = true
                    error = null
                    val body = JSONObject().put("password", password)
                        .toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                    val request = Request.Builder()
                        .url(apiBaseUrl.trimEnd('/') + "/api/admin/session")
                        .post(body)
                        .build()
                    apiClient.newCall(request).enqueue(object : Callback {
                        override fun onFailure(call: Call, e: IOException) {
                            mainHandler.post {
                                loading = false
                                error = "ارتباط امن با سرور برقرار نشد."
                            }
                        }
                        override fun onResponse(call: Call, response: Response) {
                            val payload = response.use { it.body?.string().orEmpty() }
                            val token = runCatching { JSONObject(payload).optString("token").takeIf(String::isNotBlank) }.getOrNull()
                            mainHandler.post {
                                loading = false
                                if (response.isSuccessful && token != null) onAuthenticated(token)
                                else error = runCatching { JSONObject(payload).optString("error") }
                                    .getOrNull()?.takeIf(String::isNotBlank) ?: "ورود مدیر ناموفق بود."
                            }
                        }
                    })
                }
            ) { Text(if (loading) "در حال بررسی…" else "ورود") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@Composable
private fun AdminDashboard(token: String, onLogout: () -> Unit) {
    var overview by remember { mutableStateOf<JSONObject?>(null) }
    var mediaItems by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var seasonRows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var episodeRows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var selectedSeriesId by remember { mutableStateOf("") }
    var selectedSeasonId by remember { mutableStateOf("") }
    var seasonNumber by remember { mutableStateOf("1") }
    var seasonTitle by remember { mutableStateOf("") }
    var episodeNumber by remember { mutableStateOf("1") }
    var episodeTitle by remember { mutableStateOf("") }
    var episodeUrl by remember { mutableStateOf("") }
    var editingSeasonId by remember { mutableStateOf<String?>(null) }
    var editingSeasonNumber by remember { mutableStateOf("") }
    var editingSeasonTitle by remember { mutableStateOf("") }
    var editingEpisodeId by remember { mutableStateOf<String?>(null) }
    var editingEpisodeNumber by remember { mutableStateOf("") }
    var editingEpisodeTitle by remember { mutableStateOf("") }
    var editingEpisodeUrl by remember { mutableStateOf("") }
    var editingEpisodePublished by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("") }
    var editingMediaId by remember { mutableStateOf<String?>(null) }
    var editingMediaTitle by remember { mutableStateOf("") }
    var editingMediaUrl by remember { mutableStateOf("") }
    var editingMediaPublished by remember { mutableStateOf(false) }
    var editingMediaIsMovie by remember { mutableStateOf(true) }
    var kind by remember { mutableStateOf("movie") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }

    fun loadOverview() {
        val request = Request.Builder()
            .url(BuildConfig.API_BASE_URL.trimEnd('/') + "/api/admin/overview")
            .header("Authorization", "Bearer $token").get().build()
        apiClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                mainHandler.post { loading = false; error = "دریافت اطلاعات مدیریتی ممکن نشد." }
            }
            override fun onResponse(call: Call, response: Response) {
                val payload = response.use { it.body?.string().orEmpty() }
                mainHandler.post {
                    loading = false
                    if (response.isSuccessful) overview = runCatching { JSONObject(payload) }.getOrNull()
                    else error = "نشست مدیر معتبر نیست یا دسترسی رد شده است."
                }
            }
        })
    }

    fun loadCatalog() {
        val request = Request.Builder()
            .url(BuildConfig.API_BASE_URL.trimEnd('/') + "/api/admin/catalog")
            .header("Authorization", "Bearer $token").get().build()
        apiClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                mainHandler.post { error = "دریافت فهرست محتوا انجام نشد." }
            }
            override fun onResponse(call: Call, response: Response) {
                val payload = response.use { it.body?.string().orEmpty() }
                mainHandler.post {
                    if (response.isSuccessful) {
                        val rows = runCatching { JSONObject(payload).optJSONArray("items") }.getOrNull()
                        mediaItems = if (rows == null) emptyList() else
                            (0 until rows.length()).mapNotNull { index -> rows.optJSONObject(index) }
                        val seasonArray = runCatching { JSONObject(payload).optJSONArray("seasons") }.getOrNull()
                        seasonRows = if (seasonArray == null) emptyList() else (0 until seasonArray.length()).mapNotNull { seasonArray.optJSONObject(it) }
                        val episodeArray = runCatching { JSONObject(payload).optJSONArray("episodes") }.getOrNull()
                        episodeRows = if (episodeArray == null) emptyList() else (0 until episodeArray.length()).mapNotNull { episodeArray.optJSONObject(it) }
                        if (selectedSeriesId.isBlank()) selectedSeriesId = mediaItems.firstOrNull { it.optString("kind") == "series" }?.optString("id").orEmpty()
                        if (selectedSeasonId.isBlank()) selectedSeasonId = seasonRows.firstOrNull { it.optString("series_id") == selectedSeriesId }?.optString("id").orEmpty()
                    } else error = "دسترسی به فهرست محتوا رد شد."
                }
            }
        })
    }

    fun mutateCatalog(method: String, path: String, body: JSONObject? = null) {
        saving = true
        val requestBody = body?.toString()?.toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url(BuildConfig.API_BASE_URL.trimEnd('/') + "/api/admin/catalog" + path)
            .header("Authorization", "Bearer $token")
            .method(method, if (method == "DELETE") null else requestBody)
            .build()
        apiClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                mainHandler.post { saving = false; error = "ذخیره تغییرات انجام نشد." }
            }
            override fun onResponse(call: Call, response: Response) {
                val ok = response.use { it.isSuccessful }
                mainHandler.post {
                    saving = false
                    if (ok) {
                        error = null
                        loadCatalog()
                        loadOverview()
                    } else error = "سرور تغییرات محتوا را نپذیرفت."
                }
            }
        })
    }

    LaunchedEffect(token) { loadOverview(); loadCatalog() }
    DisposableEffect(token) {
        val autoLock = Runnable { onLogout() }
        mainHandler.postDelayed(autoLock, 30 * 60 * 1000L)
        onDispose { mainHandler.removeCallbacks(autoLock) }
    }

    Column(
        Modifier.fillMaxSize().background(bg).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("مدیریت Looti", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("پنل خصوصی مدیر", color = muted, fontSize = 12.sp)
            }
            TextButton(onClick = onLogout) { Text("خروج امن") }
        }
        if (loading) CircularProgressIndicator(color = purple)
        overview?.let {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminMetric("کاربران", it.optInt("users").toString())
                AdminMetric("کدهای فعال", it.optInt("activeCodes").toString())
            }
        }
        Text("مدیریت فیلم و سریال", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = title, onValueChange = { title = it },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("عنوان محتوا") }
        )
        if (kind == "movie") {
            OutlinedTextField(
                value = streamUrl, onValueChange = { streamUrl = it },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("نشانی امن پخش فیلم (HTTPS)") }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = kind == "movie", onClick = { kind = "movie" }, label = { Text("فیلم") })
            FilterChip(selected = kind == "series", onClick = { kind = "series" }, label = { Text("سریال") })
            Spacer(Modifier.weight(1f))
            Button(
                enabled = title.isNotBlank() && !saving,
                onClick = {
                    val payload = JSONObject().put("kind", kind).put("title", title.trim())
                    if (kind == "movie" && streamUrl.isNotBlank()) payload.put("stream_url", streamUrl.trim())
                    mutateCatalog("POST", "", payload)
                    title = ""
                    streamUrl = ""
                }
            ) { Text(if (saving) "در حال ذخیره…" else "افزودن") }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(mediaItems, key = { it.optString("id") }) { item ->
                Card(colors = CardDefaults.cardColors(containerColor = surface), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(item.optString("title"), color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(if (item.optString("kind") == "series") "سریال" else "فیلم", color = muted, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                editingMediaId = item.optString("id")
                                editingMediaTitle = item.optString("title")
                                editingMediaUrl = item.optString("stream_url")
                                editingMediaPublished = item.optBoolean("published")
                                editingMediaIsMovie = item.optString("kind") == "movie"
                            }, enabled = !saving) { Text("ویرایش لینک") }
                            TextButton(onClick = {
                                mutateCatalog(
                                    "PATCH", "/" + item.optString("id"),
                                    JSONObject().put("published", !item.optBoolean("published"))
                                )
                            }, enabled = !saving) {
                                Text(if (item.optBoolean("published")) "پیش‌نویس کردن" else "انتشار")
                            }
                            TextButton(onClick = {
                                mutateCatalog("DELETE", "/" + item.optString("id"))
                            }, enabled = !saving) { Text("حذف", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().background(surface, RoundedCornerShape(14.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("مدیریت فصل و قسمت", color = Color.White, fontWeight = FontWeight.Bold)
                    val seriesOptions = mediaItems.filter { it.optString("kind") == "series" }
                    var seriesMenu by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { seriesMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(seriesOptions.firstOrNull { it.optString("id") == selectedSeriesId }?.optString("title") ?: "انتخاب سریال")
                        }
                        DropdownMenu(expanded = seriesMenu, onDismissRequest = { seriesMenu = false }) {
                            seriesOptions.forEach { series ->
                                DropdownMenuItem(text = { Text(series.optString("title")) }, onClick = {
                                    selectedSeriesId = series.optString("id")
                                    selectedSeasonId = seasonRows.firstOrNull { it.optString("series_id") == selectedSeriesId }?.optString("id").orEmpty()
                                    seriesMenu = false
                                })
                            }
                        }
                    }
                    OutlinedTextField(seasonNumber, { seasonNumber = it.filter(Char::isDigit).take(4) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("شماره فصل") }, singleLine = true)
                    OutlinedTextField(seasonTitle, { seasonTitle = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("عنوان فصل (اختیاری)") }, singleLine = true)
                    Button(enabled = selectedSeriesId.isNotBlank() && seasonNumber.toIntOrNull() != null && !saving,
                        onClick = {
                            mutateCatalog("POST", "/seasons", JSONObject().put("series_id", selectedSeriesId)
                                .put("season_number", seasonNumber.toInt()).put("title", seasonTitle.trim()))
                            seasonTitle = ""
                        }, modifier = Modifier.fillMaxWidth()) { Text("افزودن فصل") }
                    val relevantSeasons = seasonRows.filter { it.optString("series_id") == selectedSeriesId }
                    relevantSeasons.forEach { season ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("فصل " + season.optInt("season_number") + " • " + season.optString("title"),
                                color = muted, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                editingSeasonId = season.optString("id")
                                editingSeasonNumber = season.optInt("season_number").toString()
                                editingSeasonTitle = season.optString("title")
                            }, enabled = !saving) { Text("ویرایش") }
                            TextButton(onClick = { mutateCatalog("DELETE", "/seasons/" + season.optString("id")) },
                                enabled = !saving) { Text("حذف", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    var seasonMenu by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { seasonMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(relevantSeasons.firstOrNull { it.optString("id") == selectedSeasonId }?.let {
                                "فصل " + it.optInt("season_number")
                            } ?: "انتخاب فصل برای قسمت")
                        }
                        DropdownMenu(expanded = seasonMenu, onDismissRequest = { seasonMenu = false }) {
                            relevantSeasons.forEach { season ->
                                DropdownMenuItem(text = { Text("فصل " + season.optInt("season_number")) }, onClick = {
                                    selectedSeasonId = season.optString("id"); seasonMenu = false
                                })
                            }
                        }
                    }
                    OutlinedTextField(episodeNumber, { episodeNumber = it.filter(Char::isDigit).take(4) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("شماره قسمت") }, singleLine = true)
                    OutlinedTextField(episodeTitle, { episodeTitle = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("عنوان قسمت") }, singleLine = true)
                    OutlinedTextField(episodeUrl, { episodeUrl = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("نشانی امن قسمت (HTTPS)") }, singleLine = true)
                    Button(enabled = selectedSeasonId.isNotBlank() && episodeNumber.toIntOrNull() != null &&
                        episodeTitle.isNotBlank() && validHttpsBaseUrl(episodeUrl) && !saving,
                        onClick = {
                            mutateCatalog("POST", "/episodes", JSONObject().put("season_id", selectedSeasonId)
                                .put("episode_number", episodeNumber.toInt()).put("title", episodeTitle.trim())
                                .put("stream_url", episodeUrl.trim()).put("published", true))
                            episodeTitle = ""; episodeUrl = ""
                        }, modifier = Modifier.fillMaxWidth()) { Text("افزودن و انتشار قسمت") }
                    episodeRows.filter { it.optString("season_id") == selectedSeasonId }.sortedBy { it.optInt("episode_number") }.forEach { episode ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${episode.optInt("episode_number")}. ${episode.optString("title")}", color = Color.White, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                editingEpisodeId = episode.optString("id")
                                editingEpisodeNumber = episode.optInt("episode_number").toString()
                                editingEpisodeTitle = episode.optString("title")
                                editingEpisodeUrl = episode.optString("stream_url")
                                editingEpisodePublished = episode.optBoolean("published")
                            }, enabled = !saving) { Text("ویرایش") }
                            TextButton(onClick = {
                                mutateCatalog("PATCH", "/episodes/" + episode.optString("id"),
                                    JSONObject().put("published", !episode.optBoolean("published")))
                            }, enabled = !saving) {
                                Text(if (episode.optBoolean("published")) "پیش‌نویس" else "انتشار")
                            }
                            TextButton(onClick = { mutateCatalog("DELETE", "/episodes/" + episode.optString("id")) }, enabled = !saving) {
                                Text("حذف", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = { loadOverview(); loadCatalog() }, enabled = !saving) {
            Icon(Icons.Default.Refresh, null)
            Spacer(Modifier.width(8.dp))
            Text("به‌روزرسانی")
        }

        editingMediaId?.let { id ->
            AlertDialog(
                onDismissRequest = { if (!saving) editingMediaId = null },
                title = { Text(if (editingMediaIsMovie) "ویرایش فیلم و لینک مستقیم" else "ویرایش سریال") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            editingMediaTitle, { editingMediaTitle = it },
                            label = { Text("عنوان") }, singleLine = true
                        )
                        if (editingMediaIsMovie) {
                            OutlinedTextField(
                                editingMediaUrl, { editingMediaUrl = it },
                                label = { Text("لینک مستقیم HTTPS (MP4 / M3U8 / MPD)") },
                                singleLine = true
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = editingMediaPublished, onCheckedChange = { editingMediaPublished = it })
                            Text("نمایش در اپلیکیشن")
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !saving && editingMediaTitle.isNotBlank() &&
                            (!editingMediaIsMovie || editingMediaUrl.isBlank() || validHttpsBaseUrl(editingMediaUrl)),
                        onClick = {
                            val payload = JSONObject()
                                .put("title", editingMediaTitle.trim())
                                .put("published", editingMediaPublished)
                            if (editingMediaIsMovie) {
                                payload.put("stream_url", editingMediaUrl.trim().ifBlank { JSONObject.NULL })
                            }
                            mutateCatalog("PATCH", "/" + id, payload)
                            editingMediaId = null
                        }
                    ) { Text("ذخیره") }
                },
                dismissButton = {
                    TextButton(onClick = { editingMediaId = null }, enabled = !saving) { Text("انصراف") }
                }
            )
        }

        editingSeasonId?.let { id ->
            AlertDialog(onDismissRequest = { editingSeasonId = null },
                title = { Text("ویرایش فصل") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(editingSeasonNumber, { editingSeasonNumber = it.filter(Char::isDigit).take(4) },
                            label = { Text("شماره فصل") }, singleLine = true)
                        OutlinedTextField(editingSeasonTitle, { editingSeasonTitle = it },
                            label = { Text("عنوان فصل") }, singleLine = true)
                    }
                },
                confirmButton = {
                    TextButton(enabled = !saving && editingSeasonNumber.toIntOrNull() != null,
                        onClick = {
                            mutateCatalog("PATCH", "/seasons/" + id,
                                JSONObject().put("season_number", editingSeasonNumber.toInt())
                                    .put("title", editingSeasonTitle.trim()))
                            editingSeasonId = null
                        }) { Text("ذخیره") }
                },
                dismissButton = { TextButton(onClick = { editingSeasonId = null }) { Text("انصراف") } }
            )
        }
        editingEpisodeId?.let { id ->
            AlertDialog(onDismissRequest = { editingEpisodeId = null },
                title = { Text("ویرایش قسمت") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(editingEpisodeNumber, { editingEpisodeNumber = it.filter(Char::isDigit).take(5) },
                            label = { Text("شماره قسمت") }, singleLine = true)
                        OutlinedTextField(editingEpisodeTitle, { editingEpisodeTitle = it },
                            label = { Text("عنوان قسمت") }, singleLine = true)
                        OutlinedTextField(editingEpisodeUrl, { editingEpisodeUrl = it },
                            label = { Text("نشانی پخش HTTPS") }, singleLine = true)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = editingEpisodePublished, onCheckedChange = { editingEpisodePublished = it })
                            Text("انتشار قسمت")
                        }
                    }
                },
                confirmButton = {
                    TextButton(enabled = !saving && editingEpisodeNumber.toIntOrNull() != null &&
                        editingEpisodeTitle.isNotBlank() && (editingEpisodeUrl.isBlank() || validHttpsBaseUrl(editingEpisodeUrl)),
                        onClick = {
                            val payload = JSONObject().put("episode_number", editingEpisodeNumber.toInt())
                                .put("title", editingEpisodeTitle.trim()).put("published", editingEpisodePublished)
                            payload.put("stream_url", editingEpisodeUrl.trim().ifBlank { JSONObject.NULL })
                            mutateCatalog("PATCH", "/episodes/" + id, payload)
                            editingEpisodeId = null
                        }) { Text("ذخیره") }
                },
                dismissButton = { TextButton(onClick = { editingEpisodeId = null }) { Text("انصراف") } }
            )
        }
    }
}

@Composable
private fun AdminMetric(label: String, value: String) {
    Card(colors = CardDefaults.cardColors(containerColor = surface), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = muted)
            Text(value, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

private fun validHttpsBaseUrl(value: String): Boolean = runCatching {
    val uri = URI(value.trim())
    uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() &&
        uri.userInfo == null && uri.fragment == null
}.getOrDefault(false)

@Composable
private fun PlayerDialog(title: String, streamUrl: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    val player = remember {
        ExoPlayer.Builder(context).build().apply { playWhenReady = false }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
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


            LaunchedEffect(streamUrl) {
                val uri = runCatching { Uri.parse(streamUrl) }.getOrNull()
                if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank()) error = "نشانی پخش امن معتبر نیست."
                else runCatching {
                    // Explicit MIME types keep HLS/DASH detection reliable for signed URLs
                    // whose query strings contain tokens or extension-like parameters.
                    val path = uri.path.orEmpty().lowercase()
                    val mediaItem = when {
                        path.endsWith(".m3u8") -> MediaItem.Builder().setUri(uri)
                            .setMimeType("application/x-mpegURL").build()
                        path.endsWith(".mpd") -> MediaItem.Builder().setUri(uri)
                            .setMimeType("application/dash+xml").build()
                        else -> MediaItem.fromUri(uri) // MP4 and other progressive media
                    }
                    player.setMediaItem(mediaItem)
                    player.prepare()
                    player.playWhenReady = true
                }.onFailure { error = "آماده‌سازی پخش انجام نشد؛ لینک مستقیم یا فرمت منبع پشتیبانی نمی‌شود." }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
        }
    }
}
