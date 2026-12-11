package echo.music.iad1tya.ui.menu

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import echo.music.iad1tya.LocalPlayerConnection
import echo.music.iad1tya.R
import echo.music.iad1tya.models.MediaMetadata
import echo.music.iad1tya.playback.Arrangement as Rule
import echo.music.iad1tya.playback.Moment
import echo.music.iad1tya.playback.MomentQueue
import echo.music.iad1tya.playback.PlayerConnection
import echo.music.iad1tya.playback.Section
import echo.music.iad1tya.playback.StudioState
import echo.music.iad1tya.playback.directorPresets
import echo.music.iad1tya.playback.momentTime
import java.util.UUID
import kotlin.math.roundToLong
import kotlinx.coroutines.delay

private fun Context.shareMoment(moment: Moment) {
  val intent = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_TEXT, moment.shareText())
  }
  startActivity(Intent.createChooser(intent, "Share Moment"))
}

@Composable
private fun Options(content: @Composable RowScope.() -> Unit) {
  Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
    content = content,
  )
}

@Composable
private fun Tool(icon: Int, label: String, enabled: Boolean = true, click: () -> Unit) {
  IconButton(onClick = click, enabled = enabled) {
    Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(22.dp))
  }
}

@Composable
fun MomentsDialog(openSaved: Boolean = false, dismiss: () -> Unit) {
  val connection = LocalPlayerConnection.current
  val context = LocalContext.current
  if (connection == null) {
    LaunchedEffect(Unit) {
      Toast.makeText(context, "Player is starting. Try again shortly.", Toast.LENGTH_SHORT).show()
      dismiss()
    }
    return
  }
  val studio = connection.service.moments
  val state by studio.state.collectAsState()
  val looping by studio.loop.collectAsState()
  val song by connection.mediaMetadata.collectAsState()
  val remote by connection.lanSync.isRemoteControlling.collectAsState()
  var tab by rememberSaveable { mutableIntStateOf(if (openSaved) 1 else 0) }
  var collection by rememberSaveable { mutableStateOf("") }
  var duration by remember(song?.id) { mutableLongStateOf(0L) }
  var position by remember(song?.id) { mutableLongStateOf(0L) }
  var available by remember { mutableStateOf(false) }
  LaunchedEffect(song?.id, remote) {
    while (true) {
      val player = connection.player
      available = !remote && studio.localPlayback() && !connection.isCrossfading.value
      duration = if (player.currentMediaItem?.mediaId == song?.id && player.isCurrentMediaItemSeekable)
        player.duration.coerceAtLeast(0) else 0L
      position = player.currentPosition.coerceIn(0, duration)
      delay(250)
    }
  }

  Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Surface(
      modifier = Modifier.imePadding().padding(12.dp).widthIn(max = 520.dp)
        .fillMaxWidth().fillMaxHeight(0.9f),
      shape = RoundedCornerShape(28.dp),
      color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
      Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("Allegro Moments", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold)
          Tool(R.drawable.close, "Close", click = dismiss)
        }
        Options {
          listOf("Capture", "Saved", "Director").forEachIndexed { index, label ->
            FilterChip(selected = index == tab, onClick = { tab = index }, label = { Text(label) })
          }
        }
        if (looping != null) {
          FilledTonalButton(onClick = { studio.setLoop(null) }, modifier = Modifier.fillMaxWidth()) {
            Text("Stop loop  ·  " + looping?.label.orEmpty())
          }
        }
        val track = song
        val ready = available && duration >= 1000 && track != null && !connection.service.isCurrentEpisode
        if (tab == 1) {
          SavedMoments(connection, state, collection, { collection = it }, available, dismiss)
        }
        if (ready && track != null) {
          key(track.id) {
            TrackEditor(connection, track, duration, position, tab, state) {
              collection = it
              tab = 1
            }
          }
        } else if (tab != 1) {
          Spacer(Modifier.height(20.dp))
          Text("Play a seekable song on this device to capture a Moment or use Director.")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionPicker(
  title: String, range: Section, duration: Long, now: Long, change: (Section) -> Unit,
) {
  Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
      Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
      Text(range.label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
      RangeSlider(
        value = range.start.toFloat()..range.end.toFloat(),
        valueRange = 0f..duration.toFloat(),
        onValueChange = { values ->
          fun snap(value: Float): Long =
            if (value >= duration - 250) duration else (value / 1000).roundToLong() * 1000
          val candidate = Section(snap(values.start), snap(values.endInclusive))
          if (candidate.valid(duration)) change(candidate)
        },
      )
      Options {
        val playhead = now / 1000 * 1000
        TextButton(onClick = { change(range.copy(start = playhead)) },
          enabled = range.end - playhead >= 1000) { Text("Set start") }
        Text(momentTime(now), style = MaterialTheme.typography.labelLarge)
        TextButton(onClick = { change(range.copy(end = playhead)) },
          enabled = playhead - range.start >= 1000) { Text("Set end") }
      }
    }
  }
}

@Composable
private fun TrackEditor(
  connection: PlayerConnection, song: MediaMetadata, duration: Long, now: Long,
  tab: Int, state: StudioState, saved: (String) -> Unit,
) {
  val context = LocalContext.current
  val studio = connection.service.moments
  val existing = state.rules[song.id] ?: Rule()
  val profiles by connection.service.eqProfileRepository.profiles.collectAsState()
  val start = (now / 1000 * 1000).coerceAtMost(duration - 1000)
  var section by remember(duration) {
    mutableStateOf(studio.loop.value ?: existing.chorus?.takeIf { it.valid(duration) }
      ?: Section(start, minOf(start + 15000, duration)))
  }
  var window by remember(existing, duration) {
    val trim = Section(existing.intro, existing.outro.takeIf { it > 0 } ?: duration)
    mutableStateOf(if (trim.valid(duration)) trim else Section(0, duration))
  }
  var extra by remember(existing) { mutableIntStateOf(existing.extraPlays) }
  var eq by remember(existing) { mutableStateOf(existing.profileId) }
  var name by remember { mutableStateOf("") }
  var collection by remember { mutableStateOf("Favorites") }
  if (tab == 1) return
  fun moment() = Moment(
    UUID.randomUUID().toString(), name.trim().ifBlank { "Moment at " + momentTime(section.start) },
    collection.trim().ifBlank { "Favorites" }, song.id, song.title, song.artists.map { it.name },
    song.thumbnailUrl, duration, song.explicit, song.musicVideoType, section,
  )
  fun applyRule(rule: Rule) {
    studio.update { it.setRule(song.id, rule) }
    if (studio.loop.value != null) studio.setLoop(null)
    Toast.makeText(context, if (rule == Rule()) "Song settings reset" else "Director saved",
      Toast.LENGTH_SHORT).show()
  }
  Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
      overflow = TextOverflow.Ellipsis)
    if (tab == 0) {
      SectionPicker("Selected section", section, duration, now) { section = it }
      Options {
        FilledTonalButton(onClick = {
          if (connection.shouldBlockPlaybackChanges?.invoke() != true) studio.setLoop(section)
        }) {
          Icon(painterResource(R.drawable.repeat), contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text("Loop selection")
        }
        TextButton(onClick = { context.shareMoment(moment()) }) { Text("Share") }
      }
      OutlinedTextField(name, { name = it.take(80) }, label = { Text("Moment name") },
        placeholder = { Text("Guitar solo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(collection, { collection = it.take(60) }, label = { Text("Collection") },
        singleLine = true, modifier = Modifier.fillMaxWidth())
      Options {
        state.moments.map { it.collection }.distinct().forEach {
          FilterChip(collection == it, { collection = it }, label = { Text(it) })
        }
      }
      Button(onClick = {
        val added = moment()
        studio.update { it.copy(moments = it.moments + added) }
        saved(added.collection)
      }, modifier = Modifier.fillMaxWidth()) { Text("Save Moment") }
    } else {
      SectionPicker("Playback range", window, duration, now) { window = it }
      Text("Chorus plays", style = MaterialTheme.typography.titleSmall)
      Options {
        listOf("Once", "2×", "3×", "4×").forEachIndexed { i, label ->
          FilterChip(extra == i, { extra = i }, label = { Text(label) })
        }
      }
      if (extra > 0) {
        Options {
          state.moments.filter { it.songId == song.id && it.section.valid(duration) }.forEach {
            FilterChip(section == it.section, { section = it.section }, label = { Text(it.name) })
          }
        }
        SectionPicker("Repeated section", section, duration, now) { section = it }
      }
      val valid = extra == 0 || section.start >= window.start && section.end <= window.end
      if (!valid) Text("Keep the chorus inside the playback range.", color = MaterialTheme.colorScheme.error)
      Text("Equalizer", style = MaterialTheme.typography.titleSmall)
      Options {
        FilterChip(eq == null, { eq = null }, label = { Text("Global") })
        (directorPresets + profiles).forEach {
          FilterChip(eq == it.id, { eq = it.id }, label = { Text(it.name) })
        }
      }
      if (eq != null && (directorPresets + profiles).none { it.id == eq }) {
        Text("Preset unavailable. Using global EQ.")
      }
      Text("Applies to full-song playback on this device.", style = MaterialTheme.typography.bodySmall)
      Options {
        Button(enabled = valid, onClick = {
          applyRule(Rule(window.start, if (window.end == duration) 0 else window.end,
            section.takeIf { extra > 0 }, extra, eq))
        }) { Text("Save Director") }
        TextButton(onClick = {
          window = Section(0, duration)
          extra = 0
          eq = null
          applyRule(Rule())
        }) { Text("Reset") }
      }
    }
  }
}

@Composable
private fun SavedMoments(
  connection: PlayerConnection, state: StudioState, selection: String, select: (String) -> Unit,
  available: Boolean, dismiss: () -> Unit,
) {
  val studio = connection.service.moments
  val context = LocalContext.current
  val groups = remember(state.moments) { state.moments.groupBy { it.collection } }
  val group = selection.takeIf { it in groups } ?: groups.keys.firstOrNull()
  val entries = groups[group].orEmpty()
  var deleting by remember { mutableStateOf<Moment?>(null) }
  var editing by remember { mutableStateOf<Moment?>(null) }
  fun play(list: List<Moment>) {
    if (connection.shouldBlockPlaybackChanges?.invoke() == true) return
    connection.playQueue(MomentQueue(group.orEmpty(), list))
    dismiss()
  }
  deleting?.let { target ->
    AlertDialog(
      onDismissRequest = { deleting = null },
      title = { Text("Delete Moment?") },
      text = { Text(target.name + " · " + target.section.label) },
      confirmButton = {
        TextButton(onClick = {
          studio.update { it.copy(moments = it.moments - target) }
          deleting = null
        }) { Text("Delete") }
      },
      dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
    )
  }
  editing?.let { target ->
    var name by remember { mutableStateOf(target.name) }
    var collection by remember { mutableStateOf(target.collection) }
    AlertDialog(
      onDismissRequest = { editing = null },
      title = { Text("Edit Moment") },
      text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
          OutlinedTextField(name, { name = it.take(80) }, singleLine = true, label = { Text("Name") })
          OutlinedTextField(collection, { collection = it.take(60) }, singleLine = true,
            label = { Text("Collection") })
          Options {
            groups.keys.forEach {
              FilterChip(collection == it, { collection = it }, label = { Text(it) })
            }
          }
        }
      },
      confirmButton = {
        TextButton(enabled = name.isNotBlank() && collection.isNotBlank(), onClick = {
          val changed = target.copy(name = name.trim(), collection = collection.trim())
          studio.update { s -> s.copy(moments = s.moments.map { if (it == target) changed else it }) }
          select(changed.collection)
          editing = null
        }) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
    )
  }
  if (entries.isEmpty()) {
    Spacer(Modifier.height(24.dp))
    Text("Your first Moment", style = MaterialTheme.typography.titleMedium)
    Text("Play a song, open Capture and mark the part you want to hear again.")
    return
  }
  Options {
    groups.keys.forEach { FilterChip(it == group, { select(it) }, label = { Text(it) }) }
  }
  if (!available) Text("Switch to local music playback to play Moments.")
  Button(enabled = available, onClick = { play(entries) }, modifier = Modifier.fillMaxWidth()) {
    Icon(painterResource(R.drawable.play), contentDescription = null)
    Text("Play collection  ·  " + entries.size)
  }
  key(group) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp),
      contentPadding = PaddingValues(vertical = 10.dp)) {
      items(entries, key = { it.id }) { entry ->
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
          Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Column(Modifier.weight(1f)) {
                Text(entry.name, fontWeight = FontWeight.Bold, maxLines = 1,
                  overflow = TextOverflow.Ellipsis)
                Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                  style = MaterialTheme.typography.bodyMedium)
                Text(entry.section.label, color = MaterialTheme.colorScheme.primary,
                  style = MaterialTheme.typography.labelLarge)
              }
              Tool(R.drawable.play, "Play Moment", available) { play(listOf(entry)) }
            }
            Options {
              Tool(R.drawable.arrow_upward, "Move up", entry != entries.first()) {
                studio.update { it.move(entry, -1) }
              }
              Tool(R.drawable.arrow_downward, "Move down", entry != entries.last()) {
                studio.update { it.move(entry, 1) }
              }
              Tool(R.drawable.edit, "Edit Moment") { editing = entry }
              Tool(R.drawable.share, "Share Moment") { context.shareMoment(entry) }
              Tool(R.drawable.delete, "Delete Moment") { deleting = entry }
            }
          }
        }
      }
    }
  }
}
