package com.example.tools

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

data class AudioTrackData(
    val title: String,
    val sampleRate: Int,
    val samples: FloatArray,
) {
    val durationSec: Float
        get() = if (sampleRate > 0) samples.size.toFloat() / sampleRate else 0f
}

data class ProcessedStereoAudio(
    val left: FloatArray,
    val right: FloatArray,
    val sampleRate: Int,
) {
    val durationSec: Float
        get() = if (sampleRate > 0) left.size.toFloat() / sampleRate else 0f
}

enum class VibePreset(
    val label: String,
    val subtitle: String,
    val speed: Float,
    val bassDb: Float,
    val trebleDb: Float,
    val reverbWet: Float,
    val delayWet: Float,
    val lowPassHz: Float,
    val spatial8D: Boolean,
    val fadeInSec: Float,
    val fadeOutSec: Float,
    val normalize: Boolean,
) {
    AUTO_BEST("Auto Best", "Loudest 30s drop · balanced master", 1.0f, 3.0f, 2.0f, 0.14f, 0.0f, 0f, false, 0.8f, 2.0f, true),
    SLOWED_REVERB("Slowed + Reverb", "0.82× dreamy wide reverb wash", 0.82f, 2.5f, -1.5f, 0.42f, 0.12f, 8200f, false, 1.0f, 3.0f, true),
    NIGHTCORE("Nightcore", "1.24× sped-up crisp energy", 1.24f, 2.0f, 4.0f, 0.10f, 0.0f, 0f, false, 0.4f, 1.6f, true),
    BASS_BOOST("Bass Boost", "+7 dB deep sub punch & limiter", 1.0f, 7.5f, 1.5f, 0.08f, 0.0f, 0f, false, 0.5f, 1.8f, true),
    SPATIAL_8D("8D Spatial", "Moving L/R headphone pan", 0.96f, 2.0f, 1.5f, 0.34f, 0.08f, 0f, true, 0.8f, 2.2f, true),
    LOFI_CHILL("Lo-Fi Chill", "0.94× warm tape filter & echo", 0.94f, 3.0f, -4.0f, 0.28f, 0.18f, 4600f, false, 1.2f, 2.8f, true),
    CLEAN_RING("Clean Ring", "Loud crisp 1.0× phone ringtone", 1.0f, 1.0f, 1.5f, 0.0f, 0.0f, 0f, false, 0.3f, 1.4f, true),
}

data class AudioEditParams(
    val startSec: Float = 0f,
    val endSec: Float = 30f,
    val speed: Float = 1.0f,
    val bassDb: Float = 0f,
    val trebleDb: Float = 0f,
    val reverbWet: Float = 0f,
    val delayWet: Float = 0f,
    val drive: Float = 0f,
    val lowPassHz: Float = 0f,
    val spatial8D: Boolean = false,
    val reverse: Boolean = false,
    val fadeInSec: Float = 0.5f,
    val fadeOutSec: Float = 1.5f,
    val normalize: Boolean = true,
)

object AudioDspEngine {

