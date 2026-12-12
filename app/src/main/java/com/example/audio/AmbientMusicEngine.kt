package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.model.MusicPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AmbientMusicEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null

    @Volatile private var currentPreset: MusicPreset = MusicPreset.MYSTERY
    @Volatile private var currentBpm: Int = 76
    @Volatile private var padLevel: Float = 0.78f
    @Volatile private var pulseLevel: Float = 0.35f
    @Volatile private var arpLevel: Float = 0.42f
    @Volatile private var bassLevel: Float = 0.75f
    @Volatile private var masterGain: Float = 0.85f

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _waveformBars = MutableStateFlow(List(16) { 0.12f })
    val waveformBars: StateFlow<List<Float>> = _waveformBars.asStateFlow()

    fun updateParameters(
        preset: MusicPreset,
        bpm: Int,
        pad: Float,
        pulse: Float,
        arp: Float,
        bass: Float
    ) {
        currentPreset = preset
        currentBpm = bpm.coerceIn(40, 200)
        padLevel = pad.coerceIn(0f, 1f)
        pulseLevel = pulse.coerceIn(0f, 1f)
        arpLevel = arp.coerceIn(0f, 1f)
        bassLevel = bass.coerceIn(0f, 1f)
    }

    fun setMasterDucking(ducked: Boolean) {
        masterGain = if (ducked) 0.32f else 0.85f
    }

    fun togglePlay() {
        if (_isPlaying.value) stop() else start()
    }

    fun start() {
        if (_isPlaying.value) return
        _isPlaying.value = true
        playJob = scope.launch {
            val sampleRate = 22050
            val bufferFrames = 1024
            val minBufBytes = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(bufferFrames * 2)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            val pcm = ShortArray(bufferFrames)
            var sampleIndex = 0L

            try {
                track.play()
                while (isActive && _isPlaying.value) {
                    val preset = currentPreset
                    val bpm = currentBpm.toDouble()
                    val beatDurationSec = 60.0 / bpm
                    val scale = scaleForPreset(preset)
                    val bassRoots = bassForPreset(preset)

                    val pPad = padLevel
                    val pPulse = pulseLevel
                    val pArp = arpLevel
                    val pBass = bassLevel
                    val mGain = masterGain

                    val bars = FloatArray(16)
                    val samplesPerBar = bufferFrames / 16

                    for (i in 0 until bufferFrames) {
                        val t = sampleIndex.toDouble() / sampleRate.toDouble()
                        val beatPos = t / beatDurationSec
                        val barIndex = (beatPos.toInt() / 4) % 4
                        val beatFrac = beatPos - beatPos.toInt()

                        // 1. Warm detuned chord pad
                        val chordRoot = scale[barIndex % scale.size]
                        val chordThird = scale[(barIndex + 2) % scale.size]
                        val chordFifth = scale[(barIndex + 4) % scale.size]
                        val lfo = 0.65 + 0.35 * sin(2.0 * PI * 0.18 * t)
                        val padSig = (
                            sin(2.0 * PI * chordRoot * t) * 0.45 +
                                sin(2.0 * PI * (chordRoot * 1.004) * t) * 0.25 +
                                sin(2.0 * PI * chordThird * t) * 0.32 +
                                sin(2.0 * PI * chordFifth * t) * 0.28
                            ) * 0.32 * lfo * pPad

                        // 2. Deep sub-bass drone
                        val bassFreq = bassRoots[barIndex % bassRoots.size]
                        val bassSig = (
                            sin(2.0 * PI * bassFreq * t) * 0.75 +
                                sin(2.0 * PI * bassFreq * 2.0 * t) * 0.25
                            ) * 0.40 * pBass

                        // 3. Rhythmic cinematic heartbeat pulse (twice per beat)
                        val subBeat = (beatPos * 2.0) - (beatPos * 2.0).toInt()
                        val pulseEnv = kotlin.math.exp(-subBeat * 9.0)
                        val pulseSig = sin(2.0 * PI * (bassFreq * 1.5) * t) * pulseEnv * 0.42 * pPulse

                        // 4. Felt-piano / crystalline arpeggio
                        val arpStep = (beatPos * 2.0).toInt() % 8
                        val arpFreq = scale[(arpStep * 2 + barIndex) % scale.size] * 2.0
                        val arpEnv = kotlin.math.exp(-subBeat * 5.2)
                        val arpSig = (
                            sin(2.0 * PI * arpFreq * t) * 0.7 +
                                sin(2.0 * PI * arpFreq * 2.0 * t) * 0.15
                            ) * arpEnv * 0.30 * pArp

                        val mixed = ((padSig + bassSig + pulseSig + arpSig) * mGain)
                            .coerceIn(-0.95, 0.95)
                        pcm[i] = (mixed * 28000.0).toInt().toShort()

                        val barSlot = (i / samplesPerBar).coerceIn(0, 15)
                        bars[barSlot] = maxOf(bars[barSlot], abs(mixed).toFloat())
                        sampleIndex++
                    }

                    track.write(pcm, 0, bufferFrames)
                    _waveformBars.value = bars.map { (it * 1.4f).coerceIn(0.08f, 1.0f) }
                }
            } catch (_: Exception) {
                // Cleanly exit audio loop if AudioTrack stops
            } finally {
                try {
                    track.pause()
                    track.flush()
                    track.release()
                } catch (_: Exception) {
                }
                _waveformBars.value = List(16) { 0.10f }
            }
        }
    }

    fun stop() {
        _isPlaying.value = false
        playJob?.cancel()
        playJob = null
    }

    fun release() {
        stop()
        scope.cancel()
    }

    private fun scaleForPreset(preset: MusicPreset): DoubleArray = when (preset) {
        // D minor / Dorian
        MusicPreset.MYSTERY -> doubleArrayOf(146.83, 164.81, 174.61, 196.00, 220.00, 246.94, 261.63)
        // C Lydian
        MusicPreset.WONDER -> doubleArrayOf(130.81, 146.83, 164.81, 185.00, 196.00, 220.00, 246.94)
        // F# Phrygian
        MusicPreset.TENSION -> doubleArrayOf(185.00, 196.00, 220.00, 246.94, 277.18, 293.66, 329.63)
        // G Major
        MusicPreset.HOPE -> doubleArrayOf(196.00, 220.00, 246.94, 261.63, 293.66, 329.63, 369.99)
        // A Minor Epic
        MusicPreset.EPIC -> doubleArrayOf(110.00, 123.47, 130.81, 146.83, 164.81, 174.61, 196.00)
    }

    private fun bassForPreset(preset: MusicPreset): DoubleArray = when (preset) {
        MusicPreset.MYSTERY -> doubleArrayOf(73.42, 58.27, 87.31, 65.41)
        MusicPreset.WONDER -> doubleArrayOf(65.41, 73.42, 82.41, 98.00)
        MusicPreset.TENSION -> doubleArrayOf(92.50, 98.00, 82.41, 92.50)
        MusicPreset.HOPE -> doubleArrayOf(98.00, 73.42, 82.41, 65.41)
        MusicPreset.EPIC -> doubleArrayOf(55.00, 43.65, 65.41, 49.00)
    }
}
