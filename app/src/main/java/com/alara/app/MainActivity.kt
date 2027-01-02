package com.alara.app

import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.alara.app.data.UpdateChecker
import com.alara.app.navigation.AlaraApp
import com.alara.app.widget.VehicleWidgetProvider
import com.alara.core.model.AppCurrency
import com.alara.core.model.DistanceUnit
import com.alara.core.model.ThemeMode
import com.alara.core.ui.theme.AlaraTheme
import com.alara.core.ui.theme.LocalAppCurrency
import com.alara.core.ui.theme.LocalDistanceUnit
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability

class MainActivity : ComponentActivity() {

    /** VIN requested by a widget card tap; consumed by the nav host as its start car. */
    private var requestedVin by mutableStateOf<String?>(null)
    private var pendingWidgetAction by mutableStateOf<String?>(null)

    private var playUpdateManager: AppUpdateManager? = null

    /** Result of the flexible in-app update flow (cancel = nothing to do). */
    private val playUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { }

    private val playInstallListener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) {
            UpdateChecker.onPlayUpdateDownloaded()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestedVin = intent?.getStringExtra(VehicleWidgetProvider.EXTRA_VIN)
        pendingWidgetAction = intent?.getStringExtra(VehicleWidgetProvider.EXTRA_WIDGET_ACTION)
        val container = (application as AlaraApplication).container
        handleOAuthIntent(intent, container)
        UpdateChecker.init(applicationContext)
        checkForUpdates()
        setContent {
            val themeMode by container.vehicleRepository.themeMode
                .collectAsStateWithLifecycle(initialValue = container.initialThemeMode)
            val distanceUnit by container.vehicleRepository.distanceUnit
                .collectAsStateWithLifecycle(initialValue = DistanceUnit.Metric)
            val homeCurrency by container.vehicleRepository.homeCurrency
                .collectAsStateWithLifecycle(initialValue = AppCurrency.EUR)
            val playUpdateDownloaded by UpdateChecker.playUpdateDownloaded
                .collectAsStateWithLifecycle(initialValue = false)
            val darkTheme = when (themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light, ThemeMode.ItalyBlue -> false
                ThemeMode.Dark, ThemeMode.MambaLime -> true
            }
            AlaraTheme(themeMode = themeMode) {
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
                        Box(Modifier.fillMaxSize()) {
                            AlaraApp(
                                container = container,
                                startVin = requestedVin,
                                pendingWidgetAction = pendingWidgetAction,
                                onWidgetActionConsumed = { pendingWidgetAction = null },
                            )
                            if (playUpdateDownloaded) {
                                AlertDialog(
                                    onDismissRequest = { UpdateChecker.dismissPlayUpdatePrompt() },
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                                    textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    shape = RoundedCornerShape(24.dp),
                                    title = { Text("Update downloaded") },
                                    text = {
                                        Text(
                                            "A new version of Alara has been downloaded and is ready to install.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    },
                                    confirmButton = {
                                        TextButton(
                                            onClick = {
                                                UpdateChecker.dismissPlayUpdatePrompt()
                                                runCatching { playUpdateManager?.completeUpdate() }
                                            },
                                        ) {
                                            Text("Restart to install")
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { UpdateChecker.dismissPlayUpdatePrompt() }) {
                                            Text("Later")
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedVin = intent.getStringExtra(VehicleWidgetProvider.EXTRA_VIN)
        intent.getStringExtra(VehicleWidgetProvider.EXTRA_WIDGET_ACTION)?.let {
            pendingWidgetAction = it
        }
        handleOAuthIntent(intent, (application as AlaraApplication).container)
    }

    override fun onDestroy() {
        runCatching { playUpdateManager?.unregisterListener(playInstallListener) }
        super.onDestroy()
    }

    /**
     * Update checks on launch, wrapped so they can never crash the app (devices without
     * Play Services, restricted PackageManager, offline, ...):
     * - Google Play installs get the flexible in-app update flow.
     * - Sideloaded (GitHub APK) installs get a once-per-day background release check.
     */
    private fun checkForUpdates() {
        try {
            val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                packageManager.getInstallSourceInfo(packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                packageManager.getInstallerPackageName(packageName)
            }
            if (installer == "com.android.vending") {
                checkPlayInAppUpdate()
            } else {
                UpdateChecker.maybeCheckGithub(applicationContext, lifecycleScope)
            }
        } catch (t: Throwable) {
            // Update checks are best-effort only.
        }
    }

    private fun checkPlayInAppUpdate() {
        try {
            val manager = AppUpdateManagerFactory.create(this)
            playUpdateManager = manager
            manager.registerListener(playInstallListener)
            manager.appUpdateInfo.addOnSuccessListener { info ->
                if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                    info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
                ) {
                    runCatching {
                        manager.startUpdateFlowForResult(
                            info,
                            playUpdateLauncher,
                            AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build(),
                        )
                    }
                }
            }
        } catch (t: Throwable) {
            // Play Services unavailable — ignore.
        }
    }

    private fun handleOAuthIntent(intent: Intent?, container: AppContainer) {
        val data = intent?.data ?: return
        when {
            data.scheme == BuildConfig.GOOGLE_OAUTH_SCHEME && data.path == "/oauth2redirect" -> {
                lifecycleScope.launch {
                    container.cloudSyncManager.completeGoogleDriveAuth(data)
                }
            }
            data.scheme == "com.alara.app" && data.host == "auth" && data.path == "/onedrive" -> {
                lifecycleScope.launch {
                    container.cloudSyncManager.completeOneDriveAuth(data)
                }
            }
        }
    }
}
