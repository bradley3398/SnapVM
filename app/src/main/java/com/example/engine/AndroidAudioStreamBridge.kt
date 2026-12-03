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
 * (`-audiodev wav,id=snd0,path=<file>,frequency=44100,channels=2`).
 *
 * Continuously tails the live 44.1 kHz 16-bit stereo PCM audio stream written by QEMU
 * (Windows 11, Ubuntu, YouTube browser playback, games) and streams it straight to
 * Android's native audio output (phone speakers, wired headphones, or Bluetooth) with
 * automatic drift-catchup so YouTube audio stays tightly synchronized with video.
 */
class AndroidAudioStreamBridge(private val scope: CoroutineScope) {

    companion object {
        const val SAMPLE_RATE_HZ = 44100
        const val CHANNELS = 2
        const val BYTES_PER_FRAME = CHANNELS * 2 // 16-bit stereo = 4 bytes/frame
        private const val WAV_HEADER_BYTES = 44L
        // Keep max audio lag under ~400 ms so YouTube stays in sync
        private const val MAX_DRIFT_BYTES = SAMPLE_RATE_HZ * BYTES_PER_FRAME / 2L // ~0.5 sec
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
                // Wait up to 20s for QEMU to create and initialize the 44-byte RIFF WAV header
                var waitTicks = 0
                while (isActive && (!wavFile.exists() || wavFile.length() < WAV_HEADER_BYTES)) {
                    delay(100L)
                    waitTicks++
                    if (waitTicks > 200) return@launch
                }
                if (!isActive) return@launch

                val minBufBytes = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)
                val trackBufBytes = (minBufBytes * 2).coerceAtLeast(8192)

                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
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
                audioTrack.play()
                _isStreaming.value = true
                onLog?.invoke("[AUDIO] Live 44.1kHz Stereo Android AudioTrack active (low-latency YouTube/media output)")

                raf = RandomAccessFile(wavFile, "r")
                var readOffset = WAV_HEADER_BYTES
                // Jump near tail if file already had pre-roll bytes
                val initialLen = raf.length()
                if (initialLen > WAV_HEADER_BYTES + 16384L) {
                    readOffset = alignFrameOffset(initialLen - 8192L)
                }
                raf.seek(readOffset)

                val chunkBuf = ByteArray(8192)
                while (isActive) {
                    val fileLen = raf.length()
                    if (fileLen < readOffset) {
                        // File was truncated/recreated
                        readOffset = WAV_HEADER_BYTES
                        raf.seek(readOffset)
                    }

                    val available = fileLen - readOffset
                    if (available >= BYTES_PER_FRAME) {
                        // Auto-catchup if audio drifted > 0.5s behind live video
                        if (available > MAX_DRIFT_BYTES) {
                            readOffset = alignFrameOffset(fileLen - 8192L)
                            raf.seek(readOffset)
                        }
                        val toRead = minOf(chunkBuf.size.toLong(), fileLen - readOffset).toInt()
                        val alignedToRead = toRead - (toRead % BYTES_PER_FRAME)
                        if (alignedToRead > 0) {
                            val read = raf.read(chunkBuf, 0, alignedToRead)
                            if (read > 0) {
                                readOffset += read
                                val alignedWrite = read - (read % BYTES_PER_FRAME)
                                if (!_isMuted.value && alignedWrite > 0) {
                                    audioTrack.write(chunkBuf, 0, alignedWrite, AudioTrack.WRITE_BLOCKING)
                                }
                            }
                        }
                    } else {
                        delay(8L)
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
