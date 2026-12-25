package com.rustysound

import android.content.ComponentName
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Blue = Color(0xFF3D8BFF)
private val Back = Color(0xFF080808)
private val CardColor = Color(0xFF1A1A1C)

class MainActivity : ComponentActivity() {
    private lateinit var future: ListenableFuture<MediaController>
    private var player by mutableStateOf<MediaController?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        val token = SessionToken(this, ComponentName(this, PlayerService::class.java))
        future = MediaController.Builder(this, token).buildAsync()
        future.addListener({ player = future.get() }, mainExecutor)
        setContent {
            MaterialTheme(darkColorScheme(primary = Blue, background = Back, surface = Back)) {
                Surface(Modifier.fillMaxSize()) { App(player) }
            }
        }
    }

    override fun onDestroy() {
        MediaController.releaseFuture(future)
        super.onDestroy()
    }
}

private fun play(p: Player?, songs: List<Song>, index: Int) {
    if (p == null || songs.isEmpty()) return
    p.setMediaItems(songs.map {
        MediaItem.Builder().setMediaId(it.uri)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).build()).build()
    }, index, 0L)
    p.prepare()
    p.play()
}

@Composable
fun App(player: Player?) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("rusty", 0) }
    var folder by remember { mutableStateOf(prefs.getString("folder", null)) }
    var playlists by remember { mutableStateOf(loadPlaylists(prefs.getString("playlists", "[]") ?: "[]")) }
    var albumCovers by remember { mutableStateOf(loadAlbumCovers(prefs.getString("albumCovers", "{}") ?: "{}")) }
    var coverTarget by remember { mutableStateOf<String?>(null) }
    var albums by remember { mutableStateOf(emptyList<Album>()) }
    var loading by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<Album?>(null) }
    var openPlaylist by remember { mutableStateOf<String?>(null) }
    var createDialog by remember { mutableStateOf(false) }
    var addToPlaylist by remember { mutableStateOf<String?>(null) }
    var playlistName by remember { mutableStateOf("") }
    var query by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }

    DisposableEffect(player) {
        fun update(p: Player) {
            title = p.currentMediaItem?.mediaMetadata?.title?.toString()
            playing = p.isPlaying
            position = p.currentPosition.coerceAtLeast(0L)
            duration = p.duration.takeIf { it > 0L } ?: 0L
        }
        val listener = object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) = update(p)
        }
        player?.let { update(it); it.addListener(listener) }
        onDispose { player?.removeListener(listener) }
    }
    LaunchedEffect(player, playing) {
        while (playing) {
            player?.let { p ->
                position = p.currentPosition.coerceAtLeast(0L)
                duration = p.duration.takeIf { it > 0L } ?: 0L
            }
            delay(500)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            prefs.edit().putString("folder", uri.toString()).apply()
            folder = uri.toString()
            open = null
            refresh++
        }
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val albumName = coverTarget
        if (uri != null && albumName != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            albumCovers = albumCovers + (albumName to uri.toString())
            prefs.edit().putString("albumCovers", JSONObject(albumCovers).toString()).apply()
        }
        coverTarget = null
    }
    LaunchedEffect(folder, refresh) {
        val f = folder ?: return@LaunchedEffect
        loading = true
        albums = withContext(Dispatchers.IO) {
            runCatching { scan(context, Uri.parse(f)) }.getOrDefault(emptyList())
        }
        loading = false
    }
    BackHandler(open != null || query != null) { if (query != null) query = null else open = null }

    fun savePlaylists(updated: Map<String, List<String>>) {
        playlists = updated
        val json = JSONObject()
        updated.forEach { (name, uris) -> json.put(name, JSONArray(uris)) }
        prefs.edit().putString("playlists", json.toString()).apply()
    }

    if (createDialog) AlertDialog(onDismissRequest = { createDialog = false },
        title = { Text("Yeni çalma listesi") },
        text = { OutlinedTextField(playlistName, { playlistName = it }, label = { Text("Liste adı") }, singleLine = true) },
        confirmButton = { TextButton(onClick = {
            val name = playlistName.trim()
            if (name.isNotEmpty() && name !in playlists) savePlaylists(playlists + (name to emptyList()))
            playlistName = ""; createDialog = false
        }) { Text("Oluştur") } },
        dismissButton = { TextButton(onClick = { createDialog = false }) { Text("İptal") } })
    addToPlaylist?.let { name ->
        AlertDialog(onDismissRequest = { addToPlaylist = null }, title = { Text("Şarkı ekle") },
            text = { LazyColumn { items(albums.flatMap { it.songs }.filter { it.uri !in playlists[name].orEmpty() }) { song ->
                Text(song.title, Modifier.fillMaxWidth().clickable {
                    savePlaylists(playlists + (name to (playlists[name].orEmpty() + song.uri)))
                    addToPlaylist = null
                }.padding(vertical = 12.dp))
            } } }, confirmButton = { TextButton(onClick = { addToPlaylist = null }) { Text("Kapat") } })
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("RustySound", fontSize = 30.sp, modifier = Modifier.weight(1f))
            IconButton({ query = if (query == null) "" else null }) { Icon(Icons.Default.Search, "Ara") }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Menü") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Klasör seç") }, { menu = false; picker.launch(null) })
                    DropdownMenuItem({ Text("Yenile") }, { menu = false; refresh++ })
                }
            }
        }
        query?.let { q ->
            OutlinedTextField(q, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                placeholder = { Text("Şarkı ara") }, singleLine = true)
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val q = query
            val all = albums.flatMap { it.songs }
            val current = open
            when {
                !q.isNullOrBlank() -> Songs("Arama sonuçları", all.filter { it.title.contains(q, true) }, emptySet(), {}, player)
                tab == 3 -> Column(Modifier.padding(20.dp)) {
                    Text("Ayarlar", fontSize = 18.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("${albums.size} albüm, ${all.size} şarkı", color = Color.Gray)
                    Spacer(Modifier.height(12.dp))
                    Button({ picker.launch(null) }) { Text("Müzik klasörünü seç") }
                }
                loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                folder == null -> Button({ picker.launch(null) }, Modifier.align(Alignment.Center)) { Text("Müzik klasörünü seç") }
                tab == 1 && openPlaylist != null -> {
                    val name = openPlaylist!!
                    val songs = playlists[name].orEmpty().mapNotNull { uri -> all.find { it.uri == uri } }
                    PlaylistSongs(name, songs, { i -> play(player, songs, i) }, { addToPlaylist = name }, {
                        savePlaylists(playlists - name); openPlaylist = null
                    })
                }
                tab == 1 -> Playlists(playlists, { createDialog = true }, { openPlaylist = it }, player)
                current != null -> Songs(current.name, current.songs, emptySet(), {}, player)
                else -> Albums(albums, if (tab == 0) "Albümlerim" else "Tüm Albümler",
                    if (tab == 0) ({ tab = 2 }) else null, { open = it }, player,
                    albumCovers, { album -> coverTarget = album.name; coverPicker.launch(arrayOf("image/*")) },
                    { album ->
                        albumCovers = albumCovers - album.name
                        prefs.edit().putString("albumCovers", JSONObject(albumCovers).toString()).apply()
                    })
            }
        }

        MiniPlayer(player, title, playing, position, duration)
        HorizontalDivider(color = Color(0xFF242426))
        Row(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Tab("Ana Sayfa", Icons.Filled.Home, tab == 0) { tab = 0; open = null; query = null }
            Tab("Çalma\nListeleri", Icons.Outlined.QueueMusic, tab == 1) { tab = 1; openPlaylist = null; query = null }
            Tab("Albümler", Icons.Outlined.Album, tab == 2) { tab = 2; open = null; query = null }
            Tab("Ayarlar", Icons.Outlined.Settings, tab == 3) { tab = 3; query = null }
        }
    }
}

