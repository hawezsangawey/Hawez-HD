package com.hawez.iptv

import android.app.Activity
import android.content.Context

// Premium is taken away: every look, channel and film is open to every code, with no «$» and no five minutes a day. These
// are what the rest of the app still asks.
object Premium {
    // What an older list kept on the device may have in place of a channel's link: nothing to play.
    const val LOCKED = "http://127.0.0.1:9/hz-premium"

    @Suppress("UNUSED_PARAMETER")
    fun on(c: Context) = true

    fun locked(link: String) = link.startsWith(LOCKED)

    // Such a channel was opened: the list is brought again, now with its link.
    fun ask(a: Activity, ch: Channel?) {
        Toastish.say(a, "لیستەکە نوێ دەکرێتەوە، کەناڵەکە دووبارە بکەوە")
        if (ch != null) (a as? MainActivity)?.load()
    }
}

// A channel's name, for a list made of texts and for one drawn by the app itself.
@Suppress("UNUSED_PARAMETER")
fun payName(c: Channel, name: CharSequence = c.name): CharSequence = name
fun payText(c: Channel): String = c.name

// Called as a screen of the app comes to the front and leaves it (App in UpdateNotice.kt): the plugins at work (Plug.kt).
object Trial {
    fun watch(a: Activity) = Plug.watch(a)
    fun leave(a: Activity) = Plug.leave(a)
}
