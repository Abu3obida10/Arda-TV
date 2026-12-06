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

    /** A home screen must not fall back to a blank task when the user presses back. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Intentionally swallowed.
    }
}
