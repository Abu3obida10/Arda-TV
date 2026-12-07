package com.uobidah.madridlauncher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.ui.HomeScreenRoute
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.uobidah.madridlauncher.ui.theme.Tokens.load(this)
        // The diagnostics file exists from the first second, so it can be read
        // off the device before any feed has had a chance to run.
        com.uobidah.madridlauncher.data.Diagnostics.attach(this)
        com.uobidah.madridlauncher.data.Diagnostics.write(this)
        pinDesignResolution()
        // Draw under the status bar, navigation bar and any display cutout so the
        // window is the whole screen: the design is then centred on the real
        // display and the bars on either side are equal and black.
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        setContent {
            MadridLauncherTheme {
                // The launcher is Arabic-first, like the rest of the product.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HomeScreenRoute(modifier = Modifier.fillMaxSize())
                }
            }
        }
    }

    /**
     * The design surface is 1080 units tall and one unit is one physical pixel,
     * so the panel's height decides whether the smallest text is the size the
     * design measured. Below 1080 the whole design shrinks: at 720p the 15px
     * floor becomes 10px. Rather than let that happen quietly, log what the
     * panel reports and, if it is short, ask for a 1920x1080 mode once. If the
     * box refuses, that is logged too.
     */
    private fun pinDesignResolution() {
        val display = window.decorView.display ?: run {
            android.util.Log.w("ArdaDisplay", "no display attached; leaving the output as it is")
            return
        }
        val mode = display.mode
        val hPx = mode?.physicalHeight ?: resources.displayMetrics.heightPixels
        val wPx = mode?.physicalWidth ?: resources.displayMetrics.widthPixels
        val designDensity = hPx / 1080f
        android.util.Log.i("ArdaDisplay", "panel " + wPx + "x" + hPx + "px, designDensity " + designDensity)
        if (designDensity >= 1f) return
        val target = display.supportedModes.firstOrNull {
            it.physicalWidth == 1920 && it.physicalHeight == 1080
        }
        if (target == null) {
            android.util.Log.w(
                "ArdaDisplay",
                "panel is " + hPx + "px tall and no 1920x1080 mode is offered; " +
                    "the design draws at " + designDensity + " scale",
            )
            return
        }
        window.attributes = window.attributes.apply { preferredDisplayModeId = target.modeId }
        android.util.Log.i("ArdaDisplay", "requested 1920x1080 (mode " + target.modeId + ")")
        window.decorView.post {
            val after = window.decorView.display
            android.util.Log.i(
                "ArdaDisplay",
                "after the request the panel reports " +
                    after?.mode?.physicalWidth + "x" + after?.mode?.physicalHeight + "px",
            )
        }
    }

    /**
     * Back has to reach the screens. Overriding this without going through the
     * dispatcher is what made the remote's back button do nothing: every
     * BackHandler registered by a screen was never called. On the home screen
     * there is no handler, and back stays swallowed - a launcher must not fall
     * back to a blank task.
     */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (onBackPressedDispatcher.hasEnabledCallbacks()) onBackPressedDispatcher.onBackPressed()
    }
}
