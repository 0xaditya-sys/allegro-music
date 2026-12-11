package echo.music.iad1tya.explore

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import echo.music.iad1tya.R
import echo.music.iad1tya.playback.PlayerConnection
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

@Composable
internal fun Pulse(connection: PlayerConnection) {
  val prefs = LocalContext.current.explorePrefs()
  var style by remember { mutableIntStateOf(prefs.getInt("style", 0)) }
  var oled by remember { mutableStateOf(prefs.getBoolean("black", false)) }
  var strength by remember { mutableFloatStateOf(prefs.getFloat("strength", 0.85f)) }
  var immersive by rememberSaveable { mutableStateOf(false) }
  val song by connection.mediaMetadata.collectAsState()
  val playing by connection.isPlaying.collectAsState()
  val owner by connection.service.playerFlow.collectAsState()
  val tap = remember(owner) { PulseTap() }
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  var started by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
  DisposableEffect(lifecycle) {
    val listener = LifecycleEventObserver { _, _ ->
      started = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    }
    lifecycle.addObserver(listener)
    onDispose { lifecycle.removeObserver(listener) }
  }
  DisposableEffect(owner, started) {
    val processor = owner?.let { connection.service.pulseProcessor(it) }
    if (started) processor?.spectrumTap = tap::read
    onDispose { processor?.spectrumTap = null }
  }
  var bands by remember { mutableStateOf(FloatArray(BAND_COUNT)) }
  var live by remember { mutableStateOf(false) }
  LaunchedEffect(tap, started, playing) {
    if (!started || !playing) {
      bands = FloatArray(BAND_COUNT)
      live = false
      return@LaunchedEffect
    }
    val fft = Spectrum()
    var last: FloatArray? = null
    var stale = 0
    var raw = FloatArray(BAND_COUNT)
    while (isActive) {
      val packet = tap.frame
      if (packet != null && packet.first !== last) {
        last = packet.first
        stale = 0
        raw = withContext(Dispatchers.Default) { fft.analyze(packet.first, packet.second) }
        live = true
      } else if (++stale > 16) {
        raw.fill(0f)
        live = false
      }
      val old = bands
      bands = FloatArray(BAND_COUNT) { i ->
        old[i] + (raw[i] - old[i]) * if (raw[i] > old[i]) 0.68f else 0.18f
      }
      delay(32)
    }
  }
  if (song == null) {
    Text("Start a song on this device to see its spectrum.")
    return
  }
  val bass = (bands.take(7).maxOrNull() ?: 0f) * strength
  BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = maxWidth > maxHeight
    val artSize = minOf(maxWidth, maxHeight) * (if (wide) .43f else .45f)
    val centerY = if (wide || immersive) .47f else .34f
    val centerX = if (wide && !immersive) .28f else .5f
    Canvas(Modifier.fillMaxSize().clickable { immersive = !immersive }) {
      val center = Offset(size.width * centerX, size.height * centerY)
      val radius = artSize.toPx() * (0.59f + bass * .07f)
      if (!oled) {
        drawRect(Brush.radialGradient(listOf(Color(0xFF583999), Color(0xFF081427), Color.Black),
          center + Offset(bass * radius, -bass * radius / 2), radius * (2.1f + bass)))
        drawCircle(Brush.radialGradient(listOf(Color(0x8835EAB7), Color.Transparent),
          center - Offset(radius, 0f), radius * (1f + bass)), radius * (1f + bass),
          center - Offset(radius, 0f))
      }
      if (style == 0) {
        for (i in 0 until BAND_COUNT * 2) {
          val angle = i * PI / BAND_COUNT
          val v = bands[if (i < BAND_COUNT) i else BAND_COUNT * 2 - 1 - i] * strength
          val direction = Offset(sin(angle).toFloat(), -cos(angle).toFloat())
          drawLine(Color.hsv(162f + (1 - cos(angle).toFloat()) * 58, .55f, .99f),
            center + direction * radius, center + direction * (radius * (1.03f + v * .46f)),
            radius * .043f, StrokeCap.Round)
        }
      } else {
        val width = if (wide && !immersive) size.width * .5f else size.width * .9f
        val dx = width / BAND_COUNT
        val y = center.y + radius * 1.49f
        for (i in bands.indices) {
          val x = center.x - width / 2 + (i + .5f) * dx
          val h = radius * (.024f + .36f * strength * bands[i])
          drawLine(Color.hsv(160f + 115f * i / BAND_COUNT, .54f, 1f),
            Offset(x, y - h), Offset(x, y + h), dx * .53f, StrokeCap.Round)
        }
      }
    }
    AsyncImage(song?.thumbnailUrl, null, modifier = Modifier
      .offset(maxWidth * centerX - artSize / 2, maxHeight * centerY - artSize / 2)
      .size(artSize).graphicsLayer { scaleX = 1 + bass * .09f; scaleY = scaleX }
      .clip(CircleShape).background(Color(0xFF25233A)).clickable { immersive = !immersive },
      contentScale = ContentScale.Crop)
    if (!immersive) {
      Column(Modifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter)
        .fillMaxWidth(if (wide) .44f else 1f).heightIn(max = if (wide) maxHeight else maxHeight * .42f)
        .verticalScroll(rememberScrollState()).background(Color.Black.copy(alpha = .53f), RoundedCornerShape(20.dp))
        .padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(song?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis,
          style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(if (playing && !live) "Waiting for local PCM audio" else song?.artists?.joinToString { it.name }.orEmpty(),
          maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.LightGray)
        Row {
          IconButton(onClick = {
            if (connection.service.moments.localPlayback() && !connection.lanSync.isRemoteControlling.value &&
              connection.shouldBlockPlaybackChanges?.invoke() != true) {
              if (playing) connection.player.pause() else connection.player.play()
            }
          }) { Icon(painterResource(if (playing) R.drawable.pause else R.drawable.play), "Play or pause") }
          IconButton(onClick = {
            style = 1 - style
            prefs.edit().putInt("style", style).apply()
          }) { Icon(painterResource(R.drawable.graphic_eq), "Change visualizer") }
          TextButton(onClick = {
            oled = !oled
            prefs.edit().putBoolean("black", oled).apply()
          }) { Text(if (oled) "Glow" else "OLED", color = Mode.PULSE.color) }
          IconButton(onClick = { immersive = true }) { Icon(painterResource(R.drawable.fullscreen), "Hide controls") }
        }
        Text("Intensity", style = MaterialTheme.typography.labelSmall)
        Slider(strength, { strength = it }, valueRange = 0f..1.25f,
          onValueChangeFinished = { prefs.edit().putFloat("strength", strength).apply() })
      }
    }
  }
}
