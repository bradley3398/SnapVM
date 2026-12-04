package com.example.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile

/**
 * Real-time low-latency Android AudioTrack bridge for QEMU's native `wav` audiodev
 * (`-audiodev wav,id=snd0,path=<file>,out.fixed-settings=on,out.frequency=44100,out.channels=2,out.format=s16`).
 *
 * Continuously tails the live 44.1 kHz 16-bit stereo PCM audio stream written by QEMU
 * (Windows 7, Windows 11, Ubuntu, YouTube browser playback, games) for the entire lifetime
 * of the running VM (no startup timeout) and streams it straight to Android's native audio
 * output (phone speakers, wired headphones, or Bluetooth) with automatic drift-catchup and
 * automatic file reopen on guest reboot or HDA codec reset.
 */
class AndroidAudioStreamBridge(private val scope: CoroutineScope) {

    companion object {
        const val SAMPLE_RATE_HZ = 44100
        const val CHANNELS = 2
        const val BYTES_PER_FRAME = CHANNELS * 2 // 16-bit stereo = 4 bytes/frame
        private const val WAV_HEADER_BYTES = 44L
        // Keep max audio lag under ~350 ms so Windows 7 system sounds & YouTube stay in sync
        private const val MAX_DRIFT_BYTES = (SAMPLE_RATE_HZ * BYTES_PER_FRAME) / 3L
    }

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _volume = MutableStateFlow(1.0f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    private val _latencyMode = MutableStateFlow(AudioLatencyMode.LOW_LATENCY)
    val latencyMode: StateFlow<AudioLatencyMode> = _latencyMode.asStateFlow()

    private val _pttMicActive = MutableStateFlow(false)
    val pttMicActive: StateFlow<Boolean> = _pttMicActive.asStateFlow()

    private var streamJob: Job? = null
    private var currentWavFile: File? = null
    private var lastLogCallback: ((String) -> Unit)? = null
    @Volatile
    private var activeTrackRef: AudioTrack? = null

    fun setMuted(muted: Boolean) {
        _isMuted.value = muted
    }

    fun toggleMute(): Boolean {
        val next = !_isMuted.value
        _isMuted.value = next
        return next
    }

    fun setVolume(gain: Float) {
        val clamped = gain.coerceIn(0f, 1f)
        _volume.value = clamped
        try {
            activeTrackRef?.setVolume(clamped)
        } catch (_: Exception) {
        }
    }

    fun setPttMicActive(active: Boolean) {
        _pttMicActive.value = active
    }

    fun setLatencyMode(mode: AudioLatencyMode) {
        if (_latencyMode.value == mode) return
        _latencyMode.value = mode
        val wav = currentWavFile
        if (_isStreaming.value && wav != null) {
            startStreaming(wav, lastLogCallback)
        }
    }

    fun startStreaming(wavFile: File, onLog: ((String) -> Unit)? = null) {
        stopStreamingInternal(deleteWav = false)
        currentWavFile = wavFile
        lastLogCallback = onLog
        val selectedLatency = _latencyMode.value

        streamJob = scope.launch(Dispatchers.IO) {
            var audioTrack: AudioTrack? = null
            var raf: RandomAccessFile? = null
            try {
                val minBufBytes = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)
                val isSmooth = selectedLatency == AudioLatencyMode.SMOOTH_ANTI_CRACKLE
                val trackBufBytes = if (isSmooth) {
                    (minBufBytes * 6).coerceAtLeast(32768)
                } else {
                    (minBufBytes * 2).coerceAtLeast(8192)
                }
                val maxDriftBytes = if (isSmooth) {
                    (SAMPLE_RATE_HZ * BYTES_PER_FRAME).toLong()
                } else {
                    MAX_DRIFT_BYTES
                }

                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()

                val format = AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE_HZ)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()

                val builder = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(trackBufBytes)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    builder.setPerformanceMode(
                        if (isSmooth) AudioTrack.PERFORMANCE_MODE_NONE else AudioTrack.PERFORMANCE_MODE_LOW_LATENCY
                    )
                }

                audioTrack = builder.build()
                activeTrackRef = audioTrack
                audioTrack.setVolume(_volume.value)
                audioTrack.play()
                _isStreaming.value = true
                onLog?.invoke("[AUDIO] Live 44.1kHz Stereo Android AudioTrack active (${selectedLatency.label}, buf=${trackBufBytes / 1024}KB)")

                // Wait for QEMU to create and initialize the 44-byte RIFF WAV header.
                while (isActive && (!wavFile.exists() || wavFile.length() < WAV_HEADER_BYTES)) {
                    delay(80L)
                }
                if (!isActive) return@launch

                raf = RandomAccessFile(wavFile, "r")
                var readOffset = WAV_HEADER_BYTES
                val initialLen = raf.length()
                if (initialLen > WAV_HEADER_BYTES + 16384L) {
                    readOffset = alignFrameOffset(initialLen - 8192L)
                }
                raf.seek(readOffset)
                onLog?.invoke("[AUDIO] Connected to guest PCM output stream (${wavFile.name})")

                val chunkBuf = ByteArray(if (isSmooth) 8192 else 4096)
                while (isActive) {
                    if (!wavFile.exists()) {
                        delay(80L)
                        continue
                    }
                    val diskLen = wavFile.length()
                    var fileLen = try {
                        raf?.length() ?: 0L
                    } catch (_: Exception) {
                        0L
                    }

                    if (raf == null || diskLen < readOffset || fileLen < readOffset) {
                        try {
                            raf?.close()
                        } catch (_: Exception) {
                        }
                        if (diskLen >= WAV_HEADER_BYTES) {
                            raf = RandomAccessFile(wavFile, "r")
                            fileLen = raf.length()
                            readOffset = WAV_HEADER_BYTES
                            raf.seek(readOffset)
                        } else {
                            delay(50L)
                            continue
                        }
                    }

                    val activeRaf = raf
                    val available = fileLen - readOffset
                    if (available >= BYTES_PER_FRAME) {
                        if (available > maxDriftBytes) {
                            val anchorTail = if (isSmooth) 16384L else 4096L
                            readOffset = alignFrameOffset(fileLen - anchorTail)
                            activeRaf.seek(readOffset)
                        }
                        val toRead = minOf(chunkBuf.size.toLong(), fileLen - readOffset).toInt()
                        val alignedToRead = toRead - (toRead % BYTES_PER_FRAME)
                        if (alignedToRead > 0) {
                            val read = activeRaf.read(chunkBuf, 0, alignedToRead)
                            if (read > 0) {
                                readOffset += read
                                val alignedWrite = read - (read % BYTES_PER_FRAME)
                                if (!_isMuted.value && _volume.value > 0.01f && alignedWrite > 0) {
                                    if (audioTrack.playState != AudioTrack.PLAYSTATE_PLAYING) {
                                        audioTrack.play()
                                    }
                                    audioTrack.write(chunkBuf, 0, alignedWrite, AudioTrack.WRITE_BLOCKING)
                                }
                            }
                        }
                    } else {
                        delay(if (isSmooth) 12L else 6L)
                    }
                }
            } catch (e: Exception) {
                if (isActive) {
                    onLog?.invoke("[AUDIO] Stream ended: ${e.message ?: e.javaClass.simpleName}")
                }
            } finally {
                _isStreaming.value = false
                if (activeTrackRef === audioTrack) activeTrackRef = null
                try {
                    raf?.close()
                } catch (_: Exception) {
                }
                try {
                    audioTrack?.pause()
                    audioTrack?.flush()
                    audioTrack?.stop()
                    audioTrack?.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun stopStreaming() {
        stopStreamingInternal(deleteWav = true)
    }

    private fun stopStreamingInternal(deleteWav: Boolean) {
        streamJob?.cancel()
        streamJob = null
        activeTrackRef = null
        _isStreaming.value = false
        if (deleteWav) {
            currentWavFile?.let { f ->
                try {
                    if (f.exists()) f.delete()
                } catch (_: Exception) {
                }
            }
            currentWavFile = null
        }
    }

    private fun alignFrameOffset(offset: Long): Long {
        val clamped = offset.coerceAtLeast(WAV_HEADER_BYTES)
        val delta = clamped - WAV_HEADER_BYTES
        return WAV_HEADER_BYTES + (delta - (delta % BYTES_PER_FRAME))
    }
}
