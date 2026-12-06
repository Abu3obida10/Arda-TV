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