private fun loadPlaylists(raw: String): Map<String, List<String>> = runCatching {
    val json = JSONObject(raw)
    json.keys().asSequence().associateWith { key ->
        val array = json.getJSONArray(key)
        (0 until array.length()).map { array.getString(it) }
    }
}.getOrDefault(emptyMap())

private fun loadAlbumCovers(raw: String): Map<String, String> = runCatching {
    val json = JSONObject(raw)
    json.keys().asSequence().associateWith { json.getString(it) }
}.getOrDefault(emptyMap())

@Composable
private fun Playlists(playlists: Map<String, List<String>>, create: () -> Unit,
                      open: (String) -> Unit, player: Player?) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Çalma Listeleri", color = Color.LightGray, fontSize = 18.sp, modifier = Modifier.weight(1f))
                Button(onClick = create) { Text("+ Oluştur") }
            }
        }
        items(playlists.keys.toList()) { name ->
            Row(Modifier.fillMaxWidth().clickable { open(name) }.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.QueueMusic, null, tint = Blue)
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(name, fontSize = 17.sp)
                    Text("${playlists[name].orEmpty().size} şarkı", color = Color.Gray, fontSize = 13.sp)
                }
                Icon(Icons.Default.ChevronRight, null, tint = Color.Gray)
            }
        }
        if (playlists.isEmpty()) item { Text("Henüz çalma listen yok. Oluştur'a dokun.", color = Color.Gray, modifier = Modifier.padding(20.dp)) }
    }
}

