package echo.music.iad1tya.explore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import echo.music.iad1tya.R
import echo.music.iad1tya.playback.momentTime
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun Blend(data: Catalog) {
  val prefs = LocalContext.current.explorePrefs()
  val lanes = remember(data) {
    buildMap<String, List<Track>> {
      val tracks = data.tracks
      put("Library", tracks)
      put("Favorites", tracks.filter { it.liked })
      put("Unplayed", tracks.filter { it.plays == 0 })
      put("In rotation", tracks.filter { it.plays >= 3 })
      tracks.flatMap { t -> t.lists.map { it to t } }.groupBy({ it.first }, { it.second })
        .forEach { (name, pool) -> put("Playlist · $name", pool) }
      tracks.flatMap { t -> t.languageHints.map { it to t } }.groupBy({ it.first }, { it.second })
        .forEach { (name, pool) -> put("Language · $name", pool) }
    }.filterValues { it.isNotEmpty() }
  }
  val names = remember(lanes) { lanes.keys.toList() }
  val selected = remember(lanes) {
    List(4) { i ->
      val key = prefs.getString("lane$i", null)
      if (key != null && key in names) key else if (i == 0) "Library" else "None"
    }.toMutableStateList()
  }
  val weights = remember { List(4) { prefs.getInt("mix$it", 25) }.toMutableStateList() }
  var gap by remember { mutableIntStateOf(prefs.getInt("gap", 2)) }
  var novelty by remember { mutableIntStateOf(prefs.getInt("discovery", 0)) }
  var tempo by remember { mutableIntStateOf(prefs.getInt("tempo", 0)) }
  var count by remember { mutableIntStateOf(20) }
  var seed by remember { mutableIntStateOf(Random.nextInt()) }
  var saved by remember { mutableStateOf(false) }
  val recipe = selected.mapIndexed { i, name -> MixLane(name, weights[i], lanes[name].orEmpty()) }
  val total = recipe.filter { it.pool.isNotEmpty() }.sumOf { it.weight }
  val result by produceState<List<Track>>(emptyList(), recipe, listOf(gap, novelty, tempo, count, seed)) {
    value = withContext(Dispatchers.Default) { blend(recipe, count, gap, novelty, tempo, Random(seed)) }
  }
  val measured = remember(data) { data.tracks.count { it.bpm > 0 } }
  LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)) {
    item {
      Text("Build a mix", style = MaterialTheme.typography.titleLarge)
      Text("Choose up to four sources. Language suggestions use title scripts and playlist labels.",
        style = MaterialTheme.typography.bodyMedium)
    }
    items(4) { i ->
      var menu by remember { mutableStateOf(false) }
      Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
              TextButton(onClick = { menu = true }) {
                Text(if (selected[i] == "None") "+ Add source" else selected[i] + "  ▾",
                  maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              DropdownMenu(expanded = menu, onDismissRequest = { menu = false },
                modifier = Modifier.heightIn(max = 320.dp)) {
                (listOf("None") + names).filter { it == "None" || it !in selected || it == selected[i] }
                  .forEach { label ->
                    DropdownMenuItem(text = { Text(label) }, onClick = {
                      selected[i] = label
                      saved = false
                      menu = false
                    })
                  }
              }
            }
            if (selected[i] != "None") {
              Text("${(100f * weights[i] / total.coerceAtLeast(1)).roundToInt()}%",
                fontWeight = FontWeight.Bold)
            }
          }
          if (selected[i] != "None") Slider(weights[i].toFloat(),
            { weights[i] = it.roundToInt(); saved = false }, valueRange = 0f..100f)
        }
      }
    }
    item {
      Text("Artist spacing · $gap tracks when possible")
      Slider(gap.toFloat(), { gap = it.roundToInt(); saved = false }, valueRange = 0f..8f, steps = 7)
      Choices {
        listOf("Familiar", "Balanced", "Discover").forEachIndexed { i, label ->
          FilterChip(novelty == i - 1, { novelty = i - 1; saved = false }, label = { Text(label) })
        }
      }
      if (measured > 0) {
        Text("Tempo · $measured tracks analyzed", style = MaterialTheme.typography.labelMedium)
        Choices {
          listOf("Calm", "Any tempo", "Fast").forEachIndexed { i, label ->
            FilterChip(tempo == i - 1, { tempo = i - 1; saved = false }, label = { Text(label) })
          }
        }
      }
      Choices {
        listOf(10, 20, 40).forEach { n ->
          FilterChip(count == n, { count = n }, label = { Text("$n songs") })
        }
      }
      Choices {
        Button(enabled = total > 0 && result.isNotEmpty(), onClick = { data.play(result, "Allegro Blend") }) {
          Text("Play ${result.size}")
        }
        IconButton(onClick = { seed = Random.nextInt() }) {
          Icon(painterResource(R.drawable.shuffle), "Remix")
        }
        TextButton(enabled = total > 0, onClick = {
          val edit = prefs.edit()
          for (i in 0..3) edit.putString("lane$i", selected[i]).putInt("mix$i", weights[i])
          edit.putInt("discovery", novelty).putInt("gap", gap).putInt("tempo", tempo).apply()
          saved = true
        }) { Text(if (saved) "Saved" else "Save blend") }
      }
      Text(if (total == 0) "Choose a source and raise its weight." else
        "Targets adjust when a source runs out. Songs appear once.", style = MaterialTheme.typography.bodySmall)
    }
    items(result, key = { it.id }) { t -> CoverRow(data, t) { data.play(listOf(t), "Blend") } }
  }
}

