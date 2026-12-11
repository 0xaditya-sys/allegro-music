package echo.music.iad1tya.explore

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import echo.music.iad1tya.R
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun Memories(data: Catalog, search: Boolean) {
  val prefs = LocalContext.current.explorePrefs()
  val today = remember { LocalDate.now() }
  val months = remember(data) { data.history.map { YearMonth.from(it.at) }.distinct() }
  if (months.isEmpty()) {
    Text("Your local listening history is empty. Play some songs with history enabled to start.")
    return
  }
  var month by remember { mutableStateOf(months.first()) }
  var tab by rememberSaveable { mutableIntStateOf(0) }
  var query by rememberSaveable { mutableStateOf("") }
  var editing by remember { mutableStateOf<Track?>(null) }
  var notes by remember { mutableStateOf(prefs.all.filterKeys { it.startsWith("note:") }
    .mapKeys { it.key.removePrefix("note:") }.mapValues { it.value.toString() }) }
  val monthName = remember { DateTimeFormatter.ofPattern("MMM yyyy") }
  val date = remember { DateTimeFormatter.ofPattern("EEE, d MMM yyyy · HH:mm") }
  val entries by produceState<List<Listen>?>(null, query, tab, month to notes) {
    value = null
    if (search && query.isNotBlank()) delay(180)
    value = withContext(Dispatchers.Default) {
      when {
        search -> flashback(query, data.history, today, notes)
        tab == 0 -> data.history.filter { YearMonth.from(it.at) == month }
        tab == 1 -> data.history.filter {
          it.at.year < today.year &&
            it.at.month == today.month && it.at.dayOfMonth == today.dayOfMonth
        }
        tab == 2 -> {
          val latest = data.history.distinctBy { it.track.id }.associateBy { it.track.id }
          forgotten(data.history, today).mapNotNull { latest[it.id] }
        }
        else -> data.history.filter { it.track.id in notes }
      }
    }
  }
  val matches = entries.orEmpty()
  val ranked = remember(matches) {
    val distinct = matches.distinctBy { it.track.id }
    if (!search && tab == 0) {
      val counts = matches.groupingBy { it.track.id }.eachCount()
      distinct.sortedByDescending { counts[it.track.id] }
    } else if (search) matches else distinct
  }
  val tracks = remember(ranked) { ranked.map { it.track }.distinctBy { it.id } }
  val duration = remember(matches) { matches.sumOf { it.ms } / 60000 }
  val listState = androidx.compose.foundation.lazy.rememberLazyListState()
  LaunchedEffect(tab, month, query) { listState.scrollToItem(0) }
  Column {
    if (search) {
      OutlinedTextField(query, { query = it.take(150) }, label = { Text("Find a past play") },
        placeholder = { Text("Hindi songs last Friday night") }, singleLine = true,
        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
          Icon(painterResource(R.drawable.close), "Clear")
        } }, modifier = Modifier.fillMaxWidth())
      Choices {
        listOf("Yesterday", "Last Friday night", "This week", "Last month").forEach {
          FilterChip(query == it, { query = it }, label = { Text(it) })
        }
      }
    } else {
      Choices {
        listOf("Months", "On this day", "Forgotten", "Notes").forEachIndexed { i, label ->
          FilterChip(tab == i, { tab = i }, label = { Text(label) })
        }
      }
      if (tab == 0) Choices {
        months.forEach { m -> FilterChip(month == m, { month = m }, label = { Text(monthName.format(m)) }) }
      }
    }
    if (entries == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    else LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(vertical = 10.dp)) {
      item {
        if (ranked.isEmpty()) Text(when {
          search -> "No matches. Try a weekday, artist, title, playlist or words from your notes."
          tab == 1 -> "No plays on this date in earlier years."
          tab == 2 -> "Liked songs and repeat favorites return after 60 days away."
          else -> "Tap the plus next to a past play to attach a private note."
        }) else {
          Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(if (!search && tab >= 2) "${tracks.size} songs" else
                "${matches.size} plays · $duration min", style = MaterialTheme.typography.titleLarge)
              if (!search && tab == 0) Text("Most played · " + tracks.first().title, maxLines = 2)
              if (search) Text("Search uses local dates, titles, artists, notes and language hints.",
                style = MaterialTheme.typography.bodySmall)
              Button(onClick = { data.play(tracks, if (search) "Flashback" else "Rewind") }) {
                Text("Play ${tracks.size} songs")
              }
            }
          }
        }
      }
      items(ranked) { listen ->
        val track = listen.track
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.weight(1f)) {
            CoverRow(data, track, date.format(listen.at) + " · " + track.credits) {
              data.play(listOf(track), "Rewind")
            }
          }
          IconButton(onClick = { editing = track }) {
            Icon(painterResource(if (track.id in notes) R.drawable.edit else R.drawable.add), "Edit note")
          }
        }
        notes[track.id]?.let { Text(it, style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 10.dp)) }
      }
    }
  }
  editing?.let { t ->
    var note by remember { mutableStateOf(notes[t.id].orEmpty()) }
    AlertDialog(onDismissRequest = { editing = null }, title = { Text(t.title, maxLines = 2) },
      text = { OutlinedTextField(note, { note = it.take(500) }, label = { Text("Private note") },
        supportingText = { Text("Clear and save to delete. Stored separately from play history.") }) },
      confirmButton = { TextButton(onClick = {
        val key = "note:" + t.id
        val edit = prefs.edit()
        if (note.isBlank()) {
          edit.remove(key)
          notes = notes - t.id
        } else {
          edit.putString(key, note.trim())
          notes = notes + (t.id to note.trim())
        }
        edit.apply()
        editing = null
      }) { Text("Save") } },
      dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } })
  }
}