@Composable
private fun PlaylistSongs(name: String, songs: List<Song>, playAt: (Int) -> Unit,
                          add: () -> Unit, delete: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, fontSize = 18.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = add) { Text("+ Şarkı") }
            TextButton(onClick = delete) { Text("Sil") }
        }
        LazyColumn {
            itemsIndexed(songs) { i, song ->
                Text(song.title, Modifier.fillMaxWidth().clickable { playAt(i) }.padding(horizontal = 20.dp, vertical = 14.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (songs.isEmpty()) item { Text("Bu liste boş. Şarkı ekle'ye dokun.", color = Color.Gray, modifier = Modifier.padding(20.dp)) }
        }
    }
}

@Composable
private fun RowScope.Tab(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val color = if (selected) Blue else Color.Gray
    Column(Modifier.weight(1f).height(72.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(48.dp).height(2.dp).background(if (selected) Blue else Color.Transparent))
        Spacer(Modifier.height(8.dp))
        Icon(icon, null, tint = color)
        Text(label, color = color, fontSize = 12.sp, lineHeight = 14.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Albums(albums: List<Album>, header: String, seeAll: (() -> Unit)?, open: (Album) -> Unit,
                   player: Player?, covers: Map<String, String>, chooseCover: (Album) -> Unit,
                   removeCover: (Album) -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(header, color = Color.LightGray, fontSize = 18.sp, modifier = Modifier.weight(1f))
                if (seeAll != null) Text("Tümünü Gör  ›", color = Color.Gray, modifier = Modifier.clickable(onClick = seeAll))
            }
        }
        items(albums) { album ->
            var menu by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().clickable { open(album) }.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Cover(album.songs.first().uri, covers[album.name])
                Column(Modifier.weight(1f).padding(start = 18.dp)) {
                    Text(album.name, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${album.songs.size} şarkı", color = Color.Gray, fontSize = 14.sp)
                }
                Box {
                    IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Seçenekler", tint = Color.Gray) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text("Kapak fotoğrafı seç") }, {
                            menu = false; chooseCover(album)
                        })
                        if (album.name in covers) DropdownMenuItem({ Text("Özel kapağı kaldır") }, {
                            menu = false; removeCover(album)
                        })
                        DropdownMenuItem({ Text("Çal") }, {
                            menu = false; player?.shuffleModeEnabled = false; play(player, album.songs, 0)
                        })
                        DropdownMenuItem({ Text("Karışık çal") }, {
                            menu = false; player?.shuffleModeEnabled = true; play(player, album.songs, album.songs.indices.random())
                        })
                    }
                }
            }
        }
    }
}

/** Şarkıya gömülü kapak resmi; yoksa nota simgesi. */
@Composable
private fun Cover(uri: String, customCover: String? = null) {
    val context = LocalContext.current
    val source = customCover ?: uri
    val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, source) {
        value = withContext(Dispatchers.IO) {
            val r = MediaMetadataRetriever()
            try {
                if (customCover != null) {
                    context.contentResolver.openInputStream(Uri.parse(customCover))?.use {
                        BitmapFactory.decodeStream(it)?.asImageBitmap()
                    }
                } else {
                    r.setDataSource(context, Uri.parse(uri))
                    r.embeddedPicture?.let {
                        BitmapFactory.decodeByteArray(it, 0, it.size, BitmapFactory.Options().apply { inSampleSize = 2 })
                    }?.asImageBitmap()
                }
            } catch (e: Exception) { null } finally { r.release() }
        }
    }
    Box(Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)).background(CardColor), Alignment.Center) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            ?: Icon(Icons.Default.MusicNote, null, tint = Color.Gray)
    }
}

@Composable
private fun Songs(header: String, songs: List<Song>, liked: Set<String>, toggle: (String) -> Unit, player: Player?) {
    LazyColumn(Modifier.fillMaxSize()) {
        item { Text(header, color = Color.LightGray, fontSize = 18.sp, modifier = Modifier.padding(20.dp, 8.dp)) }
        itemsIndexed(songs) { i, song ->
            Row(Modifier.fillMaxWidth().clickable { play(player, songs, i) }.padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(song.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton({ toggle(song.uri) }) {
                    Icon(if (song.uri in liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        "Beğen", tint = if (song.uri in liked) Blue else Color.Gray)
                }
            }
        }
    }
}

@Composable
private fun MiniPlayer(player: Player?, title: String?, playing: Boolean, position: Long, duration: Long) {
    Column(Modifier.padding(14.dp, 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardColor)
        .padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.rustysound_icon), contentDescription = "RustySound",
                modifier = Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
            Text(title ?: "Şu an çalınmıyor", Modifier.weight(1f).padding(horizontal = 12.dp),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (title != null) IconButton({ player?.seekToPrevious() }) { Icon(Icons.Default.SkipPrevious, "Önceki") }
            IconButton({ if (playing) player?.pause() else player?.play() }) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Oynat")
            }
            if (title != null) IconButton({ player?.seekToNext() }) { Icon(Icons.Default.SkipNext, "Sonraki") }
        }
        if (title != null && duration > 0L) {
            var dragging by remember(title) { mutableStateOf(false) }
            var seekPosition by remember(title) { mutableFloatStateOf(position.toFloat()) }
            if (!dragging) seekPosition = position.toFloat().coerceIn(0f, duration.toFloat())
            Slider(value = seekPosition,
                onValueChange = { seekPosition = it; dragging = true },
                onValueChangeFinished = { player?.seekTo(seekPosition.toLong()); dragging = false },
                valueRange = 0f..duration.toFloat(), modifier = Modifier.fillMaxWidth().height(28.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(if (dragging) seekPosition.toLong() else position), color = Color.Gray, fontSize = 11.sp)
                Text(formatTime(duration), color = Color.Gray, fontSize = 11.sp)
            }
        }
    }
}

private fun formatTime(milliseconds: Long): String {
    val seconds = (milliseconds.coerceAtLeast(0L) / 1000L).toInt()
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
