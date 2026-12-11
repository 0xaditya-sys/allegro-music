package echo.music.iad1tya.playback

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import echo.music.dsp.core.models.ParametricEQBand
import echo.music.dsp.core.models.SavedEQProfile
import echo.music.iad1tya.extensions.toMediaItem
import echo.music.iad1tya.models.MediaMetadata
import echo.music.iad1tya.playback.queues.ListQueue
import echo.music.iad1tya.playback.queues.Queue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val directorPresets = listOf(
  Triple("bass", "Bass", 100.0),
  Triple("voice", "Vocals", 2400.0),
  Triple("air", "Air", 10000.0),
).map { (id, name, frequency) ->
  SavedEQProfile(
    id = "allegro.$id", name = name, preamp = -3.0,
    bands = listOf(ParametricEQBand(frequency, 3.0, 0.8)),
  )
}

private const val START = "allegro.moment.start"
private const val END = "allegro.moment.end"

private fun Moment.item(): MediaItem {
  val item = MediaMetadata(
    id = songId, title = title, artists = artists.map { MediaMetadata.Artist(null, it) },
    duration = (duration / 1000).toInt(), thumbnailUrl = thumbnail, explicit = explicit,
    musicVideoType = videoType,
  ).toMediaItem()
  val extras = Bundle(item.mediaMetadata.extras ?: Bundle()).apply {
    putLong(START, section.start)
    putLong(END, section.end)
  }
  return item.buildUpon()
    .setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build()).build()
}

private fun MediaItem.section() =
  mediaMetadata.extras?.takeIf { it.containsKey(END) }?.let { Section(it.getLong(START), it.getLong(END)) }

class MomentQueue(title: String, moments: List<Moment>, val finite: Boolean = false) :
  Queue by ListQueue(title, moments.map { it.item() }, position = moments.first().section.start)

class MomentController(
  private val service: MusicService,
  private val reschedule: () -> Unit,
) {
  private val prefs = service.getSharedPreferences("allegro_moments", Context.MODE_PRIVATE)
  private val json = Json { ignoreUnknownKeys = true }
  private val saved = MutableStateFlow(
    runCatching { json.decodeFromString<StudioState>(prefs.getString("studio", null) ?: "{}") }
      .getOrDefault(StudioState())
  )
  val state = saved.asStateFlow()
  private val activeLoop = MutableStateFlow<Section?>(null)
  val loop = activeLoop.asStateFlow()
  private val handler = Handler(Looper.getMainLooper())
  private val tick = Runnable { evaluate() }
  private var passage: Passage? = null
  private val player get() = service.player

  fun localPlayback() = service.castConnectionHandler?.isCasting?.value != true &&
    service.listenTogetherManager.roomState.value == null

  // A planned end is a completed listen, even though it uses a Media3 seek.
  var advancing = false
    private set

  fun update(transform: (StudioState) -> StudioState) {
    val before = saved.value
    val after = transform(before)
    prefs.edit().putString("studio", json.encodeToString(after)).apply()
    saved.value = after
    if (before.rules != after.rules) {
      passage = null
      refresh()
      reschedule()
    }
  }

  fun setLoop(section: Section?) {
    if (section != null && (!localPlayback() || service.isCurrentEpisode || !section.valid(player.duration))) return
    activeLoop.value = section
    passage = null
    if (section != null) {
      player.seekTo(section.start)
      player.play()
    }
    refresh()
    reschedule()
  }

  fun transition() {
    activeLoop.value = null
    passage = null
    stop()
  }

  fun stop() = handler.removeCallbacks(tick)

  fun needsTimeline(item: MediaItem?): Boolean =
    item != null && (item.section() != null || saved.value.rules[item.mediaId]?.timed == true)

  fun refresh() {
    stop()
    if (player.playWhenReady && (activeLoop.value != null || needsTimeline(player.currentMediaItem))) {
      handler.post(tick)
    }
  }

  private fun evaluate() {
    if (!player.playWhenReady || !player.isCurrentMediaItemSeekable || !localPlayback() ||
      service.isCurrentEpisode) return
    val item = player.currentMediaItem ?: return
    val current = passage ?: Passage(
      saved.value.rules[item.mediaId] ?: Arrangement(), item.section(), activeLoop.value
    ).also { passage = it }
    val position = player.currentPosition
    // Apply the intro as soon as the timeline is known, before audio starts.
    if (!player.isPlaying) {
      val start = activeLoop.value?.start ?: item.section()?.start ?: saved.value.rules[item.mediaId]?.intro
      if (player.playbackState == Player.STATE_BUFFERING && start != null &&
        position < start && start <= player.duration - 1000) player.seekTo(start)
      return
    }
    when (val action = current.next(position, player.duration)) {
      null -> return
      is CueAction.Wait -> {
        val delay = ((action.until - position - 45) / player.playbackParameters.speed).toLong()
        handler.postDelayed(tick, delay.coerceIn(15, 500))
      }
      is CueAction.Seek -> player.seekTo(action.position)
      is CueAction.Finish -> {
        passage = null
        val finite = (service.activeQueue.value as? MomentQueue)?.finite == true
        when {
          finite && player.currentMediaItemIndex >= player.mediaItemCount - 1 -> {
            player.pause()
            player.seekTo(action.restart)
          }
          !finite && player.repeatMode == Player.REPEAT_MODE_ONE -> player.seekTo(action.restart)
          finite || player.hasNextMediaItem() -> {
            val next = if (finite) player.currentMediaItemIndex + 1 else player.nextMediaItemIndex
            val target = player.getMediaItemAt(next)
            val start = target.section()?.start ?: saved.value.rules[target.mediaId]?.intro ?: 0L
            advancing = true
            try {
              player.seekTo(next, start)
            } finally {
              advancing = false
            }
          }
          player.repeatMode == Player.REPEAT_MODE_ALL -> player.seekTo(action.restart)
          else -> {
            player.pause()
            player.seekTo(action.restart)
          }
        }
      }
    }
  }
}
