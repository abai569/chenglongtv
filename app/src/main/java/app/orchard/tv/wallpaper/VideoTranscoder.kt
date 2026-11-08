package app.orchard.tv.wallpaper

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer

/**
 * Brings a wallpaper film down to the screen's size.
 *
 * A 2560×1440 film on a 1080p, 2 GB box decodes 1.8× the pixels the screen can show, every frame,
 * for as long as the wallpaper is up — the kind of load that ends in a stalled display. Re-encoding
 * once at install time is what turns that into a film the box can afford to loop.
 *
 * The decode renders straight into the encoder's input surface, so the scaling is the encoder's and
 * nothing is copied through the CPU. Sound is dropped: Aerial plays wallpaper films muted.
 */
object VideoTranscoder {

    private const val TAG = "AerialTranscode"

    /** True when [source] is bigger than [maxWidth]×[maxHeight] and worth re-encoding. */
    fun needed(width: Int, height: Int, maxWidth: Int, maxHeight: Int): Boolean =
        width > maxWidth || height > maxHeight

    /**
     * Re-encodes [source] into [target], fitted inside [maxWidth]×[maxHeight]. Returns false when
     * there was nothing to do or the device refused; [target] is only left behind on success.
     */
    fun toFit(source: File, target: File, maxWidth: Int, maxHeight: Int): Boolean {
        var extractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var input: Surface? = null
        var wrote = false
        try {
            extractor = MediaExtractor().apply { setDataSource(source.absolutePath) }
            val track = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).string(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return false
            val inFormat = extractor.getTrackFormat(track)
            extractor.selectTrack(track)

            // A rotated film would come out sideways: the decoder does not turn the picture for a
            // surface. Leave those alone rather than hand the owner a broken wallpaper.
            val rotation = inFormat.integer(MediaFormat.KEY_ROTATION, 0)
            if (rotation != 0) return false

            val srcWidth = inFormat.integer(MediaFormat.KEY_WIDTH, 0)
            val srcHeight = inFormat.integer(MediaFormat.KEY_HEIGHT, 0)
            if (srcWidth <= 0 || srcHeight <= 0) return false
            if (!needed(srcWidth, srcHeight, maxWidth, maxHeight)) return false
            val width = fit(srcWidth, maxWidth)
            val height = fit(srcHeight, maxHeight)
            val frames = inFormat.integer(MediaFormat.KEY_FRAME_RATE, 30).coerceIn(15, 60)
            val bitRate = (width * height * frames / 8).coerceIn(2_000_000, 12_000_000)

            val outFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface,
                )
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, frames)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(outFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
            input = encoder.createInputSurface()
            encoder.start()

            decoder = MediaCodec.createDecoderByType(inFormat.getString(MediaFormat.KEY_MIME)!!).apply {
                configure(inFormat, input, null, 0)
                start()
            }

            muxer = MediaMuxer(target.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            wrote = pump(extractor, decoder, encoder, muxer)
            Log.i(TAG, "transcoded ${source.name} ${srcWidth}x$srcHeight -> ${width}x$height ok=$wrote")
            return wrote
        } catch (e: Exception) {
            Log.w(TAG, "could not re-encode ${source.name}", e)
            return false
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { input?.release() }
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor?.release() }
            // A half-written film is worse than the big one: never leave it behind.
            if (!wrote) target.delete()
        }
    }

    /** Feeds the decoder and drains the encoder until end of stream; true when something was written. */
    private fun pump(
        extractor: MediaExtractor,
        decoder: MediaCodec,
        encoder: MediaCodec,
        muxer: MediaMuxer,
    ): Boolean {
        val info = MediaCodec.BufferInfo()
        var track = -1
        var muxing = false
        var inputDone = false
        var outputDone = false
        var written = false
        val timeout = 10_000L
        while (!outputDone) {
            if (!inputDone) {
                val index = decoder.dequeueInputBuffer(timeout)
                if (index >= 0) {
                    val buffer = decoder.getInputBuffer(index)!!
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) {
                        decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            // The decoder only has to hand its frames to the encoder's surface: render = true.
            drain(decoder) { _, _ -> true }
            while (true) {
                val index = encoder.dequeueOutputBuffer(info, 0)
                if (index == MediaCodec.INFO_TRY_AGAIN_LATER) break
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                    muxing = true
                    continue
                }
                if (index < 0) continue
                val buffer = encoder.getOutputBuffer(index)!!
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                if (info.size > 0 && muxing) {
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    muxer.writeSampleData(track, buffer, info)
                    written = true
                }
                val end = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                encoder.releaseOutputBuffer(index, false)
                if (end) {
                    outputDone = true
                    break
                }
            }
        }
        return written
    }

    /** Releases every buffer a codec has ready; [onOutput] says whether to render it. */
    private inline fun drain(codec: MediaCodec, onOutput: (Int, MediaCodec.BufferInfo) -> Boolean) {
        val info = MediaCodec.BufferInfo()
        while (true) {
            val index = codec.dequeueOutputBuffer(info, 0)
            if (index < 0) return
            val render = onOutput(index, info)
            codec.releaseOutputBuffer(index, render)
        }
    }

    private fun fit(value: Int, max: Int): Int = if (value <= max) value else max

    private fun MediaFormat.integer(key: String, fallback: Int): Int =
        if (containsKey(key)) getInteger(key) else fallback

    private fun MediaFormat.string(key: String): String? =
        if (containsKey(key)) getString(key) else null
}
