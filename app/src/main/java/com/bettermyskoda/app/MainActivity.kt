package com.bettermyskoda.app

import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bettermyskoda.app.navigation.BetterMyskodaApp
import com.bettermyskoda.app.widget.VehicleWidgetProvider
import com.bettermyskoda.core.model.AppCurrency
import com.bettermyskoda.core.model.DistanceUnit
import com.bettermyskoda.core.model.ThemeMode
import com.bettermyskoda.core.ui.theme.BetterMyskodaTheme
import com.bettermyskoda.core.ui.theme.LocalAppCurrency
import com.bettermyskoda.core.ui.theme.LocalDistanceUnit

class MainActivity : ComponentActivity() {

    /** VIN requested by a widget card tap; consumed by the nav host as its start car. */
    private var requestedVin by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestedVin = intent?.getStringExtra(VehicleWidgetProvider.EXTRA_VIN)
        val container = (application as BetterMyskodaApplication).container
        setContent {
            val themeMode by container.vehicleRepository.themeMode
                .collectAsStateWithLifecycle(initialValue = container.initialThemeMode)
            val distanceUnit by container.vehicleRepository.distanceUnit
                .collectAsStateWithLifecycle(initialValue = DistanceUnit.Metric)
            val homeCurrency by container.vehicleRepository.homeCurrency
                .collectAsStateWithLifecycle(initialValue = AppCurrency.EUR)
            val darkTheme = when (themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light, ThemeMode.ItalyBlue -> false
                ThemeMode.Dark, ThemeMode.MambaLime -> true
            }
            BetterMyskodaTheme(themeMode = themeMode) {
                // An in-app override can disagree with the system, so the window chrome —
                // status bar icons and the window background the insets expose — follows
                // the app theme rather than the device setting.
                val view = LocalView.current
                val background = MaterialTheme.colorScheme.surface
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !darkTheme
                    controller.isAppearanceLightNavigationBars = !darkTheme
                    window.setBackgroundDrawable(ColorDrawable(background.toArgb()))
                }
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .imePadding(),
                    color = background,
                ) {
                    CompositionLocalProvider(
                        LocalDistanceUnit provides distanceUnit,
                        LocalAppCurrency provides homeCurrency,
                    ) {
                        BetterMyskodaApp(container, startVin = requestedVin)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedVin = intent.getStringExtra(VehicleWidgetProvider.EXTRA_VIN)
    }
}
