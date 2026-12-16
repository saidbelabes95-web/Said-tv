package com.saidtv.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import android.content.Context
import org.json.JSONObject
import java.util.Locale

private val Navy = Color(0xFF071426)
private val Panel = Color(0xFF10243D)
private val Gold = Color(0xFFE5B84B)
private val Muted = Color(0xFF9FB0C5)

private data class CatalogItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val streamUrl: String? = null
)

private fun loadCatalog(context: Context): List<CatalogItem> {
    return try {
        val json = context.assets.open("catalog.json").bufferedReader().use { it.readText() }
        val root = JSONObject(json)
        val items = mutableListOf<CatalogItem>()

        val channels = root.optJSONArray("channels") ?: org.json.JSONArray()
        for (index in 0 until channels.length()) {
            val channel = channels.optJSONObject(index) ?: continue
            val streamUrl = channel.optString("streamUrl").takeUnless {
                it.isBlank() || it.contains("YOUR-LICENSED-HOST")
            }
            items.add(
                CatalogItem(
                    id = channel.optString("id"),
                    title = channel.optString("name", "قناة مرخصة"),
                    subtitle = listOf(
                        "قناة مباشرة",
                        channel.optString("country").takeIf { it.isNotBlank() },
                        channel.optString("language").takeIf { it.isNotBlank() }
                    ).filterNotNull().joinToString(" • "),
                    category = "channel",
                    streamUrl = streamUrl
                )
            )
        }

        val movies = root.optJSONArray("movies") ?: org.json.JSONArray()
        for (index in 0 until movies.length()) {
            val movie = movies.optJSONObject(index) ?: continue
            val playbackUrl = movie.optString("playbackUrl").takeUnless {
                it.isBlank() || it.contains("YOUR-LICENSED-HOST")
            }
            items.add(
                CatalogItem(
                    id = movie.optString("id"),
                    title = movie.optString("title", "فيلم مرخص"),
                    subtitle = "فيلم مرخص • مصدر قانوني",
                    category = "movie",
                    streamUrl = playbackUrl
                )
            )
        }
        items
    } catch (_: Exception) {
        emptyList()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SaidTvApp() }
    }
}

