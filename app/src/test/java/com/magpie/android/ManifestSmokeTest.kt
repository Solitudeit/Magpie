package com.magpie.android

import org.junit.Assert.assertEquals
import org.junit.Test

class ManifestSmokeTest {
    @Test
    fun applicationIdMatchesExpectedPackage() {
        assertEquals("com.magpie.android", BuildConfig.APPLICATION_ID)
    }
}
