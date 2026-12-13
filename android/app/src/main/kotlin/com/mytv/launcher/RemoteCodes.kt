// SPDX-License-Identifier: GPL-3.0-only
package com.mytv.launcher

import android.view.KeyEvent

/**
 * Which remote button a key press is, for the buttons MyTV takes everywhere (Sources, Apps). Free of Android state
 * (unit-tested).
 *
 * Some remotes give two buttons the same key code and tell them apart only by the scan code: on Philips (TPV) TVs
 * Sources (scan code 757) and Settings (641) both arrive as one Philips key code. So a taught button keeps its scan
 * code too, and the Philips Sources button is known without teaching.
 */
internal object RemoteCodes {
    /** Philips (TPV): the remote's Sources button (measured with getevent on a 2021/22 Philips Android 11 TV). */
    const val PHILIPS_SOURCES_SCAN = 757

    /** No scan code kept (taught before MyTV kept them, or a remote that sends none): the key code alone decides. */
    const val ANY_SCAN = -1

    fun isPhilips(manufacturer: String?, brand: String?): Boolean =
        manufacturer.equals("TPV", ignoreCase = true) || brand.equals("Philips", ignoreCase = true)

    /** The button taught as [key]/[scan]; [key] -1 = none taught. */
    fun taught(keyCode: Int, scanCode: Int, key: Int, scan: Int): Boolean =
        key != -1 && keyCode == key && (scan <= 0 || scanCode <= 0 || scanCode == scan)

    /**
     * The Home-button helper takes Home itself and opens MyTV at once, so the TV's own home screen never shows first.
     * Not while it stands aside after crashes (Home must then still reach the TV) and not during MyTV's screensaver
     * (the key has to reach it to wake the TV).
     */
    fun takesHome(keyCode: Int, standingAside: Boolean, dreaming: Boolean): Boolean =
        keyCode == KeyEvent.KEYCODE_HOME && !standingAside && !dreaming

    fun isSources(keyCode: Int, scanCode: Int, key: Int, scan: Int, philips: Boolean): Boolean =
        keyCode == KeyEvent.KEYCODE_TV_INPUT || taught(keyCode, scanCode, key, scan) ||
            (philips && scanCode == PHILIPS_SOURCES_SCAN)

    // KEYCODE_ALL_APPS is a constant compiled in; on Android 8 (API 26/27) that key simply never arrives.
    @android.annotation.SuppressLint("InlinedApi")
    fun isApps(keyCode: Int, scanCode: Int, key: Int, scan: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_ALL_APPS || taught(keyCode, scanCode, key, scan)
}
