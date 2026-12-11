package echo.music.iad1tya.explore

import echo.music.iad1tya.playback.Arrangement
import echo.music.iad1tya.playback.CueAction
import echo.music.iad1tya.playback.Passage
import echo.music.iad1tya.playback.Section
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class DiscoveryTest {
  private fun song(i: Int, length: Int = 150) = Track("s$i", "Song $i", listOf("Artist $i"), length)
  private val today = LocalDate.of(2026, 12, 12)
  private fun listen(i: Int, days: Long, hour: Int = 14) =
    Listen(song(i), today.minusDays(days).atTime(hour, 0), 90000L)

  @Test fun blendHonorsWeightsAndSuppressesDuplicates() {
    val mix = blend(listOf(MixLane("A", 3, (1..30).map { song(it) }),
      MixLane("B", 1, (31..60).map { song(it) })), 20, 2, random = Random(7))
    assertEquals(15, mix.count { it.id.substring(1).toInt() <= 30 })
    assertEquals(20, mix.distinctBy { it.id }.size)
  }

  @Test fun overlappingPoolsAndEmptySourcesCannotStall() {
    val songs = (0..4).map { song(it) }
    val result = blend(listOf(MixLane("1", 1, songs), MixLane("2", 4, songs),
      MixLane("3", 0, listOf(song(99)))), 40, 3)
    assertEquals(songs.toSet(), result.toSet())
    assertEquals(5, result.size)
    assertTrue(blend(listOf(MixLane("zero", 0, songs)), 10, 2).isEmpty())
  }

  @Test fun blendCanSpaceArtistsAndPreferSpeedOrDiscovery() {
    val a = song(1).copy(bpm = 160, plays = 4)
    val b = song(2).copy(artists = a.artists, bpm = 150)
    val c = song(3).copy(bpm = 80)
    val pool = listOf(MixLane("test", 1, listOf(a, b, c)))
    assertEquals(listOf(a, c, b), blend(pool, 3, 1, tempo = 1))
    assertEquals(c, blend(pool, 1, 0, tempo = -1).first())
    assertFalse(a in blend(pool, 2, 0, novelty = 1))
  }

  @Test fun journeyFindsWholeSongSubsetBeforeTrimming() {
    val trip = journey(listOf(song(0, 235), song(1, 201), song(2, 159)), 360, true)
    assertEquals(360, trip.seconds)
    assertEquals(0, trip.trim)
    assertEquals(listOf("s1", "s2"), trip.tracks.map { it.id })
  }

  @Test fun finalTrimNeverInventsTimeOrRepeatsTracks() {
    val songs = listOf(song(1, 160), song(2, 130), song(0, -1), song(2, 130))
    val trip = journey(songs, 200, true)
    assertEquals(200, trip.seconds)
    assertEquals(90, trip.trim)
    assertEquals(160, journey(songs, 200, false).seconds)
    assertEquals(290, journey(songs, 720, true).seconds)
    assertEquals(60, journey(songs, 60, true).seconds)
  }

  @Test fun journeyFitsRandomTargetsWithoutInvalidSegments() {
    val rng = Random(42)
    repeat(100) {
      val tracks = List(25) { song(it, rng.nextInt(1, 400)) }
      val target = rng.nextInt(60, 5400)
      val trip = journey(tracks, target, true)
      assertEquals(minOf(target, tracks.sumOf { it.seconds }), trip.seconds)
      assertTrue(trip.tracks.last().seconds > trip.trim)
      assertEquals(trip.tracks.size, trip.tracks.distinctBy { it.id }.size)
    }
  }

  @Test fun lastFridayNightIncludesEarlySaturdayButNotFridayMorning() {
    val history = listOf(listen(1, 1, 21), listen(2, 0, 2), listen(3, 1, 3), listen(4, 8, 22))
    val matches = flashback("that song I played last Friday night", history, today)
    assertEquals(listOf("s1", "s2"), matches.map { it.track.id })
  }

  @Test fun flashbackCombinesLanguageAndDateAndNotes() {
    val hindi = listen(1, 1).copy(track = song(1).copy(title = "सपना"))
    val history = listOf(hindi, listen(3, 1), listen(2, 20))
    assertEquals(listOf(hindi), flashback("Hindi yesterday", history, today))
    assertEquals("s2", flashback("last month train", history, today, mapOf("s2" to "Train ride")).single().track.id)
    assertEquals(2, flashback("December 2026", history, today).size)
    assertEquals(1, flashback("Artist 3", history, today).size)
  }

  @Test fun forgottenRequiresAnOldFavoriteAndNoRecentPlay() {
    val prior = listOf(listen(1, 90), listen(1, 80), listen(1, 61), listen(2, 120))
    assertEquals(listOf(song(1)), forgotten(prior, today))
    assertTrue(forgotten(prior + listen(1, 1), today).isEmpty())
    assertEquals(1, forgotten(listOf(listen(3, 65).copy(track = song(3).copy(liked = true))), today).size)
  }

  @Test fun dnaCodesAreCaseInsensitiveBoundedAndDoNotExposeArtistText() {
    val code = TasteCode.encode(listOf("Artist One", "artist ONE ", "Artist Two"))
    assertFalse(code.contains("Artist"))
    val a = TasteCode.parse(code)!!
    val b = TasteCode.parse(TasteCode.encode(listOf("artist two", "Artist Three")))!!
    assertEquals(2, a.size)
    assertEquals(50, TasteCode.similarity(a, b))
    assertEquals(100, TasteCode.similarity(a, a))
    assertEquals(0, TasteCode.similarity(a, emptySet()))
    assertEquals(20, TasteCode.parse(TasteCode.encode(List(40) { "artist $it" }))!!.size)
  }

  @Test fun malformedOrRepeatedFingerprintsAreRejected() {
    assertNull(TasteCode.parse("AM1."))
    assertNull(TasteCode.parse("AM1.aaaaaaaaaaaa.aaaaaaaaaaaa"))
    assertNull(TasteCode.parse("AM1.1234567890xx"))
    assertNull(TasteCode.parse("AM2.aaaaaaaaaaaa"))
  }

  @Test fun roundedLengthsFinishAtTheActualStreamEnd() {
    val pass = Passage(Arrangement(), Section(0, 60000), null)
    assertEquals(CueAction.Wait(59500), pass.next(1000, 59500))
    assertEquals(CueAction.Finish(0), pass.next(59480, 59500))
  }

  @Test fun rushClipsStayWithinTheSong() {
    for (seconds in 6..300) for (length in listOf(1, 3, 5)) {
      val start = clipStart(seconds, length)
      assertTrue(start >= 0 && start + length <= seconds)
    }
  }

  @Test fun pulseRespondsToRealFrequencyAndSilence() {
    val spectrum = Spectrum()
    fun peak(hz: Int): Int {
      val bands = spectrum.analyze(FloatArray(2048) { sin(2 * PI * it * hz / 48000).toFloat() }, 48000)
      assertTrue(bands.max() > 0.85f)
      return bands.indices.maxBy { bands[it] }
    }
    assertTrue(peak(94) < 7)
    assertTrue(peak(6000) > 20)
    assertTrue(spectrum.analyze(FloatArray(2048), 44100).all { it == 0f })
  }

  @Test fun pulseReadsStereoWithoutModifyingPcmOrBufferPosition() {
    val buffer = ByteBuffer.allocate(8196).order(ByteOrder.LITTLE_ENDIAN)
    repeat(2049) { buffer.putShort(16384); buffer.putShort(0) }
    buffer.position(4)
    val original = buffer.array().clone()
    val tap = PulseTap()
    tap.read(buffer, 44100, 2)
    assertEquals(4, buffer.position())
    assertArrayEquals(original, buffer.array())
    assertTrue(tap.frame!!.first.all { it == .25f })
    assertEquals(44100, tap.frame!!.second)
  }
}