    /**
     * Queries a user-friendly display name for a picked audio Uri.
     */
    fun resolveDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.substringBeforeLast('.') else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Caliber Track"
    }

    /**
     * Decodes any Android-supported audio file (MP3, M4A, AAC, WAV, OGG, FLAC) completely
     * offline via MediaExtractor + MediaCodec into mono Float PCM capped at [maxDurationSec].
     */
    fun decodeAudioUri(
        context: Context,
        uri: Uri,
        maxDurationSec: Float = 120f
    ): Result<AudioTrackData> = runCatching {
        val title = resolveDisplayName(context, uri)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            require(audioTrackIndex >= 0 && inputFormat != null) { "No audio track found in selected file." }
            extractor.selectTrack(audioTrackIndex)

            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            var channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1

            val maxSamples = (sampleRate * maxDurationSec).toInt().coerceAtLeast(sampleRate * 5)
            // Use FloatChunk list to avoid massive array reallocations
            val chunks = ArrayList<FloatArray>(32)
            var totalOut = 0

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var stallCount = 0

            while (!outputDone && totalOut < maxSamples && stallCount < 250) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: continue
                        val read = extractor.readSampleData(inBuf, 0)
                        if (read < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                    }
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> stallCount++
                    outIdx >= 0 -> {
                        stallCount = 0
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            outBuf.order(ByteOrder.LITTLE_ENDIAN)
                            val shortBuf = outBuf.asShortBuffer()
                            val shortCount = shortBuf.remaining()
                            val frameCount = shortCount / channels
                            val take = min(frameCount, maxSamples - totalOut)
                            if (take > 0) {
                                val mono = FloatArray(take)
                                for (f in 0 until take) {
                                    var sum = 0f
                                    for (ch in 0 until channels) {
                                        sum += shortBuf.get(f * channels + ch) / 32768f
                                    }
                                    mono[f] = (sum / channels).coerceIn(-1f, 1f)
                                }
                                chunks.add(mono)
                                totalOut += take
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            require(totalOut > sampleRate / 4) { "Decoded audio was too short or unreadable." }
            val merged = FloatArray(totalOut)
            var cursor = 0
            for (c in chunks) {
                System.arraycopy(c, 0, merged, cursor, c.size)
                cursor += c.size
            }
            AudioTrackData(title = title, sampleRate = sampleRate, samples = merged)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Synthesizes a 42-second studio demo track with a soft intro (0–10s), loud energetic
     * drop/chorus (12–34s) so Auto Best 30s highlights the peak, and gentle fade outro.
     */
    fun createDemoTrack(sampleRate: Int = 22050): AudioTrackData {
        val durationSec = 42f
        val total = (sampleRate * durationSec).toInt()
        val out = FloatArray(total)
        val chordRoots = floatArrayOf(220f, 174.61f, 196f, 164.81f) // Am - F - G - Em
        val bpm = 116.0
        val beatSec = 60.0 / bpm

        for (i in 0 until total) {
            val t = i.toDouble() / sampleRate
            val sectionGain = when {
                t < 10.0 -> 0.25 + 0.15 * (t / 10.0)
                t < 35.0 -> 0.92
                else -> (0.92 * (1.0 - (t - 35.0) / 7.0)).coerceAtLeast(0.08)
            }

            val barIdx = ((t / (beatSec * 4)).toInt()) % chordRoots.size
            val root = chordRoots[barIdx].toDouble()
            // Warm chord pad (root + minor/major 3rd feel + fifth)
            val pad = (sin(2.0 * PI * root * t) * 0.42 +
                sin(2.0 * PI * (root * 1.5) * t) * 0.26 +
                sin(2.0 * PI * (root * 2.0) * t) * 0.18) * 0.35

            // Arpeggio synth melody active during the drop
            val step = (t / (beatSec * 0.5)).toInt()
            val arpMult = when (step % 4) { 0 -> 2.0; 1 -> 2.4; 2 -> 3.0; else -> 2.5 }
            val stepPos = (t % (beatSec * 0.5)) / (beatSec * 0.5)
            val arpEnv = (1.0 - stepPos).pow(2.5)
            val arp = if (t >= 10.0 && t <= 36.0) sin(2.0 * PI * (root * arpMult) * t) * arpEnv * 0.26 else 0.0

            // Punchy kick on every beat during drop
            val beatPos = t % beatSec
            val kick = if (t >= 11.0 && t <= 35.0 && beatPos < 0.22) {
                val freq = 52.0 + 115.0 * kotlin.math.exp(-beatPos * 22.0)
                sin(2.0 * PI * freq * beatPos) * kotlin.math.exp(-beatPos * 12.0) * 0.52
            } else 0.0

            // Crisp off-beat shimmer pluck
            val hat = if (t >= 12.0 && t <= 34.0 && abs(beatPos - beatSec * 0.5) < 0.03) {
                sin(2.0 * PI * 4800.0 * t) * kotlin.math.exp(-abs(beatPos - beatSec * 0.5) * 90.0) * 0.08
            } else 0.0

            out[i] = ((pad + arp + kick + hat) * sectionGain).toFloat().coerceIn(-0.98f, 0.98f)
        }
        return AudioTrackData(title = "Caliber Demo Drop", sampleRate = sampleRate, samples = out)
    }

    /**
     * O(N) sliding-window RMS peak-energy scanner: finds the loudest continuous
     * [windowSec] chorus/drop window for Auto Best Ringtone cutting.
     */
    fun findBestWindow(samples: FloatArray, sampleRate: Int, windowSec: Float = 30f): Pair<Float, Float> {
        if (samples.isEmpty() || sampleRate <= 0) return 0f to 0f
        val totalSec = samples.size.toFloat() / sampleRate
        if (totalSec <= windowSec) return 0f to totalSec

        val winLen = (windowSec * sampleRate).toInt().coerceAtMost(samples.size)
        val hop = max(1, sampleRate / 10) // 100ms precision
        var currentEnergy = 0.0
        for (i in 0 until winLen) {
            val s = samples[i].toDouble()
            currentEnergy += s * s
        }
        var bestEnergy = currentEnergy
        var bestStart = 0

        var start = hop
        while (start + winLen <= samples.size) {
            var removeE = 0.0
            for (i in (start - hop) until start) {
                val s = samples[i].toDouble()
                removeE += s * s
            }
            var addE = 0.0
            for (i in (start + winLen - hop) until (start + winLen)) {
                val s = samples[i].toDouble()
                addE += s * s
            }
            currentEnergy = (currentEnergy - removeE + addE).coerceAtLeast(0.0)
            if (currentEnergy > bestEnergy) {
                bestEnergy = currentEnergy
                bestStart = start
            }
            start += hop
        }

        val startSec = bestStart.toFloat() / sampleRate
        return startSec to (startSec + windowSec).coerceAtMost(totalSec)
    }

    /**
     * Generates normalized waveform bar peaks (0..1) for crisp UI visualization.
     */
    fun computeWaveformPeaks(samples: FloatArray, barCount: Int = 96): FloatArray {
        if (samples.isEmpty() || barCount <= 0) return FloatArray(max(1, barCount))
        val out = FloatArray(barCount)
        val block = max(1, samples.size / barCount)
        var maxPeak = 0.001f
        for (b in 0 until barCount) {
            val i0 = b * block
            val i1 = min(samples.size, i0 + block)
            var peak = 0f
            val step = max(1, (i1 - i0) / 120)
            var i = i0
            while (i < i1) {
                val v = abs(samples[i])
                if (v > peak) peak = v
                i += step
            }
            out[b] = peak
            if (peak > maxPeak) maxPeak = peak
        }
        for (b in 0 until barCount) out[b] = (out[b] / maxPeak).coerceIn(0.06f, 1f)
        return out
    }

    /**
     * Full native Kotlin DSP pipeline: trim, reverse, speed/pitch shift, biquad Bass/Treble EQ,
     * Lo-Fi low-pass, warm drive, delay echo, lush stereo Schroeder reverb, 8D pan, fades & normalize.
     */
    fun processAudio(track: AudioTrackData, params: AudioEditParams): ProcessedStereoAudio {
        val sr = track.sampleRate.coerceAtLeast(8000)
        val totalLen = track.samples.size
        val startIdx = (params.startSec * sr).toInt().coerceIn(0, max(0, totalLen - 1))
        val endIdx = (params.endSec * sr).toInt().coerceIn(startIdx + min(sr / 2, totalLen - startIdx), totalLen)
        val trimmedLen = (endIdx - startIdx).coerceAtLeast(1)

        // 1. Extract & optional reverse
        val monoTrim = FloatArray(trimmedLen) { idx ->
            val srcIdx = if (params.reverse) endIdx - 1 - idx else startIdx + idx
            track.samples[srcIdx.coerceIn(0, totalLen - 1)]
        }

        // 2. Speed / Pitch shift via linear interpolation
        val speed = params.speed.coerceIn(0.50f, 1.80f)
        val resampledLen = max(1, (trimmedLen / speed).roundToInt())
        val sig = if (abs(speed - 1f) < 0.005f) {
            monoTrim
        } else {
            FloatArray(resampledLen) { i ->
                val pos = i * speed
                val i0 = pos.toInt().coerceIn(0, monoTrim.size - 1)
                val i1 = min(i0 + 1, monoTrim.size - 1)
                val frac = pos - i0
                monoTrim[i0] * (1f - frac) + monoTrim[i1] * frac
            }
        }

        // 3. Biquad EQ (Low Shelf 95Hz, High Shelf 4200Hz, optional Low-Pass)
        if (abs(params.bassDb) > 0.2f) applyLowShelf(sig, sr, 95.0, params.bassDb.toDouble())
        if (abs(params.trebleDb) > 0.2f) applyHighShelf(sig, sr, 4200.0, params.trebleDb.toDouble())
        if (params.lowPassHz > 400f) applyLowPass(sig, sr, params.lowPassHz.toDouble())

        // 4. Warm soft-clip drive / compression
        if (params.drive > 0.02f) {
            val gain = 1f + params.drive * 4.5f
            val norm = tanh(gain.toDouble()).toFloat().coerceAtLeast(0.1f)
            for (i in sig.indices) {
                sig[i] = tanh((sig[i] * gain).toDouble()).toFloat() / norm
            }
        }

        // 5. Optional feedback delay echo (~260ms)
        if (params.delayWet > 0.02f) {
            val dSamples = (sr * 0.26f).toInt().coerceAtLeast(1)
            val feedback = 0.34f
            val wet = params.delayWet.coerceIn(0f, 0.7f)
            val dry = 1f - wet * 0.3f
            val copy = sig.copyOf()
            val buf = FloatArray(dSamples)
            var idx = 0
            for (i in sig.indices) {
                val delayed = buf[idx]
                buf[idx] = copy[i] + delayed * feedback
                sig[i] = copy[i] * dry + delayed * wet
                idx++; if (idx >= dSamples) idx = 0
            }
        }

        // 6. Stereo wide Schroeder comb reverb + optional 8D spatial panning
        val left = FloatArray(sig.size)
        val right = FloatArray(sig.size)
        val revWet = params.reverbWet.coerceIn(0f, 0.85f)
        if (revWet > 0.02f) {
            val combL = applyCombReverb(sig, sr, intArrayOf(1116, 1356, 1617))
            val combR = applyCombReverb(sig, sr, intArrayOf(1139, 1379, 1640))
            val dry = 1f - revWet * 0.38f
            for (i in sig.indices) {
                left[i] = sig[i] * dry + combL[i] * revWet
                right[i] = sig[i] * dry + combR[i] * revWet
            }
        } else {
            System.arraycopy(sig, 0, left, 0, sig.size)
            System.arraycopy(sig, 0, right, 0, sig.size)
        }

        if (params.spatial8D) {
            val periodSec = 7.0
            for (i in left.indices) {
                val angle = (2.0 * PI * i / (sr * periodSec))
                val pan = ((cos(angle) + 1.0) * 0.5).toFloat() // 0..1
                val lGain = (0.35f + 0.65f * sqrt(1f - pan))
                val rGain = (0.35f + 0.65f * sqrt(pan))
                left[i] *= lGain
                right[i] *= rGain
            }
        }

        // 7. Smooth cosine Fade In / Fade Out
        val fadeInN = (params.fadeInSec * sr).toInt().coerceIn(0, left.size / 2)
        for (i in 0 until fadeInN) {
            val g = (0.5f * (1f - cos(PI * i / fadeInN).toFloat()))
            left[i] *= g
            right[i] *= g
        }
        val fadeOutN = (params.fadeOutSec * sr).toInt().coerceIn(0, left.size / 2)
        for (i in 0 until fadeOutN) {
            val g = (0.5f * (1f - cos(PI * i / fadeOutN).toFloat()))
            val idx = left.size - 1 - i
            left[idx] *= g
            right[idx] *= g
        }

        // 8. Peak normalize to -0.8 dBFS (or safe limiter clamp)
        var peak = 0.001f
        for (i in left.indices) {
            val al = abs(left[i]); val ar = abs(right[i])
            if (al > peak) peak = al
            if (ar > peak) peak = ar
        }
        val targetGain = if (params.normalize) (0.91f / peak).coerceAtMost(4.0f) else min(1f, 0.96f / peak)
        for (i in left.indices) {
            left[i] = (left[i] * targetGain).coerceIn(-0.98f, 0.98f)
            right[i] = (right[i] * targetGain).coerceIn(-0.98f, 0.98f)
        }

        return ProcessedStereoAudio(left, right, sr)
    }

    private fun applyCombReverb(input: FloatArray, sr: Int, baseDelays44k: IntArray): FloatArray {
        val scale = sr / 44100.0
        val out = FloatArray(input.size)
        val feedback = 0.72f
        val damp = 0.28f
        for (base in baseDelays44k) {
            val dLen = (base * scale).toInt().coerceAtLeast(32)
            val buf = FloatArray(dLen)
            var idx = 0
            var filterStore = 0f
            for (i in input.indices) {
                val y = buf[idx]
                filterStore = y * (1f - damp) + filterStore * damp
                buf[idx] = input[i] + filterStore * feedback
                out[i] += y
                idx++; if (idx >= dLen) idx = 0
            }
        }
        val norm = 1f / baseDelays44k.size
        for (i in out.indices) out[i] *= norm
        return out
    }

    private fun applyLowShelf(buf: FloatArray, sr: Int, freqHz: Double, gainDb: Double) {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz.coerceIn(30.0, sr * 0.4) / sr
        val alpha = sin(w0) / 2.0 * sqrt(2.0)
        val cosW0 = cos(w0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val b0 = a * ((a + 1) - (a - 1) * cosW0 + twoSqrtAAlpha)
        val b1 = 2 * a * ((a - 1) - (a + 1) * cosW0)
        val b2 = a * ((a + 1) - (a - 1) * cosW0 - twoSqrtAAlpha)
        val a0 = (a + 1) + (a - 1) * cosW0 + twoSqrtAAlpha
        val a1 = -2 * ((a - 1) + (a + 1) * cosW0)
        val a2 = (a + 1) + (a - 1) * cosW0 - twoSqrtAAlpha
        runBiquad(buf, b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    private fun applyHighShelf(buf: FloatArray, sr: Int, freqHz: Double, gainDb: Double) {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz.coerceIn(500.0, sr * 0.45) / sr
        val alpha = sin(w0) / 2.0 * sqrt(2.0)
        val cosW0 = cos(w0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val b0 = a * ((a + 1) + (a - 1) * cosW0 + twoSqrtAAlpha)
        val b1 = -2 * a * ((a - 1) + (a + 1) * cosW0)
        val b2 = a * ((a + 1) + (a - 1) * cosW0 - twoSqrtAAlpha)
        val a0 = (a + 1) - (a - 1) * cosW0 + twoSqrtAAlpha
        val a1 = 2 * ((a - 1) - (a + 1) * cosW0)
        val a2 = (a + 1) - (a - 1) * cosW0 - twoSqrtAAlpha
        runBiquad(buf, b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    private fun applyLowPass(buf: FloatArray, sr: Int, freqHz: Double) {
        val w0 = 2.0 * PI * freqHz.coerceIn(300.0, sr * 0.45) / sr
        val alpha = sin(w0) / (2.0 * 0.707)
        val cosW0 = cos(w0)
        val b0 = (1 - cosW0) / 2.0
        val b1 = 1 - cosW0
        val b2 = (1 - cosW0) / 2.0
        val a0 = 1 + alpha
        val a1 = -2 * cosW0
        val a2 = 1 - alpha
        runBiquad(buf, b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    private fun runBiquad(buf: FloatArray, b0: Double, b1: Double, b2: Double, a1: Double, a2: Double) {
        var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0
        for (i in buf.indices) {
            val x0 = buf[i].toDouble()
            val y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x0; y2 = y1; y1 = y0
            buf[i] = y0.toFloat()
        }
    }

    /**
     * Encodes processed stereo float audio into a standard 16-bit PCM RIFF/WAVE ByteArray.
     */
    fun encodeStereoWavBytes(left: FloatArray, right: FloatArray, sampleRate: Int): ByteArray {
        val numFrames = min(left.size, right.size)
        val channels = 2
        val byteRate = sampleRate * channels * 2
        val dataSize = numFrames * channels * 2
        val out = ByteArrayOutputStream(44 + dataSize)

        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }
        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        writeAscii("RIFF")
        writeIntLE(36 + dataSize)
        writeAscii("WAVE")
        writeAscii("fmt ")
        writeIntLE(16)
        writeShortLE(1) // PCM
        writeShortLE(channels)
        writeIntLE(sampleRate)
        writeIntLE(byteRate)
        writeShortLE(channels * 2)
        writeShortLE(16)
        writeAscii("data")
        writeIntLE(dataSize)

        for (i in 0 until numFrames) {
            val ls = (left[i].coerceIn(-1f, 1f) * 32767f).toInt()
            val rs = (right[i].coerceIn(-1f, 1f) * 32767f).toInt()
            writeShortLE(ls)
            writeShortLE(rs)
        }
        return out.toByteArray()
    }

    /**
     * Saves WAV audio directly to Ringtones/CaliberStudio (with IS_RINGTONE=1) or Music/CaliberStudio
     * via zero-permission MediaStore — immediately visible in Android's Phone Ringtone settings!
     */
    fun saveWavToMediaStore(
        context: Context,
        wavBytes: ByteArray,
        displayPrefix: String,
        asRingtone: Boolean
    ): Result<String> = runCatching {
        val safePrefix = displayPrefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "caliber_audio" }
        val fileName = "${safePrefix}_${System.currentTimeMillis()}.wav"
        val dir = if (asRingtone) Environment.DIRECTORY_RINGTONES else Environment.DIRECTORY_MUSIC
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.TITLE, safePrefix.replace('_', ' '))
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                put(MediaStore.Audio.Media.IS_RINGTONE, if (asRingtone) 1 else 0)
                put(MediaStore.Audio.Media.IS_MUSIC, if (asRingtone) 0 else 1)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "$dir/CaliberStudio")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            val uri = resolver.insert(collection, values) ?: error("Unable to create audio entry.")
            resolver.openOutputStream(uri)?.use { it.write(wavBytes) } ?: error("Unable to write audio file.")
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            val outDir = File(context.getExternalFilesDir(dir), "CaliberStudio").apply { mkdirs() }
            FileOutputStream(File(outDir, fileName)).use { it.write(wavBytes) }
        }
        fileName
    }

    fun shareWavAudio(context: Context, wavBytes: ByteArray, filePrefix: String): Result<Unit> = runCatching {
        val dir = File(context.cacheDir, "shared_audio").apply { mkdirs() }
        dir.listFiles()?.forEach { f ->
            if (System.currentTimeMillis() - f.lastModified() > 3_600_000L) f.delete()
        }
        val safe = filePrefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28).ifBlank { "caliber_mix" }
        val file = File(dir, "${safe}_${System.currentTimeMillis()}.wav")
        FileOutputStream(file).use { it.write(wavBytes) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Audio Mix"))
    }

    fun buildPlaybackTrack(processed: ProcessedStereoAudio): AudioTrack {
        val numFrames = processed.left.size
        val interleaved = ShortArray(numFrames * 2)
        for (i in 0 until numFrames) {
            interleaved[i * 2] = (processed.left[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            interleaved[i * 2 + 1] = (processed.right[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
        }
        val bytes = interleaved.size * 2
        val minBuf = AudioTrack.getMinBufferSize(
            processed.sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(processed.sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(max(bytes, minBuf))
            .build()
        track.write(interleaved, 0, interleaved.size)
        return track
    }

    fun formatSec(sec: Float): String {
        val s = sec.coerceAtLeast(0f).toInt()
        return "%d:%02d".format(s / 60, s % 60)
    }
}