@Composable
private fun SaidTvApp() {
    var tab by remember { mutableStateOf("home") }
    var selected by remember { mutableStateOf<CatalogItem?>(null) }
    var search by remember { mutableStateOf("") }
    val context = LocalContext.current
    val catalog = remember(context) { loadCatalog(context) }
    val preferences = remember(context) {
        context.getSharedPreferences("said_tv_preferences", Context.MODE_PRIVATE)
    }
    val favorites = remember {
        mutableStateListOf<String>().apply {
            addAll(preferences.getStringSet("favorite_ids", emptySet()) ?: emptySet())
        }
    }
    fun updateFavorite(id: String) {
        if (favorites.contains(id)) favorites.remove(id) else favorites.add(id)
        preferences.edit().putStringSet("favorite_ids", favorites.toSet()).apply()
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Gold,
            secondary = Color(0xFF22B8F0),
            background = Navy,
            surface = Panel,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(Modifier.fillMaxSize(), color = Navy) {
                if (selected != null) {
                    PlayerScreen(item = selected!!, onBack = { selected = null })
                } else {
                    Scaffold(
                        containerColor = Navy,
                        bottomBar = {
                            NavigationBar(containerColor = Panel, contentColor = Color.White) {
                                NavItem("home", "الرئيسية", Icons.Default.Home, tab) { tab = it }
                                NavItem("channels", "القنوات", Icons.Default.LiveTv, tab) { tab = it }
                                NavItem("movies", "الأفلام", Icons.Default.Movie, tab) { tab = it }
                                NavItem("favorites", "المفضلة", Icons.Default.Favorite, tab) { tab = it }
                            }
                        }
                    ) { padding ->
                        Column(Modifier.fillMaxSize().padding(padding)) {
                            Header()
                            SearchBox(value = search, onValueChange = { search = it })
                            val visible = when (tab) {
                                "channels" -> catalog.filter { it.category == "channel" }
                                "movies" -> catalog.filter { it.category == "movie" }
                                "favorites" -> catalog.filter { favorites.contains(it.id) }
                                else -> catalog
                            }.filter { it.title.lowercase(Locale.getDefault()).contains(search.lowercase(Locale.getDefault())) }
                            if (tab == "home") {
                                WelcomePanel()
                                SectionTitle("القنوات والأفلام")
                            } else {
                                SectionTitle(when (tab) {
                                    "channels" -> "القنوات العالمية"
                                    "movies" -> "الأفلام والمسلسلات"
                                    else -> "المفضلة"
                                })
                            }
                            if (visible.isEmpty()) {
                                EmptyState(if (tab == "favorites") "لم تضف عناصر إلى المفضلة بعد" else "لا توجد نتائج حالياً")
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(visible, key = { it.id }) { item ->
                                        CatalogCard(
                                            item = item,
                                            isFavorite = favorites.contains(item.id),
                                            onFavorite = { updateFavorite(item.id) },
                                            onClick = { selected = item }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavItem(key: String, label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: String, onSelect: (String) -> Unit) {
    val active = selected == key
    val itemColor = if (active) Gold else Muted

    Column(
        modifier = Modifier
            .fillMaxWidth(0.25f)
            .clickable { onSelect(key) }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = itemColor)
        Text(label, color = itemColor, fontSize = 11.sp)
    }
}

@Composable
private fun Header() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text("Said TV", color = Gold, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            Text("World TV & Movies", color = Muted, fontSize = 12.sp)
        }
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(
                Brush.linearGradient(listOf(Color(0xFF0B5DAA), Color(0xFF071426)))
            ), contentAlignment = Alignment.Center
        ) { Text("▶", color = Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun SearchBox(value: String, onValueChange: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp)).background(Panel).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Search, contentDescription = null, tint = Muted)
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp, textDirection = androidx.compose.ui.text.style.TextDirection.ContentOrRtl),
            cursorBrush = SolidColor(Gold),
            decorationBox = { inner ->
                if (value.isEmpty()) Text("ابحث عن قناة أو فيلم...", color = Muted, fontSize = 14.sp)
                inner()
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun WelcomePanel() {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF123E70), Color(0xFF10243D), Color(0xFF17243A))))
            .padding(18.dp)
    ) {
        Text("عالم الترفيه بين يديك", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("اكتشف القنوات والمحتوى المجاني المتاح بشكل قانوني.", color = Color(0xFFD4E0EE), fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        Text("قنوات مباشرة  •  أفلام  •  مسلسلات", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
}

@Composable
private fun CatalogCard(item: CatalogItem, isFavorite: Boolean, onFavorite: () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel)
            .clickable(onClick = onClick).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF173A5D)), contentAlignment = Alignment.Center) {
            Text(if (item.category == "channel") "TV" else "▶", color = Gold, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(4.dp))
            Text(item.subtitle, color = Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onFavorite) {
            Icon(Icons.Default.Favorite, contentDescription = "المفضلة", tint = if (isFavorite) Gold else Muted)
        }
    }
}

@Composable
private fun EmptyState(message: String) {
    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
        Text(message, color = Muted, textAlign = TextAlign.Center, fontSize = 14.sp)
    }
}

@Composable
private fun PlayerScreen(item: CatalogItem, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Navy)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "رجوع", tint = Color.White) }
            Text(item.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        if (item.streamUrl.isNullOrBlank()) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).padding(16.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(20.dp)) {
                    Text("▶", color = Gold, fontSize = 42.sp)
                    Spacer(Modifier.height(10.dp))
                    Text("لم تتم إضافة رابط بث مرخّص بعد", color = Color.White, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                    Text("أضف رابط HLS أو DASH تملك حق استخدامه.", color = Muted, textAlign = TextAlign.Center, fontSize = 12.sp)
                }
            }
        } else {
            VideoPlayer(item.streamUrl)
        }
        Text(item.subtitle, color = Muted, modifier = Modifier.padding(18.dp), fontSize = 13.sp)
    }
}

@Composable
private fun VideoPlayer(url: String) {
    val context = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(url))
            prepare()
            playWhenReady = false
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(
        factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = true } },
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
    )
}
