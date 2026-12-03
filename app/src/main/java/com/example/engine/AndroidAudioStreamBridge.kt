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

    private var streamJob: Job? = null
    private var currentWavFile: File? = null

    fun setMuted(muted: Boolean) {
        _isMuted.value = muted
    }

    fun toggleMute(): Boolean {
        val next = !_isMuted.value
        _isMuted.value = next
        return next
    }

    fun startStreaming(wavFile: File, onLog: ((String) -> Unit)? = null) {
        stopStreaming()
        currentWavFile = wavFile

        streamJob = scope.launch(Dispatchers.IO) {
            var audioTrack: AudioTrack? = null
            var raf: RandomAccessFile? = null
            try {
                val minBufBytes = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)
                val trackBufBytes = (minBufBytes * 2).coerceAtLeast(8192)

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
                    builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                }

                audioTrack = builder.build()
                audioTrack.setVolume(1.0f)
                audioTrack.play()
                _isStreaming.value = true
                onLog?.invoke("[AUDIO] Live 44.1kHz Stereo Android AudioTrack active (waiting for guest sound driver stream)")

                // Wait for QEMU to create and initialize the 44-byte RIFF WAV header.
                // Never timeout here: Windows 7/10/11 can take 30-90s to boot to the desktop
                // before hdaudio.sys / AC97 opens the QEMU hardware voice.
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

                val chunkBuf = ByteArray(4096)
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

                    // Reopen RandomAccessFile if QEMU recreated or truncated the WAV file on codec reset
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
                        // Auto-catchup if audio drifted behind live video
                        if (available > MAX_DRIFT_BYTES) {
                            readOffset = alignFrameOffset(fileLen - 4096L)
                            activeRaf.seek(readOffset)
                        }
                        val toRead = minOf(chunkBuf.size.toLong(), fileLen - readOffset).toInt()
                        val alignedToRead = toRead - (toRead % BYTES_PER_FRAME)
                        if (alignedToRead > 0) {
                            val read = activeRaf.read(chunkBuf, 0, alignedToRead)
                            if (read > 0) {
                                readOffset += read
                                val alignedWrite = read - (read % BYTES_PER_FRAME)
                                if (!_isMuted.value && alignedWrite > 0) {
                                    if (audioTrack.playState != AudioTrack.PLAYSTATE_PLAYING) {
                                        audioTrack.play()
                                    }
                                    audioTrack.write(chunkBuf, 0, alignedWrite, AudioTrack.WRITE_BLOCKING)
                                }
                            }
                        }
                    } else {
                        delay(6L)
                    }
                }
            } catch (e: Exception) {
                if (isActive) {
                    onLog?.invoke("[AUDIO] Stream ended: ${e.message ?: e.javaClass.simpleName}")
                }
            } finally {
                _isStreaming.value = false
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
        streamJob?.cancel()
        streamJob = null
        _isStreaming.value = false
        currentWavFile?.let { f ->
            try {
                if (f.exists()) f.delete()
            } catch (_: Exception) {
            }
        }
        currentWavFile = null
    }

    private fun alignFrameOffset(offset: Long): Long {
        val clamped = offset.coerceAtLeast(WAV_HEADER_BYTES)
        val delta = clamped - WAV_HEADER_BYTES
        return WAV_HEADER_BYTES + (delta - (delta % BYTES_PER_FRAME))
    }
}
