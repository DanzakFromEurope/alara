import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val googleDriveClientId: String = localProps.getProperty("GOOGLE_DRIVE_CLIENT_ID", "").trim()
val oneDriveClientId: String = localProps.getProperty("ONEDRIVE_CLIENT_ID", "").trim()
val releaseStoreFilePath: String = localProps.getProperty("RELEASE_STORE_FILE", "").trim()
val releaseStorePassword: String = localProps.getProperty("RELEASE_STORE_PASSWORD", "").trim()
val releaseKeyAlias: String = localProps.getProperty("RELEASE_KEY_ALIAS", "").trim()
val releaseKeyPassword: String = localProps.getProperty("RELEASE_KEY_PASSWORD", "").trim()
val hasReleaseSigning: Boolean = releaseStoreFilePath.isNotEmpty() &&
    file(releaseStoreFilePath).exists() &&
    releaseStorePassword.isNotEmpty() &&
    releaseKeyAlias.isNotEmpty() &&
    releaseKeyPassword.isNotEmpty()
val googleOAuthScheme: String = if (googleDriveClientId.endsWith(".apps.googleusercontent.com")) {
    "com.googleusercontent.apps." + googleDriveClientId.removeSuffix(".apps.googleusercontent.com")
} else {
    "com.alara.app.gdrive"
}

val gitShortSha: String = providers.exec {
    commandLine("git", "rev-parse", "--short", "HEAD")
}.standardOutput.asText.map { it.trim() }.orElse("dev").get()

android {
    namespace = "com.alara.app"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()

    defaultConfig {
        applicationId = "cc.cybercake.alara"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 14
        versionName = "1.0.4"
        buildConfigField("String", "GOOGLE_DRIVE_CLIENT_ID", "\"$googleDriveClientId\"")
        buildConfigField("String", "GOOGLE_OAUTH_SCHEME", "\"$googleOAuthScheme\"")
        buildConfigField("String", "ONEDRIVE_CLIENT_ID", "\"$oneDriveClientId\"")
        manifestPlaceholders["googleOAuthScheme"] = googleOAuthScheme
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFilePath)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            versionNameSuffix = " ($gitShortSha)"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    kotlin {
        jvmToolchain(17)
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":core:network"))
    implementation(project(":core:storage"))
    implementation(project(":core:data"))
    implementation(project(":core:ui"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:garage"))
    implementation(project(":feature:vehicle"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.osmdroid.android)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.tooling.preview)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.app.update.ktx)

    testImplementation(libs.junit)
}
