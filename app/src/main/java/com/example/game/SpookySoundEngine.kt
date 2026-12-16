package com.example.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

class SpookySoundEngine {
  private enum class SfxKind {
    BOOST,
    SHOOT,
    POP,
    MONEY,
    UPGRADE,
    SIZE_UP,
    CLONE,
    TICK,
    BLAST,
    HURT,
    VICTORY,
    GAME_OVER
  }

  private data class ActiveSfx(
    val kind: SfxKind,
    val param: Int = 1,
    var ageSec: Float = 0f,
    val durationSec: Float
  )

  private val pendingSfx = ConcurrentLinkedQueue<ActiveSfx>()

  @Volatile var isMuted: Boolean = false
  @Volatile var isMusicActive: Boolean = false
  @Volatile private var baseFreqHz: Float = 110f
  @Volatile private var tempoBpm: Float = 90f
  @Volatile private var dissonance: Float = 0.2f
  @Volatile private var running: Boolean = false

  private var audioThread: Thread? = null

  fun start() {
    if (running) return
    running = true
    audioThread = thread(start = true, isDaemon = true, name = "SpookySynthMixer") {
      runAudioLoop()
    }
  }

  fun setLevelMood(spec: LevelSpec) {
    baseFreqHz = spec.baseFreqHz
    tempoBpm = spec.tempoBpm
    dissonance = spec.dissonance
  }

  fun playJetpackBoost() {
    if (!isMuted) enqueue(ActiveSfx(SfxKind.BOOST, durationSec = 0.14f))
  }

  fun playShoot(weaponTier: Int) {
    if (!isMuted) enqueue(ActiveSfx(SfxKind.SHOOT, param = weaponTier, durationSec = 0.08f))
  }

  fun playBubblePop() {
    if (!isMuted) enqueue(ActiveSfx(SfxKind.POP, durationSec = 0.11f))
  }

  fun playMoneyCollect() {
    if (!isMuted) enqueue(ActiveSfx(SfxKind.MONEY, durationSec = 0.22f))
  }

  fun playWeaponUpgrade() {
    if (!isMuted) enqueue(ActiveSfx(SfxKind.UPGRADE, durationSec = 0.42f))
  }

  fun playSizeUp() {
    if (!isMuted) enqueue(ActiveSfx(SfxKind.SIZE_UP, durationSec = 0.34f))
  }

  fun playCloneSpawn() {
    if (!isMuted) enqueue(ActiveSfx(SfxKind.CLONE, durationSec = 0.38f))
  }

  fun playCountdownTick(number: Int) {
    if (!isMuted) enqueue(ActiveSfx(SfxKind.TICK, param = number, durationSec = 0.12f))
  }

  fun playRedBlast() {
    if (!isMuted) enqueue(ActiveSfx(SfxKind.BLAST, durationSec = 0.45f))
  }

  fun playHurt() {
    if (!isMuted) enqueue(ActiveSfx(SfxKind.HURT, durationSec = 0.28f))
  }

  fun playVictory() {
    if (!isMuted) enqueue(ActiveSfx(SfxKind.VICTORY, durationSec = 0.75f))
  }

  fun playGameOver() {
    if (!isMuted) enqueue(ActiveSfx(SfxKind.GAME_OVER, durationSec = 0.85f))
  }

  private fun enqueue(sfx: ActiveSfx) {
    if (pendingSfx.size < 24) {
      pendingSfx.add(sfx)
    }
  }

  fun stop() {
    running = false
    audioThread?.join(300)
    audioThread = null
  }

  private fun runAudioLoop() {
    val sampleRate = 22050
    val minBuffer = AudioTrack.getMinBufferSize(
      sampleRate,
      AudioFormat.CHANNEL_OUT_MONO,
      AudioFormat.ENCODING_PCM_16BIT
    )
    if (minBuffer <= 0) return

    val track = try {
      AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        )
        .setBufferSizeInBytes(minBuffer.coerceAtLeast(2048))
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build()
    } catch (e: Exception) {
      Log.w("SpookySound", "AudioTrack unavailable: ${e.message}")
      return
    }

