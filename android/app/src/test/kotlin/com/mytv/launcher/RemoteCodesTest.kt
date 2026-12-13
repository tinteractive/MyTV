// SPDX-License-Identifier: GPL-3.0-only
package com.mytv.launcher

import android.view.KeyEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteCodesTest {
    private val philipsKey = 602          // Philips: Sources and Settings share this key code
    private val sourcesScan = 757
    private val settingsScan = 641
    private val none = -1

    @Test fun philipsSourcesKnownWithoutTeaching() {
        assertTrue(RemoteCodes.isSources(philipsKey, sourcesScan, none, none, philips = true))
        assertFalse(RemoteCodes.isSources(philipsKey, settingsScan, none, none, philips = true))   // Settings stays the TV's
        assertFalse(RemoteCodes.isSources(philipsKey, sourcesScan, none, none, philips = false))   // only on Philips
    }

    @Test fun standardKeysAlwaysCount() {
        assertTrue(RemoteCodes.isSources(KeyEvent.KEYCODE_TV_INPUT, 0, none, none, philips = false))
        assertTrue(RemoteCodes.isApps(KeyEvent.KEYCODE_ALL_APPS, 0, none, none))
        assertFalse(RemoteCodes.isApps(KeyEvent.KEYCODE_DPAD_UP, 0, none, none))
    }

    @Test fun taughtButtonMatchesItsScanCode() {
        // Taught with its scan code: a second button with the same key code is not taken.
        assertTrue(RemoteCodes.isSources(philipsKey, sourcesScan, philipsKey, sourcesScan, philips = false))
        assertFalse(RemoteCodes.isSources(philipsKey, settingsScan, philipsKey, sourcesScan, philips = false))
        assertTrue(RemoteCodes.isApps(300, 12, 300, 12))
        assertFalse(RemoteCodes.isApps(300, 13, 300, 12))
    }

    @Test fun taughtWithoutScanCodeUsesKeyCodeOnly() {
        // Taught before MyTV kept scan codes, or a key without one (sent over HDMI-CEC): the key code decides.
        assertTrue(RemoteCodes.isSources(philipsKey, settingsScan, philipsKey, RemoteCodes.ANY_SCAN, philips = false))
        assertTrue(RemoteCodes.isApps(300, 0, 300, 12))
        assertFalse(RemoteCodes.isApps(301, 12, 300, 12))
    }

    @Test fun homeTakenUnlessStandingAsideOrDreaming() {
        assertTrue(RemoteCodes.takesHome(KeyEvent.KEYCODE_HOME, standingAside = false, dreaming = false))
        assertFalse(RemoteCodes.takesHome(KeyEvent.KEYCODE_HOME, standingAside = true, dreaming = false))   // crashes: TV's own home
        assertFalse(RemoteCodes.takesHome(KeyEvent.KEYCODE_HOME, standingAside = false, dreaming = true))   // wakes the screensaver
        assertFalse(RemoteCodes.takesHome(KeyEvent.KEYCODE_BACK, standingAside = false, dreaming = false))
    }

    @Test fun philipsRecognisedByManufacturerOrBrand() {
        assertTrue(RemoteCodes.isPhilips("TPV", "Philips"))
        assertTrue(RemoteCodes.isPhilips("tpv", null))
        assertTrue(RemoteCodes.isPhilips(null, "PHILIPS"))
        assertFalse(RemoteCodes.isPhilips("Google", "google"))
    }
}
