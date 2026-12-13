// SPDX-License-Identifier: GPL-3.0-only
package com.mytv.launcher

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import java.time.LocalTime

/**
 * Quiet hours: during the chosen evening/night hours the volume never goes above a maximum, whatever is
 * playing and whichever remote is used. Runs in MyTV's always-on Home-button service.
 *
 * Where the sound goes decides how: the TV's own speakers through Android's volume; a Sonos soundbar on HDMI
 * (Arc, Beam, Ray, …) through its own volume on the home network. A soundbar MyTV cannot read (another brand on
 * HDMI, optical) cannot be limited, so the setting is not offered then. Bluetooth (headphones) is never limited.
 */
object QuietHours {
    private const val PREFS = "mytv"
    private var thread: HandlerThread? = null
    private var h: Handler? = null
    private var listening = false

    /** Android's volume-changed broadcast (hidden constants; sent to registered receivers only). */
    private const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
    private const val EXTRA_STREAM = "android.media.EXTRA_VOLUME_STREAM_TYPE"

    data class Settings(val on: Boolean, val from: Int, val to: Int, val maxPercent: Int, val sonos: String?)

    fun settings(c: Context): Settings = runCatching {
        val sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        Settings(sp.getBoolean("quietOn", false), sp.getInt("quietFrom", 22).coerceIn(0, 23), sp.getInt("quietTo", 7).coerceIn(0, 23),
            sp.getInt("quietMax", 30).coerceIn(1, 100), sp.getString("quietSonos", null))
    }.getOrDefault(Settings(false, 22, 7, 30, null))   // a stored value of the wrong type: quiet hours off, not a crash

    fun save(c: Context, s: Settings) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("quietOn", s.on).putInt("quietFrom", s.from)
            .putInt("quietTo", s.to).putInt("quietMax", s.maxPercent).putString("quietSonos", s.sonos).apply()
        start(c)
    }

    /** Hours: from 22 to 7 crosses midnight. */
    fun inWindow(s: Settings, now: LocalTime = LocalTime.now()): Boolean {
        val hNow = now.hour
        return if (s.from <= s.to) hNow in s.from until s.to else hNow >= s.from || hNow < s.to
    }

    /** Sound goes to a soundbar over HDMI (ARC/eARC): Android's own volume is then not the real volume. */
    fun soundOverHdmi(c: Context): Boolean = runCatching {
        (c.getSystemService(Context.AUDIO_SERVICE) as AudioManager).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .any { it.type == AudioDeviceInfo.TYPE_HDMI_ARC || it.type == 29 /* TYPE_HDMI_EARC, API 31 */ }
    }.getOrDefault(false)

    private fun bluetoothOut(c: Context): Boolean = runCatching {
        (c.getSystemService(Context.AUDIO_SERVICE) as AudioManager).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
    }.getOrDefault(false)

    /** In the window and the screen on: nothing to limit while the TV is off (no soundbar requests all night). */
    private fun watching(app: Context, s: Settings): Boolean = inWindow(s) &&
        runCatching { (app.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive }.getOrDefault(true)

    /**
     * Called by the Home-button service when it connects, and after a change. The TV's own volume is limited the
     * moment it changes (Android's volume broadcast), so a press on Volume up is never loud; a check every 3 s while
     * on stays for the Sonos soundbar, whose volume Android does not report.
     */
    fun start(c: Context) {
        val app = c.applicationContext
        if (thread == null) thread = HandlerThread("mytv-quiet").apply { start() }.also { h = Handler(it.looper) }
        val handler = h ?: return
        handler.removeCallbacksAndMessages(null)
        listen(app, handler)
        val tick = object : Runnable {
            override fun run() {
                val s = settings(app)
                if (!s.on) return
                val watching = watching(app, s)
                if (watching) runCatching { enforce(app, s) }.onFailure { Log.w("MyTV", "quiet hours: $it") }
                handler.postDelayed(this, if (watching) 3_000L else 60_000L)
            }
        }
        handler.post(tick)
    }

    /** Once per process: a change of the media volume is checked at once, on the quiet-hours thread. */
    private fun listen(app: Context, handler: Handler) {
        if (listening) return
        listening = true
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: android.content.Intent) {
                if (i.getIntExtra(EXTRA_STREAM, -1) != AudioManager.STREAM_MUSIC) return
                val s = settings(app)
                if (s.on && watching(app, s) && !soundOverHdmi(app)) runCatching { enforce(app, s) }.onFailure { Log.w("MyTV", "quiet hours: $it") }
            }
        }
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(app, receiver, android.content.IntentFilter(VOLUME_CHANGED), null, handler,
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        }.onFailure { listening = false; Log.w("MyTV", "quiet hours: volume broadcast: $it") }
    }

    private fun enforce(c: Context, s: Settings) {
        if (bluetoothOut(c)) return                          // headphones: never limited
        val sonos = s.sonos
        if (soundOverHdmi(c)) {
            // Only ever a device on the home network (the address is a stored setting).
            val ip = sonos?.substringBefore('|')?.takeIf { com.mytv.launcher.data.Net.isLocal(it) } ?: return
            val vol = com.mytv.launcher.data.Sonos.volume(ip) ?: return
            if (vol > s.maxPercent) { com.mytv.launcher.data.Sonos.setVolume(ip, s.maxPercent); Log.i("MyTV", "quiet hours: Sonos $vol → ${s.maxPercent}") }
            return
        }
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val limit = Math.round(max * s.maxPercent / 100f)
        val now = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (now > limit) { am.setStreamVolume(AudioManager.STREAM_MUSIC, limit, AudioManager.FLAG_SHOW_UI); Log.i("MyTV", "quiet hours: TV $now → $limit") }
    }
}