    try {
      track.play()
      val chunkSamples = 512
      val pcm = ShortArray(chunkSamples)
      val activeVoices = mutableListOf<ActiveSfx>()
      val rng = Random(42)
      val dt = 1f / sampleRate

      var dronePhase = 0.0
      var subPhase = 0.0
      var bellPhase = 0.0
      var windLp = 0f
      var musicClock = 0.0

      // Spooky harmonic minor / diminished intervals in semitone ratios
      val spookyRatios = floatArrayOf(1f, 1.1892f, 1.3348f, 1.4142f, 1.4983f, 1.5874f, 1.8877f, 2f)

      while (running) {
        while (true) {
          val next = pendingSfx.poll() ?: break
          activeVoices.add(next)
        }

        val muted = isMuted
        val musicOn = isMusicActive && !muted
        val root = baseFreqHz.toDouble()
        val beatSec = (60.0 / tempoBpm.coerceAtLeast(60f)).coerceIn(0.25, 1.0)
        val diss = dissonance

        for (i in 0 until chunkSamples) {
          var sample = 0f

          if (musicOn) {
            musicClock += dt
            val vibrato = sin(2.0 * PI * 4.5 * musicClock) * (0.015 + diss * 0.02)
            val droneFreq = root * (1.0 + vibrato)
            dronePhase += (2.0 * PI * droneFreq) / sampleRate
            subPhase += (2.0 * PI * (root * 0.5)) / sampleRate

            val drone = (sin(dronePhase) * 0.14 + sin(dronePhase * 1.498) * (0.05 + diss * 0.05) + sin(subPhase) * 0.10).toFloat()

            // Eerie haunted chime arpeggio
            val stepIndex = (musicClock / (beatSec * 0.5)).toInt()
            val notePhaseTime = (musicClock % (beatSec * 0.5)).toFloat()
            val noteEnv = kotlin.math.exp(-notePhaseTime * 6.5f)
            val ratio = spookyRatios[(stepIndex * 3 + (stepIndex / 4)) % spookyRatios.size]
            val bellFreq = root * 2.0 * ratio
            bellPhase += (2.0 * PI * bellFreq) / sampleRate
            val bell = (sin(bellPhase) + 0.3 * sin(bellPhase * 2.75)).toFloat() * noteEnv * 0.09f

            // Ghostly wind bed
            val white = rng.nextFloat() * 2f - 1f
            windLp += 0.04f * (white - windLp)
            val wind = windLp * 0.04f

            sample += drone + bell + wind
          }

          if (!muted && activeVoices.isNotEmpty()) {
            val iter = activeVoices.iterator()
            while (iter.hasNext()) {
              val v = iter.next()
              v.ageSec += dt
              if (v.ageSec >= v.durationSec) {
                iter.remove()
                continue
              }
              val p = (v.ageSec / v.durationSec).coerceIn(0f, 1f)
              val env = 1f - p
              val t = v.ageSec
              val sfxSample = when (v.kind) {
                SfxKind.BOOST -> {
                  val noise = rng.nextFloat() * 2f - 1f
                  val rumble = sin(2f * PI.toFloat() * (140f + 90f * env) * t)
                  (noise * 0.22f + rumble * 0.15f) * env
                }
                SfxKind.SHOOT -> {
                  val f0 = 620f + (v.param - 1) * 110f
                  val f = f0 * (1f - 0.55f * p)
                  sin(2f * PI.toFloat() * f * t) * env * 0.18f
                }
                SfxKind.POP -> {
                  val f = 380f + 520f * p
                  sin(2f * PI.toFloat() * f * t) * env * env * 0.26f
                }
                SfxKind.MONEY -> {
                  val f = if (p < 0.45f) 880f else 1318.5f
                  sin(2f * PI.toFloat() * f * t) * env * 0.26f
                }
                SfxKind.UPGRADE -> {
                  val step = (p * 4f).toInt()
                  val freqs = floatArrayOf(523.25f, 659.25f, 783.99f, 1046.5f)
                  val f = freqs[step.coerceIn(0, 3)]
                  (sin(2f * PI.toFloat() * f * t) + 0.35f * sin(2f * PI.toFloat() * f * 2f * t)) * env * 0.28f
                }
                SfxKind.SIZE_UP -> {
                  val f = 220f + 440f * p
                  sin(2f * PI.toFloat() * f * t) * env * 0.26f
                }
                SfxKind.CLONE -> {
                  val f1 = 440f + 220f * sin(p * 12f)
                  val f2 = 660f
                  (sin(2f * PI.toFloat() * f1 * t) + sin(2f * PI.toFloat() * f2 * t)) * 0.16f * env
                }
                SfxKind.TICK -> {
                  val f = when (v.param) {
                    1 -> 980f
                    2 -> 760f
                    else -> 600f
                  }
                  sin(2f * PI.toFloat() * f * t) * kotlin.math.exp(-p * 10f) * 0.35f
                }
                SfxKind.BLAST -> {
                  val noise = rng.nextFloat() * 2f - 1f
                  val boom = sin(2f * PI.toFloat() * (110f * (1f - 0.7f * p)) * t)
                  (boom * 0.45f + noise * 0.35f) * env
                }
                SfxKind.HURT -> {
                  val f = 190f - 95f * p
                  val buzz = sin(2f * PI.toFloat() * f * t) + sin(2f * PI.toFloat() * f * 1.41f * t)
                  buzz * 0.24f * env
                }
                SfxKind.VICTORY -> {
                  val step = (p * 4f).toInt()
                  val freqs = floatArrayOf(440f, 554.37f, 659.25f, 880f)
                  val f = freqs[step.coerceIn(0, 3)]
                  sin(2f * PI.toFloat() * f * t) * env * 0.3f
                }
                SfxKind.GAME_OVER -> {
                  val step = (p * 4f).toInt()
                  val freqs = floatArrayOf(329.63f, 293.66f, 261.63f, 196.00f)
                  val f = freqs[step.coerceIn(0, 3)]
                  (sin(2f * PI.toFloat() * f * t) + 0.3f * sin(2f * PI.toFloat() * f * 1.414f * t)) * env * 0.3f
                }
              }
              sample += sfxSample
            }
          }

          val clamped = tanh(sample.toDouble()).toFloat()
          pcm[i] = (clamped * 28000f).toInt().coerceIn(-32767, 32767).toShort()
        }

        if (muted && !musicOn && activeVoices.isEmpty()) {
          pcm.fill(0)
        }
        val written = track.write(pcm, 0, chunkSamples)
        if (written < 0) break
      }
    } catch (e: Exception) {
      Log.w("SpookySound", "Audio loop stopped: ${e.message}")
    } finally {
      try {
        track.stop()
        track.release()
      } catch (_: Exception) {
      }
    }
  }
}
