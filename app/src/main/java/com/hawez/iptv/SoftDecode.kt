package com.hawez.iptv

import android.content.Context
import android.os.Handler
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.VideoRendererEventListener

// The picture of a channel that the panel marks with «دیکۆدەری نەرمەکاڵا» (hz-soft="1" in the list) is made by a
// program (a software decoder) instead of the video chip of the television or the phone. Some chips stop, and the
// whole television with them, on the picture of a channel they do not read well (seen with a 1080i channel of
// 3 Mbps on a Hisense TV). The program is slower, but it cannot stop the television. Every other channel keeps the
// chip, and so does one with DRM, which needs it.
@OptIn(UnstableApi::class)
object SoftDecode {
    @Volatile
    private var on = false

    // The player's parts that turn the stream into picture and sound. The picture's part asks for its decoders in
    // this order: the programs first while "on". When a decoder cannot be started, the next one is tried.
    // FFmpeg (build.gradle.kts), when the app has it, comes after Android's own decoders: it plays only the sound
    // that Android cannot (MP2, AC3, E-AC3).
    fun factory(c: Context): DefaultRenderersFactory = object : DefaultRenderersFactory(c) {
        override fun buildVideoRenderers(
            context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector,
            enableDecoderFallback: Boolean, eventHandler: Handler, eventListener: VideoRendererEventListener,
            allowedVideoJoiningTimeMs: Long, out: ArrayList<Renderer>
        ) {
            val pick = MediaCodecSelector { mime, secure, tunnel ->
                val all = mediaCodecSelector.getDecoderInfos(mime, secure, tunnel)
                if (on && !secure) all.sortedBy { if (it.softwareOnly) 0 else 1 } else all
            }
            super.buildVideoRenderers(context, extensionRendererMode, pick, enableDecoderFallback, eventHandler,
                eventListener, allowedVideoJoiningTimeMs, out)
        }
    }.setEnableDecoderFallback(true).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

    // Before a channel's link is given to the player: true when the way its picture is made is not the one of the
    // channel before. The player then lets go of the decoder it has (stop), which it would otherwise keep.
    fun set(c: Channel?): Boolean {
        val want = c?.soft == true
        if (want == on) return false
        on = want
        return true
    }
}
