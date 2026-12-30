import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

android {
    namespace = "app.hued"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.hued"
        // 24, not lower: Play's automatic protection refuses bundles below Android 7.0.
        minSdk = 24
        targetSdk = 36
        versionCode = 11
        versionName = "1.2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            // Only wire up release signing when keystore.properties is present. Without this guard,
            // file("") throws "Cannot convert '' to File" at configuration time and blocks every build
            // (including debug) on machines/CI without the release keystore.
            if (keystorePropertiesFile.exists()) {
                storeFile = file(keystoreProperties.getProperty("storeFile", ""))
                storePassword = keystoreProperties.getProperty("storePassword", "")
                keyAlias = keystoreProperties.getProperty("keyAlias", "")
                keyPassword = keystoreProperties.getProperty("keyPassword", "")
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("Boolean", "SHOW_DEV_TOOLS", "true")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Sign only when a release keystore is configured; otherwise build an unsigned bundle
            // (keeps CI / keyless machines from hard-failing at the signing step).
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            buildConfigField("Boolean", "SHOW_DEV_TOOLS", "false")
        }
    }

    compileOptions {
        // java.time is API 26+, but minSdk is 24. Without desugaring, every LocalDate/Duration call
        // — DateUtils, the ViewModel, the processing service, the widget — throws
        // NoClassDefFoundError on Android 7.0/7.1, so the app cannot start at all there.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    room {
        schemaDirectory("$projectDir/schemas")
    }

    testOptions {
        unitTests {
            // junit-jupiter was on the test classpath but Gradle still ran the JUnit 4 runner, so
            // every JUnit 5 test was silently skipped — `test` reported success having executed
            // nothing. Without this the unit tests below do not run.
            all { it.useJUnitPlatform() }
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    // Compose BOM
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.animation)
    implementation(libs.compose.foundation)
    debugImplementation(libs.compose.ui.tooling)

    // Core
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // WorkManager
    implementation(libs.work.runtime.ktx)
    implementation(libs.hilt.work)
    ksp(libs.hilt.work.compiler)

    // Coil — thumbnails of the photos behind a colour
    implementation(libs.coil.compose)

    // Glance (Widget)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)

    // DataStore
    implementation(libs.datastore.preferences)

    // Palette API
    implementation(libs.palette)

    // Capture dates of photos read through a granted folder. The platform class of the same
    // name is not kept up to date on older Android versions.
    implementation(libs.exifinterface)

    // Kotlin Serialization
    implementation(libs.kotlinx.serialization.json)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // Testing
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
    // Robolectric was declared here but cannot run under the JUnit 5 platform without a separate
    // extension, so it was dead weight on the test classpath. Anything needing real Android
    // framework classes (Color, Palette, SQLite) lives in androidTest instead.
    androidTestImplementation(composeBom)
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    androidTestImplementation(libs.benchmark.macro.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // room-testing was declared for unit tests only, so MigrationTestHelper — which needs a real
    // device/emulator SQLite — had no way to run.
    androidTestImplementation(libs.room.testing)
}
