package echo.music.iad1tya.explore

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import echo.music.iad1tya.LocalDatabase
import echo.music.iad1tya.LocalPlayerConnection
import echo.music.iad1tya.R
import echo.music.iad1tya.constants.DataSaverEnabledKey
import echo.music.iad1tya.constants.HideExplicitKey
import echo.music.iad1tya.constants.HideVideoSongsKey
import echo.music.iad1tya.db.MusicDatabase
import echo.music.iad1tya.db.entities.Song
import echo.music.iad1tya.extensions.toMediaItem
import echo.music.iad1tya.generate.trackKeyOf
import echo.music.iad1tya.models.toMediaMetadata
import echo.music.iad1tya.playback.Moment
import echo.music.iad1tya.playback.MomentQueue
import echo.music.iad1tya.playback.PlayerConnection
import echo.music.iad1tya.playback.Section
import echo.music.iad1tya.playback.queues.ListQueue
import echo.music.iad1tya.utils.rememberPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal enum class Mode(val title: String, val detail: String, val icon: Int, val color: Color) {
  BLEND("Blend", "Mix your playlists", R.drawable.tune, Color(0xFFBAACFF)),
  PULSE("Pulse", "See the beat", R.drawable.graphic_eq, Color(0xFF73EAC2)),
  REWIND("Rewind", "Relive a month", R.drawable.history, Color(0xFFFFC57D)),
  RUSH("Rush", "Name that song", R.drawable.timer, Color(0xFFFF9FAF)),
  JOURNEY("Journey", "Fit a time limit", R.drawable.playlist_play, Color(0xFF8AD8FF)),
  DNA("DNA", "Compare tastes", R.drawable.connect_people, Color(0xFFDDABFF)),
  FLASHBACK("Flashback", "Search past plays", R.drawable.search, Color(0xFFFFB999)),
  SURPRISE("Surprise", "Listen blind", R.drawable.visibility_off, Color(0xFFB6E695)),
}

internal class Catalog(
  val songs: Map<String, Song>, val tracks: List<Track>, val history: List<Listen>,
  val player: PlayerConnection, val close: () -> Unit,
) {
  fun allowed(): Boolean {
    if (player.shouldBlockPlaybackChanges?.invoke() == true) return false
    if (!player.service.moments.localPlayback() || player.lanSync.isRemoteControlling.value ||
      player.isCrossfading.value) {
      Toast.makeText(player.service, "Switch to local playback and wait for any fade to finish.",
        Toast.LENGTH_SHORT).show()
      return false
    }
    return true
  }

  fun clip(track: Track, start: Int, end: Int): Moment {
    val song = songs.getValue(track.id).toMediaMetadata()
    return Moment(track.id, track.title, "Explore", track.id, track.title, track.artists,
      song.thumbnailUrl, track.seconds * 1000L, song.explicit, song.musicVideoType,
      Section(start * 1000L, end * 1000L))
  }

  fun play(list: List<Track>, title: String, trim: Int? = null) {
    if (list.isEmpty() || !allowed()) return
    if (trim == null) {
      player.playQueue(ListQueue(title, list.map { songs.getValue(it.id).toMediaItem() }))
    } else {
      val parts = list.mapIndexed { i, t -> clip(t, 0, t.seconds - if (i == list.lastIndex) trim else 0) }
      player.playQueue(MomentQueue(title, parts, finite = true))
    }
    close()
  }
}

private suspend fun loadCatalog(
  db: MusicDatabase, player: PlayerConnection, clean: Boolean, noVideos: Boolean, close: () -> Unit,
): Catalog = withContext(Dispatchers.IO) {
  val timeline = db.listeningTimeline()
  val counts = timeline.groupingBy { it.songId }.eachCount()
  val names = db.allPlaylistsWithThumbnails().first().associate { it.id to it.title }
  val lists = db.allPlaylistSongMaps().first().groupBy({ it.songId }, { names[it.playlistId] })
  val blocked = db.recommendationExclusionDao.getAll().mapTo(hashSetOf()) { it.trackKey }
  val tempo = db.measuredTempos().associate { it.songId to it.bpm.toInt() }
  val songs = db.allSongs().first().filter { row ->
    val s = row.song
    (!clean || !s.explicit) && (!noVideos || !s.isVideo) &&
      (s.liked || s.inLibrary != null || s.isLocal || s.isDownloaded || s.id in counts || s.id in lists) &&
      row.artists.none { trackKeyOf(s.title, it.name) in blocked }
  }.associateBy { it.id }
  val tracks = songs.values.map { row ->
    val s = row.song
    Track(s.id, s.title, row.artists.map { it.name }, s.duration, s.liked, counts[s.id] ?: 0,
      tempo[s.id] ?: 0, lists[s.id].orEmpty().filterNotNull().toSet(), s.albumName.orEmpty())
  }.associateBy { it.id }
  val history = timeline.mapNotNull { e -> tracks[e.songId]?.let { Listen(it, e.timestamp, e.playTime) } }
  Catalog(songs, tracks.values.toList(), history, player, close)
}

