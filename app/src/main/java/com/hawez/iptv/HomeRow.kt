package com.hawez.iptv

import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.tv.TvContract
import android.net.Uri
import android.os.Build
import android.os.Bundle

// Settings → Features → home screen row: on an Android TV whose home screen has rows for apps, a row
// "Hawez HD" with the favourite channels of the profile in use; OK on one opens the app on that channel.
// On Google TV, which has no such rows, the channel watched last is put in "Continue watching" instead.
// Only on a television with Android 8 or later; anything the system refuses is let go without a word.
object HomeRow {
    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)

    private fun can(c: Context) = Build.VERSION.SDK_INT >= 26 && Features.on(c, Features.HOME) &&
        c.packageManager.hasSystemFeature("android.software.leanback")

    // What opens the app on a channel: HomeOpen below, with the channel's link.
    private fun open(c: Context, url: String): String =
        Intent(c, HomeOpen::class.java).setData(Uri.parse("hawez://play?u=" + Uri.encode(url))).toUri(Intent.URI_INTENT_SCHEME)

    // The favourites, again when they have changed since the row was last made (asked every half minute).
    fun sync(c: Context, all: List<Channel>) {
        if (!can(c)) return
        val favs = Lists.favs(c)
        val list = all.filter { it.url in favs }.take(20)
        val sign = list.joinToString("\n") { it.url }
        if (sign == prefs(c).getString("home_sign", null)) return
        prefs(c).edit().putString("home_sign", sign).apply()
        Thread { try { make(c.applicationContext, list) } catch (_: Exception) {} }.start()
    }

    @android.annotation.TargetApi(26)
    private fun make(c: Context, list: List<Channel>) {
        if (Build.VERSION.SDK_INT < 26) return
        val r = c.contentResolver
        var id = prefs(c).getLong("home_ch", -1L)
        if (id < 0) {
            val v = ContentValues()
            v.put(TvContract.Channels.COLUMN_TYPE, TvContract.Channels.TYPE_PREVIEW)
            v.put(TvContract.Channels.COLUMN_DISPLAY_NAME, "Hawez HD")
            v.put(TvContract.Channels.COLUMN_APP_LINK_INTENT_URI, Intent(c, MainActivity::class.java).toUri(Intent.URI_INTENT_SCHEME))
            val u = r.insert(TvContract.Channels.CONTENT_URI, v) ?: return
            id = ContentUris.parseId(u)
            prefs(c).edit().putLong("home_ch", id).apply()
            logo(c, id)
            TvContract.requestChannelBrowsable(c, id)
        }
        r.delete(TvContract.buildPreviewProgramsUriForChannel(id), null, null)
        for ((i, ch) in list.withIndex()) {
            val v = ContentValues()
            v.put(TvContract.PreviewPrograms.COLUMN_CHANNEL_ID, id)
            v.put(TvContract.PreviewPrograms.COLUMN_TYPE, TvContract.PreviewPrograms.TYPE_CHANNEL)
            v.put(TvContract.PreviewPrograms.COLUMN_TITLE, ch.name)
            v.put(TvContract.PreviewPrograms.COLUMN_LIVE, 1)
            v.put(TvContract.PreviewPrograms.COLUMN_WEIGHT, list.size - i)
            if (ch.logo.isNotEmpty()) v.put(TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI, ch.logo)
            v.put(TvContract.PreviewPrograms.COLUMN_POSTER_ART_ASPECT_RATIO, TvContract.PreviewPrograms.ASPECT_RATIO_16_9)
            v.put(TvContract.PreviewPrograms.COLUMN_INTENT_URI, open(c, ch.url))
            v.put(TvContract.PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID, ch.url.take(200))
            r.insert(TvContract.PreviewPrograms.CONTENT_URI, v)
        }
    }

    // The row's sign: the Hawez H on the app's dark blue.
    @android.annotation.TargetApi(26)
    private fun logo(c: Context, id: Long) {
        val d = c.getDrawable(R.drawable.logo_h) ?: return
        val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        cv.drawColor(Color.parseColor("#07163A"))
        d.setBounds(48, 52, 208, 200)
        d.draw(cv)
        c.contentResolver.openOutputStream(TvContract.buildChannelLogoUri(id))?.use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // A channel began to play: it becomes the app's one entry in "Continue watching".
    @android.annotation.TargetApi(26)
    fun watched(c: Context, ch: Channel) {
        if (!can(c) || isRadio(ch)) return
        val app = c.applicationContext
        Thread {
            try {
                val r = app.contentResolver
                val old = prefs(app).getLong("home_next", -1L)
                if (old >= 0) r.delete(TvContract.buildWatchNextProgramUri(old), null, null)
                val v = ContentValues()
                v.put(TvContract.WatchNextPrograms.COLUMN_TYPE, TvContract.WatchNextPrograms.TYPE_CHANNEL)
                v.put(TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE, TvContract.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
                v.put(TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS, System.currentTimeMillis())
                v.put(TvContract.WatchNextPrograms.COLUMN_TITLE, ch.name)
                v.put(TvContract.WatchNextPrograms.COLUMN_LIVE, 1)
                if (ch.logo.isNotEmpty()) v.put(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI, ch.logo)
                v.put(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_ASPECT_RATIO, TvContract.WatchNextPrograms.ASPECT_RATIO_16_9)
                v.put(TvContract.WatchNextPrograms.COLUMN_INTENT_URI, open(app, ch.url))
                val u = r.insert(TvContract.WatchNextPrograms.CONTENT_URI, v)
                if (u != null) prefs(app).edit().putLong("home_next", ContentUris.parseId(u)).apply()
            } catch (_: Exception) {}
        }.start()
    }
}

// Opened from the home screen's row: the channel chosen becomes the last one watched, and the app opens on it.
class HomeOpen : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val u = intent?.data?.getQueryParameter("u") ?: ""
        if (u.isNotEmpty()) getSharedPreferences("kurdtv", Context.MODE_PRIVATE).edit().putString("last", u).commit()
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }
}
