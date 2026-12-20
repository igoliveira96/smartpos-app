package com.igorgoulart.smartpos

import android.content.ComponentName
import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import com.igorgoulart.smartpos.ui.theme.WindowBackground
import com.igorgoulart.smartpos.ui.theme.WindowsBlue
import androidx.core.splashscreen.R as SplashR
import org.junit.Assert.assertEquals
import org.junit.Test

class SplashScreenTest {
    @Test
    @Suppress("DEPRECATION")
    fun launchThemeUsesCurrentBrandAndReturnsToAppTheme() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val activity = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)
        assertEquals(R.style.Theme_SmartPOS_Starting, activity.themeResource)

        val theme = context.resources.newTheme().apply {
            applyStyle(activity.themeResource, true)
        }
        val attributes = theme.obtainStyledAttributes(
            intArrayOf(
                SplashR.attr.windowSplashScreenBackground,
                SplashR.attr.windowSplashScreenIconBackgroundColor,
                SplashR.attr.windowSplashScreenAnimatedIcon,
                SplashR.attr.postSplashScreenTheme
            )
        )
        try {
            assertEquals(WindowBackground.toArgb(), attributes.getColor(0, 0))
            assertEquals(WindowsBlue.toArgb(), attributes.getColor(1, 0))
            assertEquals(R.drawable.ic_launcher_foreground, attributes.getResourceId(2, 0))
            assertEquals(R.style.Theme_SmartPOS, attributes.getResourceId(3, 0))
        } finally {
            attributes.recycle()
        }
    }
}