@Composable
internal fun ExploreButton(compact: Boolean = false) {
  var open by rememberSaveable { mutableStateOf(false) }
  if (open) ExploreDialog { open = false }
  if (compact) {
    IconButton(onClick = { open = true }) {
      Icon(painterResource(R.drawable.sparks), "Explore Allegro")
    }
  } else {
    Row(
      Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        .clip(RoundedCornerShape(20.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF312953), Color(0xFF163D3B))))
        .clickable { open = true }.padding(16.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Icon(painterResource(R.drawable.sparks), null, tint = Mode.PULSE.color)
      Column(Modifier.weight(1f)) {
        Text("Explore Allegro", color = Color.White, fontWeight = FontWeight.Bold)
        Text("Blend, Pulse, Rewind and more", color = Color(0xFFD1D3E5),
          style = MaterialTheme.typography.bodySmall)
      }
      Icon(painterResource(R.drawable.graphic_eq), null, tint = Mode.BLEND.color)
    }
  }
}

@Composable
internal fun ExploreDialog(initial: Mode? = null, close: () -> Unit) {
  val connection = LocalPlayerConnection.current ?: return
  val db = LocalDatabase.current
  var mode by rememberSaveable { mutableStateOf(initial) }
  val clean by rememberPreference(HideExplicitKey, false)
  val videos by rememberPreference(HideVideoSongsKey, false)
  val saver by rememberPreference(DataSaverEnabledKey, false)
  var catalog by remember(clean, videos, saver, connection) { mutableStateOf<Catalog?>(null) }
  var failed by remember { mutableStateOf(false) }
  var reload by remember { mutableIntStateOf(0) }
  val active = mode
  val needsData = active != null && active != Mode.PULSE
  LaunchedEffect(needsData, clean, videos, saver, connection, reload) {
    if (needsData && catalog == null) {
      failed = false
      try {
        catalog = loadCatalog(db, connection, clean, videos || saver, close)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        failed = true
      }
    }
  }
  val back: () -> Unit = { if (mode == null || initial != null) close() else {
    mode = null
    catalog = null
  } }
  Dialog(onDismissRequest = back, properties = DialogProperties(usePlatformDefaultWidth = false,
    decorFitsSystemWindows = false)) {
    Surface(Modifier.fillMaxSize(), color = if (active == Mode.PULSE) Color.Black else MaterialTheme.colorScheme.surface,
      contentColor = if (active == Mode.PULSE) Color.White else MaterialTheme.colorScheme.onSurface) {
      Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          if (active != null && initial == null) IconButton(onClick = back) {
            Icon(painterResource(R.drawable.arrow_back), "Back")
          }
          Text(active?.title ?: "Explore Allegro", Modifier.weight(1f),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
          IconButton(onClick = close) { Icon(painterResource(R.drawable.close), "Close") }
        }
        val data = catalog
        Box(Modifier.widthIn(max = 760.dp).fillMaxWidth().weight(1f)) {
          when {
            active == null -> ExploreGrid { mode = it }
            active == Mode.PULSE -> Pulse(connection)
            failed -> Button(onClick = { reload++ }) { Text("Retry loading music") }
            data == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            data.tracks.isEmpty() -> Text("Like a song, add music to your library or play a few tracks first.")
            active == Mode.BLEND -> Blend(data)
            active == Mode.JOURNEY -> Journey(data)
            active == Mode.REWIND -> Memories(data, false)
            active == Mode.FLASHBACK -> Memories(data, true)
            active == Mode.DNA -> Dna(data)
            else -> ListeningGame(data, active == Mode.RUSH)
          }
        }
      }
    }
  }
}

@Composable
private fun ExploreGrid(open: (Mode) -> Unit) {
  Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Mode.entries.chunked(2).forEach { pair ->
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        pair.forEach { item ->
          Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(item.color, item.color.copy(alpha = 0.83f))))
            .clickable { open(item) }.padding(16.dp)) {
            Icon(painterResource(item.icon), null, tint = Color.Black, modifier = Modifier.size(26.dp))
            Spacer(Modifier.height(20.dp))
            Text(item.title, color = Color.Black, style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold)
            Text(item.detail, color = Color.Black, style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    }
  }
}

@Composable
internal fun Choices(content: @Composable RowScope.() -> Unit) {
  Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
internal fun CoverRow(data: Catalog, t: Track, detail: String = t.credits, action: () -> Unit) {
  Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = action)
    .padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    AsyncImage(data.songs[t.id]?.thumbnailUrl, null,
      Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
    Column(Modifier.weight(1f)) {
      Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
      Text(detail, maxLines = 2, overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    Icon(painterResource(R.drawable.play), "Play")
  }
}

internal fun Context.explorePrefs() = getSharedPreferences("allegro_explore", Context.MODE_PRIVATE)