@Composable
internal fun Dna(data: Catalog) {
  val context = LocalContext.current
  val ranked = remember(data) {
    data.history.flatMap { it.track.artists }.filter { it.isNotBlank() }
      .groupingBy { it.trim().lowercase() }.eachCount().entries.sortedByDescending { it.value }
      .take(20).map { it.key }
  }
  if (ranked.isEmpty()) {
    Text("Listen to songs with artist credits to build your DNA.")
    return
  }
  val code = remember(ranked) { TasteCode.encode(ranked) }
  val mine = remember(code) { TasteCode.parse(code).orEmpty() }
  var typed by rememberSaveable { mutableStateOf("") }
  var reveal by rememberSaveable { mutableStateOf(false) }
  val theirs = remember(typed) { TasteCode.parse(typed) }
  val common = remember(theirs, ranked) { ranked.filter { TasteCode.token(it) in theirs.orEmpty() } }
  Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Text("How much music do you share?", style = MaterialTheme.typography.headlineSmall)
    Text("Compare up to 20 top artists from local play history. Codes contain artist fingerprints, which can be matched to known names. Share only with people you trust.")
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
      Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Your artists", fontWeight = FontWeight.Bold)
        Text(ranked.joinToString("  ·  ") { it.replaceFirstChar { c -> c.titlecase() } })
        Choices {
          Button(onClick = {
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
              type = "text/plain"
              putExtra(Intent.EXTRA_TEXT, code)
            }, "Share Allegro DNA"))
          }) { Text("Share code") }
          TextButton(onClick = { reveal = !reveal }) { Text(if (reveal) "Hide" else "View code") }
        }
        if (reveal) SelectionContainer { Text(code, style = MaterialTheme.typography.bodySmall) }
      }
    }
    OutlinedTextField(typed, { typed = it.take(400) }, label = { Text("Paste a friend's AM1 code") },
      isError = typed.isNotBlank() && theirs == null, maxLines = 3, modifier = Modifier.fillMaxWidth())
    if (theirs != null) {
      Text("${TasteCode.similarity(mine, theirs)}% overlap", style = MaterialTheme.typography.headlineMedium)
      Text(if (common.isEmpty()) "No artists in common yet." else common.joinToString(" · "))
      Text("Shared artist count divided by the average size of both lists.",
        style = MaterialTheme.typography.bodySmall)
      val shared = remember(common) { data.tracks.filter { t ->
        t.artists.any { it.trim().lowercase() in common }
      }.shuffled().take(30) }
      if (shared.isNotEmpty()) Button(onClick = { data.play(shared, "Shared DNA") }) {
        Text("Play shared artists")
      }
    } else if (typed.isNotBlank()) Text("Paste the complete code starting with AM1.")
  }
}
