package echo.music.iad1tya.explore

import java.security.MessageDigest
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.min
import kotlin.random.Random

internal data class Track(
  val id: String, val title: String, val artists: List<String>, val seconds: Int,
  val liked: Boolean = false, val plays: Int = 0, val bpm: Int = 0,
  val lists: Set<String> = emptySet(), val album: String = "",
) {
  val artist get() = artists.firstOrNull().orEmpty()
  val credits get() = artists.joinToString()
  val keywords = (listOf(title, album) + artists + lists).joinToString(" ").lowercase(Locale.ROOT)
  val languageHints by lazy {
    buildSet {
      for ((name, script) in listOf("Hindi" to 'ऀ'..'ॿ', "Tamil" to '஀'..'௿',
        "Telugu" to 'ఀ'..'౿', "Punjabi" to '਀'..'੿', "Bengali" to 'ঀ'..'৿',
        "Malayalam" to 'ഀ'..'ൿ', "Kannada" to 'ಀ'..'೿', "Korean" to '가'..'힣',
        "English" to null)) {
        if (keywords.contains(name, true) || (script != null && title.any { it in script })) add(name)
      }
      if ("bollywood" in keywords) add("Hindi")
    }
  }
}

internal data class Listen(val track: Track, val at: LocalDateTime, val ms: Long)
internal data class MixLane(val name: String, val weight: Int, val pool: List<Track>)

// Weighted fair scheduling. A duplicate is consumed only once, even across overlapping playlists.
internal fun blend(
  lanes: List<MixLane>, count: Int, artistGap: Int, novelty: Int = 0, tempo: Int = 0,
  random: Random = Random.Default,
): List<Track> {
  val active = lanes.filter { it.weight > 0 && it.pool.isNotEmpty() }
  val pools = active.map { lane ->
    lane.pool.shuffled(random).sortedByDescending { track ->
      val freshness = if (track.plays == 0) 1 else if (track.plays >= 3 || track.liked) -1 else 0
      val speed = if (track.bpm > 0) (track.bpm - 110).coerceIn(-50, 50) else 0
      freshness * novelty + speed * tempo
    }.toMutableList()
  }
  val chosen = mutableListOf<Track>()
  val used = mutableSetOf<String>()
  val credit = IntArray(active.size)
  while (chosen.size < count) {
    val recent = chosen.takeLast(artistGap.coerceAtLeast(0)).map { it.artist }.toSet()
    val candidates = pools.indices.filter { i ->
      pools[i].removeAll { it.id in used }
      pools[i].isNotEmpty()
    }
    if (candidates.isEmpty()) break
    candidates.forEach { credit[it] += active[it].weight }
    val options = candidates.sortedByDescending { credit[it] }
    fun free(t: Track) = t.artist.isBlank() || t.artist !in recent
    val lane = options.firstOrNull { pools[it].any(::free) } ?: options.first()
    val pool = pools[lane]
    val next = pool.removeAt(pool.indexOfFirst(::free).coerceAtLeast(0))
    credit[lane] -= candidates.sumOf { active[it].weight }
    chosen.add(next)
    used.add(next.id)
  }
  return chosen
}

internal data class Trip(val tracks: List<Track>, val trim: Int) {
  val seconds get() = tracks.sumOf { it.seconds } - trim
}

// Bounded subset sum, retaining predecessors to reconstruct the actual playlist.
internal fun journey(catalog: List<Track>, target: Int, trimLast: Boolean): Trip {
  require(target in 60..21600)
  val songs = catalog.distinctBy { it.id }.filter { it.seconds in 1..86400 }
  val via = IntArray(target + 1) { -1 }
  via[0] = -2
  var highest = 0
  for ((i, song) in songs.withIndex()) {
    val d = song.seconds
    for (s in min(highest, target - d) downTo 0) {
      if (via[s] != -1 && via[s + d] == -1) {
        via[s + d] = i
        highest = maxOf(highest, s + d)
      }
    }
    if (highest == target) break
  }
  var cursor = highest
  val result = mutableListOf<Track>()
  while (cursor > 0) {
    val track = songs[via[cursor]]
    result.add(track)
    cursor -= track.seconds
  }
  result.reverse()
  val left = target - highest
  if (trimLast && left > 0) {
    val used = result.mapTo(mutableSetOf()) { it.id }
    val extra = songs.filter { it.id !in used && it.seconds > left }.minByOrNull { it.seconds }
    if (extra != null) {
      // Trim a longer track to avoid an accidental one-second finale.
      result.add(extra)
      val trim = extra.seconds - left
      val longest = result.maxBy { it.seconds }
      result.remove(longest)
      result.add(longest)
      return Trip(result, trim)
    }
  }
  return Trip(result, 0)
}

