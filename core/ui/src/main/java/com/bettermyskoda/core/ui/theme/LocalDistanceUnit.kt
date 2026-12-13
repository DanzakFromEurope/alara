package com.bettermyskoda.core.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.bettermyskoda.core.model.DistanceUnit

/** Current distance display unit (Metric km vs Imperial mi), provided at the app root. */
val LocalDistanceUnit = staticCompositionLocalOf { DistanceUnit.Metric }
