package com.music.echo.playback

import echo.music.iad1tya.playback.Arrangement
import echo.music.iad1tya.playback.CueAction
import echo.music.iad1tya.playback.Moment
import echo.music.iad1tya.playback.Passage
import echo.music.iad1tya.playback.Section
import echo.music.iad1tya.playback.StudioState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class MomentRulesTest {
  private val chorus = Section(12000, 20000)
  private val rule = Arrangement(3000, 35000, chorus, 2, "allegro.bass")
  private val moment = Moment("1", "Solo", "Set", "abc01234_-X", "Music", listOf("A"),
    null, 40000, false, null, chorus)

  @Test fun trimAndPlayChorusExactlyThreeTimes() {
    val pass = Passage(rule, null, null)
    assertEquals(CueAction.Seek(3000), pass.next(0, 40000))
    repeat(2) {
      assertEquals(CueAction.Wait(20000), pass.next(12000, 40000))
      assertEquals(CueAction.Seek(12000), pass.next(19970, 40000))
    }
    assertEquals(CueAction.Wait(35000), pass.next(12000, 40000))
    assertEquals(CueAction.Wait(35000), pass.next(20000, 40000))
    assertEquals(CueAction.Finish(3000), pass.next(35000, 40000))
  }

  @Test fun seekPastChorusDoesNotSnapBack() {
    val pass = Passage(rule, null, null)
    pass.next(3000, 40000)
    assertEquals(CueAction.Wait(35000), pass.next(30000, 40000))
  }

  @Test fun repeatedSectionCanEndAtTrimPoint() {
    val pass = Passage(rule.copy(outro = 20000, extraPlays = 1), null, null)
    pass.next(18000, 40000)
    assertEquals(CueAction.Seek(12000), pass.next(20000, 40000))
    assertEquals(CueAction.Finish(3000), pass.next(20000, 40000))
  }

  @Test fun sameSongDifferentSegmentsKeepTheirOwnBounds() {
    val first = Passage(rule, chorus, null)
    val second = Passage(rule, Section(500, 4500), null)
    assertEquals(CueAction.Seek(12000), first.next(0, 40000))
    assertEquals(CueAction.Finish(12000), first.next(20000, 40000))
    assertEquals(CueAction.Seek(500), second.next(0, 40000))
    assertEquals(CueAction.Finish(500), second.next(4500, 40000))
  }

  @Test fun loopOverridesSavedCueAndDirectorUntilStopped() {
    val pass = Passage(rule, chorus, Section(1000, 5000))
    repeat(12) {
      assertEquals(CueAction.Wait(5000), pass.next(1000, 40000))
      assertEquals(CueAction.Seek(1000), pass.next(5000, 40000))
    }
  }

  @Test fun invalidOrUnknownDurationNeverCausesASeekCycle() {
    assertNull(Passage(rule, null, null).next(0, -1))
    assertNull(Passage(rule, null, null).next(0, 5000))
    assertNull(Passage(rule, null, Section(0, 50)).next(0, 40000))
    assertNull(Passage(Arrangement(profileId = "bass"), null, null).next(0, 40000))
  }

  @Test fun introOnlyLeavesNaturalEndToPlayer() {
    val pass = Passage(Arrangement(intro = 1500), null, null)
    assertEquals(CueAction.Seek(1500), pass.next(0, 40000))
    assertNull(pass.next(1500, 40000))
  }

  @Test fun settingsSurviveSerializationAndResetKeepsMoments() {
    val state = StudioState(listOf(moment)).setRule(moment.songId, rule)
    val restored = Json.decodeFromString<StudioState>(Json.encodeToString(state))
    assertEquals(state, restored)
    assertEquals(StudioState(listOf(moment)), restored.setRule(moment.songId, Arrangement()))
  }

  @Test fun moveOnlyWithinCollection() {
    val other = moment.copy(id = "2", collection = "Other")
    val last = moment.copy(id = "3")
    val state = StudioState(listOf(moment, other, last))
    assertEquals(listOf(last, other, moment), state.move(last, -1).moments)
    assertEquals(state, state.move(other, 1))
  }

  @Test fun sharesTimestampButNeverLocalPathOrStreamUrl() {
    assertTrue(moment.shareText().contains("https://youtu.be/abc01234_-X?t=12"))
    for (id in listOf("content://private/media", "https://host/private?token=abc")) {
      val text = moment.copy(songId = id).shareText()
      assertFalse(text.contains("private"))
      assertTrue(text.contains("0:12 – 0:20"))
    }
  }
}
