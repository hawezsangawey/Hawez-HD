package com.hawez.iptv

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LivePlaybackSpeedControl

// How much of a stream the player keeps ahead, and how far behind its live edge a live channel is played.
// Both are read when the player is made (PlayerScreen.kt).
@OptIn(UnstableApi::class)
object Buffers {
    // As chosen in Settings (Buffer). The four numbers, in milliseconds: the least and the most kept ahead, how much
    // is needed before the picture starts, and how much is waited for after it has stopped for want of the stream.
    fun load(c: Context): DefaultLoadControl = when (c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("buffer", "normal")) {
        "low" -> DefaultLoadControl.Builder().setBufferDurationsMs(8000, 20000, 1000, 2000).build()
        "high" -> DefaultLoadControl.Builder().setBufferDurationsMs(30000, 120000, 4000, 8000).build()
        // The fast change of Settings → Features (Features.kt) starts a channel sooner; after a stop it waits
        // nearly as long as usual, so that it does not stop again at once.
        else -> if (Features.on(c, Features.FAST)) DefaultLoadControl.Builder().setBufferDurationsMs(50_000, 50_000, 600, 4000).build() else DefaultLoadControl()
    }

    // A live channel is played a little behind its live edge, as far as its server asks (for HLS, three pieces of
    // it). Each time the picture stops for want of the stream, the channel is played three seconds further back:
    // one whose server sends its pieces late stops less and less, and one that comes well stays as close to live
    // as before. When the line is good again it comes back towards live by itself, slowly. (VLC plays 15 s back.)
    fun live(): LivePlaybackSpeedControl =
        DefaultLivePlaybackSpeedControl.Builder().setTargetLiveOffsetIncrementOnRebufferMs(3000).build()
}
