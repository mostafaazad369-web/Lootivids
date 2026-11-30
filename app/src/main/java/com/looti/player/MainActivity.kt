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
    var showAdminLogin by remember { mutableStateOf(false) }
    var adminToken by remember { mutableStateOf<String?>(null) }

    MaterialTheme(colorScheme = darkColorScheme(primary = purple, background = bg, surface = surface)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            if (adminToken != null) {
                AdminDashboard(
                    token = adminToken!!,
                    onLogout = { adminToken = null }
                )
            } else {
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
                            Column(
                                Modifier.pointerInput(Unit) {
                                    detectTapGestures(onLongPress = { showAdminLogin = true })
                                }
                            ) {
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
                if (showAdminLogin) {
                    AdminLoginDialog(
                        apiBaseUrl = BuildConfig.API_BASE_URL,
                        onDismiss = { showAdminLogin = false },
                        onAuthenticated = { token ->
                            adminToken = token
                            showAdminLogin = false
                        }
                    )
                }
                selected?.let { film ->
                    PlayerDialog(title = film.title, onDismiss = { selected = null })
                }
            }
        }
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
    var title by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("") }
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
        }
        OutlinedButton(onClick = { loadOverview(); loadCatalog() }, enabled = !saving) {
            Icon(Icons.Default.Refresh, null)
            Spacer(Modifier.width(8.dp))
            Text("به‌روزرسانی")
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
        uri.userInfo == null && uri.query == null && uri.fragment == null
}.getOrDefault(false)

@Composable
private fun PlayerDialog(title: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var source by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var isPrepared by remember { mutableStateOf(false) }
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
                    if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank()) {
                        error = "برای پخش، نشانی HTTPS معتبر وارد کنید."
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
