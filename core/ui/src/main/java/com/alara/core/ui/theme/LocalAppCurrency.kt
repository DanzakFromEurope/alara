package com.alara.core.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.alara.core.model.AppCurrency

/** User's home display currency, provided at the app root. */
val LocalAppCurrency = staticCompositionLocalOf { AppCurrency.EUR }
