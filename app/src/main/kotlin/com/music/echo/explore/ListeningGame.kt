package echo.music.iad1tya.explore

import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import echo.music.iad1tya.R
import echo.music.iad1tya.playback.MomentQueue
import echo.music.iad1tya.playback.MusicService
import kotlinx.coroutines.Job

// Preview playback has temporary ownership. Never restore over a queue started elsewhere.
private class Preview(private val data: Catalog) {
  private val service = data.player.service
  private var original: MusicService.QueueSnapshot? = null
  private var running = false
  private var shuffle = false
  private var current: MomentQueue? = null
  private var job: Job? = null

  fun start(track: Track, start: Int, length: Int): Boolean {
    if (!data.allowed()) return false
    if (current == null || service.activeQueue.value !== current) {
      original = service.snapshotQueue()
      running = service.player.playWhenReady
      shuffle = service.player.shuffleModeEnabled
    }
    job?.cancel()
    val queue = MomentQueue("Blind preview", listOf(data.clip(track, start, start + length)), finite = true)
    current = queue
    job = service.playQueue(queue)
    return true
  }

  fun pause() {
    if (service.activeQueue.value === current) {
      job?.cancel()
      service.player.pause()
    }
  }

  fun finish(restore: Boolean = true) {
    if (service.activeQueue.value === current) {
      job?.cancel()
      service.player.pause()
      if (restore) {
        val saved = original
        if (saved == null) {
          service.releaseQueueToSession()
          service.player.clearMediaItems()
          service.queueTitle = null
        } else {
          service.restoreQueueSnapshot(saved, running)
        }
        service.player.shuffleModeEnabled = shuffle
      }
    }
    current = null
    original = null
  }
}

@Composable
internal fun ListeningGame(data: Catalog, rush: Boolean) {
  val prefs = LocalContext.current.explorePrefs()
  val pool = remember(data, rush) {
    val tracks = data.tracks.filter { it.seconds >= 6 }
    if (rush) tracks.distinctBy { it.title.trim().lowercase() }.shuffled()
    else tracks.shuffled().sortedBy { it.plays }
  }
  if (pool.size < if (rush) 2 else 1) {
    Text(if (rush) "Add at least two different songs with known durations to play Rush."
      else "Add a song with a known duration of at least six seconds to listen blind.")
    return
  }
  val preview = remember(data) { Preview(data) }
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  var playing by remember { mutableStateOf(false) }
  var index by remember { mutableIntStateOf(0) }
  var length by rememberSaveable { mutableIntStateOf(3) }
  var score by remember { mutableIntStateOf(0) }
  var best by remember { mutableIntStateOf(prefs.getInt("rushBest", 0)) }
  var answer by remember { mutableStateOf<String?>(null) }
  val likedHere = remember { mutableStateListOf<String>() }
  val rounds = if (rush) minOf(pool.size, 10) else pool.size
  val track = pool[index % pool.size]
  val seconds = if (rush) length else minOf(30, track.seconds - 1)
  val offset = remember(index, seconds) { clipStart(track.seconds, seconds) }
  val options = remember(index) { (pool.filter { it.id != track.id }.shuffled().take(3) + track).shuffled() }
  val active by data.player.isPlaying.collectAsState()
  val metadata by data.player.mediaMetadata.collectAsState()
  val ready = playing && metadata?.id == track.id
  DisposableEffect(lifecycle, preview) {
    val listener = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_STOP && playing) {
        preview.pause()
        playing = false
      }
    }
    lifecycle.addObserver(listener)
    onDispose {
      lifecycle.removeObserver(listener)
      preview.finish()
    }
  }
  fun play() { playing = preview.start(track, offset, seconds) }
  fun decide(value: String) {
    if (answer != null) return
    preview.pause()
    answer = value
    if (rush && value == track.id) {
      score++
      if (score > best) {
        best = score
        prefs.edit().putInt("rushBest", best).apply()
      }
    }
    if (!rush && value == "Like" && !track.liked && track.id !in likedHere) {
      likedHere.add(track.id)
      data.player.service.toggleLike(track.id)
    }
  }
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (rush) {
      Text("Round ${index + 1} / $rounds     ·     Score $score     ·     Best $best",
        style = MaterialTheme.typography.titleMedium)
      Choices {
        listOf(1, 3, 5).forEach { n ->
          FilterChip(length == n, { length = n }, enabled = !playing && answer == null,
            label = { Text("$n second" + if (n == 1) "" else "s") })
        }
      }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
      .background(Brush.linearGradient(listOf(Color(0xFF392466), Color(0xFF142F44))))
      .padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Icon(painterResource(if (answer == null) R.drawable.visibility_off else R.drawable.music_note),
        null, tint = Mode.PULSE.color, modifier = Modifier.size(54.dp))
      Text(if (answer != null) track.title else if (rush) "Name this song" else "Trust your ears",
        color = Color.White, style = MaterialTheme.typography.headlineSmall)
      Text(if (answer != null) track.credits else if (rush) "$seconds-second clip" else "Up to 30 seconds · least played first",
        color = Color.White)
      if (answer == null) {
        Button(onClick = ::play) { Text(if (!playing) "Play clip" else "Replay") }
        if (playing) Text(if (ready && active) "Playing" else "If the clip is silent, retry or skip.",
          color = Color.White, style = MaterialTheme.typography.bodySmall)
      }
    }
    if (answer == null) {
      if (rush && playing) options.forEach { t ->
        OutlinedButton(onClick = { decide(t.id) }, modifier = Modifier.fillMaxWidth()) {
          Text(t.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
      }
      if (!rush && playing) Choices {
        Button(onClick = { decide("Like") }) { Text("Like & reveal") }
        OutlinedButton(onClick = { decide("Pass") }) { Text("Pass") }
      }
      if (rush || !playing) TextButton(onClick = { decide("") }) { Text("Skip") }
      Text("Song details stay hidden here. Android media controls may show them. Closing restores your previous queue.",
        style = MaterialTheme.typography.bodySmall)
    } else {
      if (rush) Text(if (answer == track.id) "Correct!" else "That was ${track.title}.")
      else if (answer == "Like") Text("In your favorites")
      if (index + 1 >= rounds && rush) Text("Final score  $score / $rounds", style = MaterialTheme.typography.headlineSmall)
      Button(onClick = {
        if (data.allowed()) {
          preview.finish(restore = false)
          data.play(listOf(track), "Explore")
        }
      }, modifier = Modifier.fillMaxWidth()) { Text("Play full song") }
      OutlinedButton(onClick = {
        index = (index + 1) % rounds
        if (index == 0) score = 0
        answer = null
        playing = false
      }, modifier = Modifier.fillMaxWidth()) {
        Text(if (index + 1 == rounds) "Start again" else if (rush) "Next round" else "Next song")
      }
    }
  }
}
