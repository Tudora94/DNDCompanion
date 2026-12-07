package com.tudorEnterprises.bagofholding.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable

/**
 * The space every screen's Scaffold keeps clear: the system bars and the camera cutout (#218). Scaffold's default
 * covers only the system bars, so when a phone hides its bars, the header moved under the front camera.
 */
val ScreenInsets: WindowInsets
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)