internal fun forgotten(history: List<Listen>, today: LocalDate): List<Track> =
  history.groupBy { it.track.id }.values.filter { plays ->
    (plays.size >= 3 || plays.first().track.liked) &&
      plays.all { it.at.toLocalDate() <= today.minusDays(60) }
  }.sortedByDescending { it.size }.map { it.first().track }

internal fun flashback(
  query: String, history: List<Listen>, today: LocalDate, notes: Map<String, String> = emptyMap(),
): List<Listen> {
  val words = query.lowercase(Locale.ROOT).split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotBlank() }
  val weekday = DayOfWeek.values().firstOrNull { it.name.lowercase(Locale.ROOT) in words }
  val month = Month.values().firstOrNull { it.name.lowercase(Locale.ROOT) in words }
  val year = words.mapNotNull { it.toIntOrNull() }.firstOrNull { it in 1900..2200 }
  val day = when {
    "yesterday" in words -> today.minusDays(1)
    "today" in words -> today
    weekday != null && "last" in words && "week" !in words ->
      today.with(TemporalAdjusters.previous(weekday))
    else -> null
  }
  val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
  val hours = when {
    "morning" in words -> 5..11
    "afternoon" in words -> 12..16
    "evening" in words -> 17..20
    "night" in words -> 21..23
    else -> 0..23
  }
  val skip = setOf("that","the","a","an","song","songs","i","played","listened","to","on","at",
    "in","from","my","last","this","week","month","today","yesterday","morning","afternoon",
    "evening","night","by","music","heard","was","it","find","me","show","around")
  val keywords = words.filterNot { it in skip || it.equals(weekday?.name, true) ||
    it.equals(month?.name, true) || it == year?.toString() }
  return history.filter { listen ->
    val at = listen.at
    val date = at.toLocalDate()
    val night = "night" in words && at.hour < 5
    val anchor = if (night) date.minusDays(1) else date
    val week = if ("last" in words) monday.minusWeeks(1) else monday
    val relativeMonth = if ("last" in words) today.minusMonths(1) else today
    (day == null || day == anchor) && (weekday == null || weekday == anchor.dayOfWeek) &&
      (month == null || anchor.month == month) && (year == null || anchor.year == year) &&
      ("week" !in words || (anchor >= week && anchor < week.plusWeeks(1))) &&
      ("month" !in words || (anchor.year == relativeMonth.year && anchor.month == relativeMonth.month)) &&
      (at.hour in hours || night) &&
      keywords.all { word ->
        word in listen.track.keywords || notes[listen.track.id]?.contains(word, true) == true ||
          listen.track.languageHints.any { it.equals(word, true) }
      }
  }
}

internal object TasteCode {
  fun token(artist: String): String {
    val name = artist.trim().lowercase(Locale.ROOT)
    val bytes = MessageDigest.getInstance("SHA-256").digest(name.toByteArray())
    return bytes.take(6).joinToString("") { "%02x".format(it) }
  }

  fun encode(names: List<String>) =
    names.filter { it.isNotBlank() }.map(::token).distinct().take(20).joinToString(".", "AM1.")

  fun parse(input: String): Set<String>? {
    val text = input.trim()
    if (!text.startsWith("AM1.") || text.length > 263) return null
    val values = text.drop(4).split(".")
    return values.toSet().takeIf { values.size in 1..20 && values.size == it.size &&
      values.all { v -> v.matches(Regex("[0-9a-f]{12}")) } }
  }

  fun similarity(a: Set<String>, b: Set<String>): Int =
    if (a.isEmpty() || b.isEmpty()) 0 else 200 * a.intersect(b).size / (a.size + b.size)
}

internal fun clipStart(seconds: Int, length: Int, random: Random = Random.Default): Int {
  val end = (seconds - length).coerceAtLeast(0)
  return random.nextInt(end / 5, end * 4 / 5 + 1)
}
