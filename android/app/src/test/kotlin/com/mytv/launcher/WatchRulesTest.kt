// SPDX-License-Identifier: GPL-3.0-only
package com.mytv.launcher

import com.mytv.launcher.data.WatchItem
import com.mytv.launcher.data.WatchRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchRulesTest {
    private val now = 1_800_000_000_000L
    private val day = 24 * 3600 * 1000L

    private fun item(title: String, sub: String? = null, progress: Float? = 0.5f, at: Long = now, pkg: String = "com.example.tv") =
        WatchItem(pkg, title, sub, null, null, progress, at)

    @Test fun watchedCardsGo() {
        assertFalse(WatchRules.keep(item("Film", progress = 0.99f), now))
        assertFalse(WatchRules.keep(item("Film", progress = 0.95f), now))
        assertTrue(WatchRules.keep(item("Film", progress = 0.94f), now))
        assertFalse(WatchRules.keep(item("Film", progress = 1f, at = 0L), now))      // no time, but watched
    }

    @Test fun oldCardsGoAfterSixtyDays() {
        assertEquals(60L, WatchRules.MAX_AGE_DAYS)
        assertTrue(WatchRules.keep(item("Film", at = now - 59 * day), now))
        assertFalse(WatchRules.keep(item("Film", at = now - 60 * day), now))
        assertFalse(WatchRules.keep(item("Film", at = now - 433 * day), now))
        assertTrue(WatchRules.keep(item("Film", at = now + day), now))                // a clock ahead: not old
    }

    @Test fun cardsWithoutProgressOnlyAge() {
        assertTrue(WatchRules.keep(item("Next episode", progress = null), now))
        assertFalse(WatchRules.keep(item("Next episode", progress = null, at = now - 180 * day), now))
    }

    @Test fun cardsWithoutTimeDoNotAge() {
        assertTrue(WatchRules.keep(item("Film", at = 0L), now))
        assertTrue(WatchRules.keep(item("Next episode", progress = null, at = 0L), now))
    }

    @Test fun showFromTheTitle() {
        assertEquals("theoffice", WatchRules.showOf("The Office S1 E3", "Diversity Day"))
        assertEquals("theoffice", WatchRules.showOf("the office - S01E04", null))
        assertEquals("breakingbad", WatchRules.showOf("Breaking Bad: Season 2, Episode 4", null))
        assertEquals("flikkenmaastricht", WatchRules.showOf("Flikken Maastricht - Seizoen 3 Afl. 7", null))
        assertEquals("lupin", WatchRules.showOf("Lupin Épisode 2", null))
        assertEquals("lacasadepapel", WatchRules.showOf("La casa de papel CAPÍTULO 5", null))
        assertEquals("mytrip", WatchRules.showOf("My trip | Episode 12", "A channel"))
    }

    @Test fun showFromTheSubtitle() {
        // The title starts with the marker: the subtitle names the show.
        assertEquals("theoffice", WatchRules.showOf("S1:E3 Diversity Day", "The Office"))
        assertEquals("theoffice", WatchRules.showOf("Episode 3", "The Office"))
        // The marker is in the subtitle, after the show.
        assertEquals("theoffice", WatchRules.showOf("Pilot", "The Office · S1 · E1"))
    }

    @Test fun noShowWithoutAReliableMarker() {
        assertNull(WatchRules.showOf("How to bake bread", "Chef John"))       // a video and its channel
        assertNull(WatchRules.showOf("Big Buck Bunny", null))                  // a film
        assertNull(WatchRules.showOf("Pilot", "S1 · E1"))                      // the show is named nowhere
        assertNull(WatchRules.showOf("S1 E1", null))
        assertNull(WatchRules.showOf("E3 2026 highlights", "Games channel"))   // a lone "E3" is no episode
        assertNull(WatchRules.showOf("Deep 3", "Sports 2 E 4"))                // markers only as whole words
        assertNull(WatchRules.showOf("Apollo 13", null))
    }

    @Test fun onePerShowKeepsTheNewestEpisode() {
        val e2 = item("The Office S1 E2", at = now - 2 * day)
        val e3 = item("The Office S1 E3", at = now - day)
        val film = item("Big Buck Bunny", at = now - 3 * day)
        assertEquals(listOf(e3, film), WatchRules.onePerShow(listOf(e2, film, e3)))
    }

    @Test fun onePerShowLeavesOtherAppsAndUnknownShowsAlone() {
        val a = item("The Office S1 E3", at = now - day)
        val b = item("The Office S1 E2", at = now - 2 * day, pkg = "com.other.tv")     // same show, another app
        val v1 = item("How to bake bread", "Chef John", at = now - 3 * day)
        val v2 = item("How to bake cake", "Chef John", at = now - 4 * day)            // same channel: not one show
        assertEquals(listOf(a, b, v1, v2), WatchRules.onePerShow(listOf(v2, b, v1, a)))
    }
}
