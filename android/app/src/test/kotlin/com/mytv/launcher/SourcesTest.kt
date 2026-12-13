// SPDX-License-Identifier: GPL-3.0-only
package com.mytv.launcher

import com.mytv.launcher.data.Sources
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcesTest {
    private val hidden = setOf("hdmi2", "hdmi4-cec")

    @Test fun visibleInputsStay() {
        assertTrue(Sources.shown("hdmi1", null, hidden))
        assertTrue(Sources.shown("hdmi1-cec", "hdmi1", hidden))
    }

    @Test fun inputsHiddenInTheTvSettingsAreLeftOut() {
        assertFalse(Sources.shown("hdmi2", null, hidden))
        assertFalse(Sources.shown("hdmi4-cec", "hdmi4", hidden))
    }

    @Test fun aDeviceOnAHiddenPortIsLeftOutToo() {
        assertFalse(Sources.shown("hdmi2-cec", "hdmi2", hidden))
    }
}
