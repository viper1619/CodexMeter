package com.kmnexus.codexmeter.ui.components

import android.Manifest
import android.app.Application
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LocalNetworkAccessTest {
    @Test
    @Config(sdk = [36])
    fun android16DoesNotRequireLocalNetworkPermission() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_LOCAL_NETWORK)
        assertTrue(app.hasLocalNetworkAccess())
    }

    @Test
    @Config(sdk = [37])
    fun android17ReflectsGrantAndRevocation() {
        val app = RuntimeEnvironment.getApplication()
        val shadow = shadowOf(app)
        shadow.denyPermissions(Manifest.permission.ACCESS_LOCAL_NETWORK)
        assertFalse(app.hasLocalNetworkAccess())
        shadow.grantPermissions(Manifest.permission.ACCESS_LOCAL_NETWORK)
        assertTrue(app.hasLocalNetworkAccess())
        shadow.denyPermissions(Manifest.permission.ACCESS_LOCAL_NETWORK)
        assertFalse(app.hasLocalNetworkAccess())
    }
}
