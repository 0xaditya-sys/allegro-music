package echo.music.iad1tya.playback

import java.util.Locale
import kotlinx.serialization.Serializable

@Serializable
data class Section(val start: Long, val end: Long) {
  fun valid(duration: Long) = start >= 0 && end <= duration && end - start >= 1000
  val label get() = "${momentTime(start)} – ${momentTime(end)}"
}

fun momentTime(ms: Long): String =
  String.format(Locale.ROOT, "%d:%02d", ms / 60000, ms / 1000 % 60)

@Serializable
data class Moment(
  val id: String,
  val name: String,
  val collection: String,
  val songId: String,
  val title: String,
  val artists: List<String>,
  val thumbnail: String?,
  val duration: Long,
  val explicit: Boolean,
  val videoType: String?,
  val section: Section,
) {
  fun shareText() = buildString {
    appendLine(name)
    append(title)
    if (artists.isNotEmpty()) append(" · " + artists.joinToString())
    append("\n" + section.label)
    // Local media identifiers may contain private filesystem paths.
    if (songId.matches(Regex("[A-Za-z0-9_-]{11}"))) {
      append("\nhttps://youtu.be/$songId?t=${section.start / 1000}")
    }
  }
}

@Serializable
data class Arrangement(
  val intro: Long = 0,
  val outro: Long = 0, // Zero follows the actual end, including on a different stream.
  val chorus: Section? = null,
  val extraPlays: Int = 0,
  val profileId: String? = null,
) {
  val timed get() = intro > 0 || outro > 0 || (chorus != null && extraPlays > 0)
}

@Serializable
data class StudioState(
  val moments: List<Moment> = emptyList(),
  val rules: Map<String, Arrangement> = emptyMap(),
) {
  fun setRule(id: String, rule: Arrangement) =
    copy(rules = if (rule == Arrangement()) rules - id else rules + (id to rule))

  fun move(moment: Moment, step: Int): StudioState {
    val indices = moments.indices.filter { moments[it].collection == moment.collection }
    val from = moments.indexOf(moment)
    if (from < 0) return this
    val to = indices.getOrNull(indices.indexOf(from) + step) ?: return this
    return copy(moments = moments.toMutableList().apply { this[from] = this[to]; this[to] = moment })
  }
}

sealed interface CueAction {
  data class Seek(val position: Long) : CueAction
  data class Finish(val restart: Long) : CueAction
  data class Wait(val until: Long) : CueAction
}

// One instance per playback pass. A seek or a pause must not replenish the repeat budget.
class Passage(private val rule: Arrangement, private val cue: Section?, private val loop: Section?) {
  private var remaining = rule.extraPlays.coerceIn(0, 3)
  private var previous: Long? = null

  fun next(position: Long, duration: Long): CueAction? {
    if (duration < 1000) return null
    // Provider lengths are often rounded to whole seconds. Keep finite clips bounded.
    val segment = loop ?: cue?.let { it.copy(end = minOf(it.end, duration)) }
    val window = segment ?: Section(rule.intro, rule.outro.takeIf { it > 0 } ?: duration)
    if (!window.valid(duration)) return null
    val last = previous
    previous = position
    if (position < window.start) return CueAction.Seek(window.start)
    val chorus = rule.chorus
    if (segment == null && remaining > 0 && chorus != null && chorus.valid(duration) &&
      chorus.start >= window.start && chorus.end <= window.end) {
      if (position < chorus.end - 45) return CueAction.Wait(chorus.end)
      // A user seeking past the chorus should not be pulled backwards.
      if (last != null && last < chorus.end && position <= chorus.end + 250) {
        remaining--
        previous = chorus.start
        return CueAction.Seek(chorus.start)
      }
    }
    if (segment == null && rule.outro == 0L) return null
    if (position < window.end - 45) return CueAction.Wait(window.end)
    return if (loop != null) CueAction.Seek(window.start) else CueAction.Finish(window.start)
  }
}
