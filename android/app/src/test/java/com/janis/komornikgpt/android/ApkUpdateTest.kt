package com.janis.komornikgpt.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApkUpdateTest {
    @Test
    fun comparesReleaseTagWithTheInstalledVersionCode() {
        assertEquals(7, newerAndroidRelease("android-7", 8) { false })
        assertNull(newerAndroidRelease("android-7", 9) { false })
        assertNull(newerAndroidRelease("android-7", 10) { false })
        assertNull(newerAndroidRelease("v0.2.0", 2) { false })
    }

    @Test
    fun skippingAReleaseDoesNotSuppressNewerOnes() {
        val ignored: (Int) -> Boolean = { it == 7 }
        assertNull(newerAndroidRelease("android-7", 8, ignored))
        assertEquals(8, newerAndroidRelease("android-8", 8, ignored))
    }
}