@Composable
internal fun Journey(data: Catalog) {
  var minutes by rememberSaveable { mutableStateOf("30") }
  var trim by rememberSaveable { mutableStateOf(true) }
  var liked by rememberSaveable { mutableStateOf(false) }
  var seed by remember { mutableIntStateOf(Random.nextInt()) }
  val target = (minutes.toIntOrNull() ?: 0) * 60
  val trip by produceState<Trip?>(null, target, listOf(liked, trim, seed)) {
    value = null
    if (target in 60..21600) value = withContext(Dispatchers.Default) {
      journey(data.tracks.filter { !liked || it.liked }.shuffled(Random(seed)), target, trim)
    }
  }
  val ready = trip
  LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)) {
    item {
      Text("How long do you have?", style = MaterialTheme.typography.titleLarge)
      Choices {
        listOf(15, 30, 45, 60, 90).forEach { m ->
          FilterChip(minutes == m.toString(), { minutes = m.toString() }, label = { Text("$m min") })
        }
      }
      OutlinedTextField(minutes, { if (it.length <= 3 && it.all(Char::isDigit)) minutes = it },
        label = { Text("Minutes · 1 to 360") }, singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
          keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
        modifier = Modifier.fillMaxWidth())
      Choices {
        FilterChip(liked, { liked = !liked }, label = { Text("Favorites only") })
        FilterChip(trim, { trim = !trim }, label = { Text("Allow final trim") })
      }
      if (target !in 60..21600) Text("Choose between 1 and 360 minutes.")
      else if (ready == null) LinearProgressIndicator(Modifier.fillMaxWidth())
      else {
        Text(momentTime(ready.seconds * 1000L) + "  ·  ${ready.tracks.size} songs",
          style = MaterialTheme.typography.headlineSmall)
        Text(when {
          ready.tracks.isEmpty() -> "No suitable tracks with known durations. Try a longer time or enable trim."
          ready.trim > 0 -> "Stops ${ready.trim}s before the last song ends."
          ready.seconds < target -> "${target - ready.seconds}s short with the available tracks."
          else -> "Whole songs fit your time."
        })
        Text("Based on track lengths at 1× speed. Buffering can change arrival time.",
          style = MaterialTheme.typography.bodySmall)
        Choices {
          Button(enabled = ready.tracks.isNotEmpty(), onClick = {
            data.play(ready.tracks, "Journey · $minutes min", ready.trim)
          }) { Text("Start journey") }
          TextButton(onClick = { seed = Random.nextInt() }) { Text("Remix") }
        }
      }
    }
    if (ready != null) items(ready.tracks, key = { it.id }) { t ->
      val length = t.seconds - if (t == ready.tracks.last()) ready.trim else 0
      CoverRow(data, t, momentTime(length * 1000L) + " · " + t.credits) {
        data.play(listOf(t), "Journey preview")
      }
    }
  }
}
