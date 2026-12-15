package com.hawez.iptv

import android.content.Context
import android.os.StatFs
import coil.imageLoader
import java.io.File

// Keeps the Cache from filling a cheap box's small storage, which makes it slow. On each coming to the front, at
// most once a day, it looks at the free space and the size of the Cache; if the free space is small or the Cache is
// large, it clears it. Only the Cache (the logos the app downloaded, the pages of Hawez Web): the channel list,
// the favourites, the profiles and the settings are kept data, not Cache, so they are never touched.
object CacheGuard {
    private const val DAY = 86_400_000L
    private const val LOW_FREE = 300L * 1024 * 1024  // under 300 MB free: clear
    private const val BIG_CACHE = 200L * 1024 * 1024 // Cache over 200 MB: clear

    fun check(c: Context) {
        val p = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        if (System.currentTimeMillis() - p.getLong("cache_check_at", 0) < DAY) return
        p.edit().putLong("cache_check_at", System.currentTimeMillis()).apply()
        Thread {
            try {
                val free = try { StatFs(c.cacheDir.path).availableBytes } catch (_: Exception) { Long.MAX_VALUE }
                if (free < LOW_FREE || size(c.cacheDir) > BIG_CACHE) clear(c)
            } catch (_: Exception) {}
        }.start()
    }

    // The button of «شوێنی هەڵگرتن» (HomeSettings.kt) and the receiver menu clear now, whatever the size.
    fun clear(c: Context) {
        // The logos' cache through Coil, so its own record stays right.
        try { c.imageLoader.diskCache?.clear() } catch (_: Throwable) {}
        // The rest of the Cache, but not a newer version that is being installed.
        c.cacheDir.listFiles()?.forEach { if (it.name != "update.apk") try { it.deleteRecursively() } catch (_: Exception) {} }
    }

    fun size(f: File): Long = try { if (f.isDirectory) (f.listFiles()?.sumOf { size(it) } ?: 0L) else f.length() } catch (_: Exception) { 0L }
}
