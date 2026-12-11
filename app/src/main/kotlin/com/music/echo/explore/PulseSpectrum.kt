package echo.music.iad1tya.explore

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

internal const val BAND_COUNT = 30
private const val SIZE = 2048
internal class PulseTap {
  private var samples = FloatArray(SIZE)
  private var cursor = 0
  @Volatile var frame: Pair<FloatArray, Int>? = null
    private set

  // Never advance the renderer's buffer. The reader only sees complete, immutable windows.
  fun read(audio: ByteBuffer, rate: Int, channels: Int) {
    if (rate <= 0 || channels <= 0) return
    val input = audio.duplicate().order(ByteOrder.LITTLE_ENDIAN)
    while (input.remaining() >= channels * 2) {
      var mono = 0
      repeat(channels) { mono += input.short.toInt() }
      samples[cursor++] = mono / (32768f * channels)
      if (cursor == SIZE) {
        frame = samples to rate
        samples = FloatArray(SIZE)
        cursor = 0
      }
    }
  }
}

internal class Spectrum {
  private val window = DoubleArray(SIZE) { 0.5 - 0.5 * cos(2 * PI * it / (SIZE - 1)) }
  private val real = DoubleArray(SIZE)
  private val imaginary = DoubleArray(SIZE)
  private val bins = IntArray(SIZE / 2)
  private var sampleRate = 0

  // Radix-2 FFT with a Hann window. Group the positive frequencies on a log scale.
  fun analyze(samples: FloatArray, rate: Int): FloatArray {
    require(samples.size == SIZE && rate > 0)
    if (sampleRate != rate) {
      sampleRate = rate
      for (i in 1 until bins.size) {
        val hz = i * rate.toDouble() / SIZE
        bins[i] = (ln(hz / 35) / ln(500.0) * BAND_COUNT).toInt().coerceIn(0, BAND_COUNT - 1)
      }
    }
    imaginary.fill(0.0)
    for (i in samples.indices) real[Integer.reverse(i) ushr (32 - SIZE.countTrailingZeroBits())] =
      samples[i] * window[i]
    var width = 2
    while (width <= SIZE) {
      val angle = -2 * PI / width
      val c = cos(angle)
      val s = sin(angle)
      for (base in 0 until SIZE step width) {
        var x = 1.0
        var y = 0.0
        for (i in base until base + width / 2) {
          val j = i + width / 2
          val a = real[j] * x - imaginary[j] * y
          val b = real[j] * y + imaginary[j] * x
          real[j] = real[i] - a
          imaginary[j] = imaginary[i] - b
          real[i] += a
          imaginary[i] += b
          val nx = x * c - y * s
          y = x * s + y * c
          x = nx
        }
      }
      width *= 2
    }
    val power = DoubleArray(BAND_COUNT)
    for (i in 1 until SIZE / 2) power[bins[i]] += real[i] * real[i] + imaginary[i] * imaginary[i]
    return FloatArray(BAND_COUNT) {
      ((10 * log10(1e-12 + power[it] / (SIZE * SIZE / 16.0)) + 65) / 65).toFloat().coerceIn(0f, 1f)
    }
  }
}
