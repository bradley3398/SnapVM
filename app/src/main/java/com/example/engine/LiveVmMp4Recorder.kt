package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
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
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class VmRecordingResult(
    val success: Boolean,
    val displayPath: String,
    val durationSec: Long,
    val message: String
)

/**
 * Records live VNC guest frames into H.264 `.mp4` video and saves to `/Movies/SnapVM/`
 * via Android's zero-permission `MediaStore.Video` API.
 */
class LiveVmMp4Recorder(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _elapsedSeconds = MutableStateFlow(0L)
    val elapsedSeconds: StateFlow<Long> = _elapsedSeconds.asStateFlow()

    @Volatile
    private var latestBitmap: Bitmap? = null

    private var encoderJob: Job? = null
    private var timerJob: Job? = null
    private var startTimeMs: Long = 0L

    fun onFrameAvailable(bitmap: Bitmap) {
        if (_isRecording.value) {
            latestBitmap = bitmap
        }
    }

    fun startRecording(
        vmName: String,
        initialBitmap: Bitmap?,
        onCompleted: (VmRecordingResult) -> Unit
    ) {
        if (_isRecording.value) return
        val seed = initialBitmap ?: latestBitmap
        if (seed == null || seed.width < 16 || seed.height < 16) {
            onCompleted(VmRecordingResult(false, "", 0L, "No active framebuffer image to record yet."))
            return
        }
        latestBitmap = seed

        val encWidth = (seed.width.coerceAtMost(1280) / 16) * 16
        val encHeight = (seed.height.coerceAtMost(720) / 16) * 16
        if (encWidth < 64 || encHeight < 64) {
            onCompleted(VmRecordingResult(false, "", 0L, "Guest resolution too small to record."))
            return
        }

        val cleanName = vmName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(24).ifBlank { "SnapVM" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${cleanName}_$stamp.mp4"
        val recDir = File(context.filesDir, "recordings").apply { mkdirs() }
        val outFile = File(recDir, fileName)

        startTimeMs = System.currentTimeMillis()
        _elapsedSeconds.value = 0L
        _isRecording.value = true

        timerJob?.cancel()
        timerJob = scope.launch(Dispatchers.Default) {
            while (_isRecording.value && isActive) {
                _elapsedSeconds.value = (System.currentTimeMillis() - startTimeMs) / 1000L
                delay(500L)
            }
        }

        encoderJob?.cancel()
        encoderJob = scope.launch(Dispatchers.IO) {
            val result = encodeLoopToMp4(outFile, fileName, encWidth, encHeight)
            _isRecording.value = false
            timerJob?.cancel()
            onCompleted(result)
        }
    }

    fun stopRecording() {
        _isRecording.value = false
    }

    private fun encodeLoopToMp4(
        outFile: File,
        fileName: String,
        width: Int,
        height: Int
    ): VmRecordingResult {
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1
        var argbBuf: IntArray? = null
        var nv12Buf: ByteArray? = null

        return try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 15)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()
            var frameIndex = 0L
            val frameDurationUs = 1_000_000L / 15L

            while (_isRecording.value) {
                val frameStart = System.currentTimeMillis()
                val bmp = latestBitmap
                if (bmp != null && !bmp.isRecycled) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf: ByteBuffer? = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val scaled = if (bmp.width == width && bmp.height == height) {
                                bmp
                            } else {
                                Bitmap.createScaledBitmap(bmp, width, height, true)
                            }
                            if (argbBuf == null || argbBuf!!.size != width * height) {
                                argbBuf = IntArray(width * height)
                                nv12Buf = ByteArray(width * height * 3 / 2)
                            }
                            scaled.getPixels(argbBuf!!, 0, width, 0, 0, width, height)
                            if (scaled !== bmp) scaled.recycle()
                            convertArgbToYuv420SemiPlanar(argbBuf!!, nv12Buf!!, width, height)
                            inBuf.clear()
                            val putLen = minOf(inBuf.capacity(), nv12Buf!!.size)
                            inBuf.put(nv12Buf!!, 0, putLen)
                            codec.queueInputBuffer(inIdx, 0, putLen, frameIndex * frameDurationUs, 0)
                            frameIndex++
                        }
                    }
                }

                drainEncoder(
                    codec = codec,
                    muxer = muxer,
                    bufferInfo = bufferInfo,
                    endOfStream = false,
                    initialMuxerStarted = muxerStarted,
                    initialTrackIndex = trackIndex
                ) { started, track ->
                    muxerStarted = started
                    trackIndex = track
                }

                val elapsed = System.currentTimeMillis() - frameStart
                val sleepMs = (66L - elapsed).coerceAtLeast(10L)
                Thread.sleep(sleepMs)
            }

            // Signal End Of Stream
            val eosIdx = codec.dequeueInputBuffer(25_000L)
            if (eosIdx >= 0) {
                codec.queueInputBuffer(eosIdx, 0, 0, frameIndex * frameDurationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
            drainEncoder(
                codec = codec,
                muxer = muxer,
                bufferInfo = bufferInfo,
                endOfStream = true,
                initialMuxerStarted = muxerStarted,
                initialTrackIndex = trackIndex
            ) { started, track ->
                muxerStarted = started
                trackIndex = track
            }

            val durSec = ((System.currentTimeMillis() - startTimeMs) / 1000L).coerceAtLeast(1L)
            try {
                if (muxerStarted) muxer.stop()
                muxer.release()
            } catch (_: Exception) {
            }
            muxer = null

            val savedPath = publishVideoToMovies(outFile, fileName)
            VmRecordingResult(
                success = true,
                displayPath = savedPath,
                durationSec = durSec,
                message = "Saved ${durSec}s recording to $savedPath"
            )
        } catch (e: Exception) {
            VmRecordingResult(
                success = false,
                displayPath = "",
                durationSec = 0L,
                message = "Recording failed: ${e.message ?: e.javaClass.simpleName}"
            )
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }

    private fun drainEncoder(
        codec: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        initialMuxerStarted: Boolean,
        initialTrackIndex: Int,
        onState: (Boolean, Int) -> Unit
    ) {
        var muxerStarted = initialMuxerStarted
        var trackIndex = initialTrackIndex
        for (attempt in 0 until (if (endOfStream) 30 else 6)) {
            val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5_000L)
            when {
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val newFormat = codec.outputFormat
                    trackIndex = muxer.addTrack(newFormat)
                    muxer.start()
                    muxerStarted = true
                    onState(true, trackIndex)
                }
                outIdx >= 0 -> {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        if (muxerStarted && trackIndex >= 0) {
                            muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
    }

    private fun publishVideoToMovies(localMp4: File, fileName: String): String {
        if (!localMp4.exists() || localMp4.length() == 0L) return localMp4.absolutePath
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/SnapVM")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(localMp4).use { it.copyTo(out, 65536) }
                    }
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    localMp4.delete()
                    return "Movies/SnapVM/$fileName"
                }
            } catch (_: Exception) {
            }
        }
        return localMp4.absolutePath
    }

    private fun convertArgbToYuv420SemiPlanar(argb: IntArray, yuv: ByteArray, width: Int, height: Int) {
        val frameSize = width * height
        var yIndex = 0
        var uvIndex = frameSize
        for (j in 0 until height) {
            for (i in 0 until width) {
                val c = argb[j * width + i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF

                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yuv[yIndex++] = y.coerceIn(0, 255).toByte()

                if ((j and 1) == 0 && (i and 1) == 0 && uvIndex + 1 < yuv.size) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    yuv[uvIndex++] = u.coerceIn(0, 255).toByte()
                    yuv[uvIndex++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
    }
}
