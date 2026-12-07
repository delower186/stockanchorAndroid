import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Release signing: keep the keystore and its passwords OUT of git, in keystore.properties (project root):
//   storeFile=/home/you/keys/stockanchor-upload.jks
//   storePassword=...
//   keyAlias=upload
//   keyPassword=...
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// Firebase Analytics needs google-services.json from your Firebase project (never committed with made-up values):
//   app/google-services.json        production project (release builds)
//   app/src/debug/google-services.json  optional separate test project, so debug events never reach production data
// Without it the app builds and runs normally and sends no analytics.
// Not for -PsideBySide=true test installs: their package (.test) isn't registered in Firebase, and their events
// must not reach the real project anyway.
if ((file("google-services.json").exists() || file("src/debug/google-services.json").exists()) && findProperty("sideBySide") != "true") {
    apply(plugin = "com.google.gms.google-services")
}

// AdMob IDs. Debug builds always use Google's test IDs (never live ads while testing). For release, put the real IDs
// in ~/.gradle/gradle.properties or pass -P (see ADS_ANALYTICS_SETUP.md):
//   ADMOB_APP_ID=ca-app-pub-…~…  ADMOB_BANNER_ID=ca-app-pub-…/…  ADMOB_INTERSTITIAL_ID=ca-app-pub-…/…
// A release build without an ad unit ID shows no ads of that kind; without any, it never starts the ads SDK.
val admobTestPublisher = "3940256099942544"
val admobTestAppId = "ca-app-pub-$admobTestPublisher~3347511713"
val admobTestBannerId = "ca-app-pub-$admobTestPublisher/9214589741"
val admobTestInterstitialId = "ca-app-pub-$admobTestPublisher/1033173712"
val admobAppIdProperty = (findProperty("ADMOB_APP_ID") as String?).orEmpty()
val admobBannerId = (findProperty("ADMOB_BANNER_ID") as String?).orEmpty()
val admobInterstitialId = (findProperty("ADMOB_INTERSTITIAL_ID") as String?).orEmpty()
// The manifest always needs an app ID; Google's test one is harmless while no ad unit is configured (no SDK start).
val admobAppId = admobAppIdProperty.ifEmpty { admobTestAppId }
check(admobBannerId.isEmpty() && admobInterstitialId.isEmpty() || admobAppIdProperty.isNotEmpty()) {
    "An AdMob ad unit ID is set but ADMOB_APP_ID isn't: real ad units need their real AdMob app ID."
}
// Release builds can't ship Google's test IDs by accident (-PallowTestAdsInRelease=true for a deliberate test build).
check(findProperty("allowTestAdsInRelease") == "true" || listOf(admobAppIdProperty, admobBannerId, admobInterstitialId).none { admobTestPublisher in it }) {
    "ADMOB_* properties contain Google's test IDs. Use your own AdMob IDs (or -PallowTestAdsInRelease=true for a test build)."
}

android {
    namespace = "com.sandalia.stockanchor"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.sandalia.stockanchor"
        minSdk = 26
        targetSdk = 37
        // Bump versionCode on every Play upload
        versionCode = 11
        versionName = "v1.1.1"

        // Base URL of the Laravel API (must end with /api/). 10.0.2.2 = host machine from the emulator.
        buildConfigField("String", "API_BASE_URL", "\"http://10.0.2.2:8000/api/\"")
        // Google Play subscription product and its base plans (Play Console → Monetize → Subscriptions).
        buildConfigField("String", "SUBSCRIPTION_PRODUCT_ID", "\"sa_premium\"")
        buildConfigField("String", "PLAN_MONTHLY", "\"monthly\"")
        buildConfigField("String", "PLAN_YEARLY", "\"yearly\"")
        // Developer-determined offer on both base plans (Play Console → the base plan → Add offer), free for P1M.
        buildConfigField("String", "TRIAL_OFFER_ID", "\"free-trial-1-month\"")
        // Company web panel opened from More → "Open web panel" (Premium only)
        buildConfigField("String", "WEB_PANEL_URL", "\"https://stockanchor.sandalia.bd\"")
        // One-time Play product that removes ads for good (Play Console → Monetize → In-app products).
        // Must match GOOGLE_PLAY_REMOVE_ADS_ID on the server.
        buildConfigField("String", "REMOVE_ADS_PRODUCT_ID", "\"remove_ads\"")
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // -PsideBySide=true: installs next to the Play Store app (own package and data), e.g. on a real phone.
            if (findProperty("sideBySide") == "true") applicationIdSuffix = ".test"
            // Lets you test Premium without Play Billing against an API running SUBSCRIPTION_VERIFY_MODE=fake.
            buildConfigField("boolean", "ALLOW_TEST_PURCHASES", "true")
            // Settings → Cloud server lets developers point the app at another API
            buildConfigField("boolean", "ALLOW_SERVER_OVERRIDE", "true")
            // Plain http to the local dev server (10.0.2.2:8000)
            manifestPlaceholders["usesCleartextTraffic"] = "true"
            manifestPlaceholders["admobAppId"] = admobTestAppId
            buildConfigField("String", "ADMOB_BANNER_ID", "\"$admobTestBannerId\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"$admobTestInterstitialId\"")
            // Debug builds send analytics only when built with -PanalyticsInDebug=true (for DebugView checks)
            buildConfigField("boolean", "ANALYTICS_ENABLED", (findProperty("analyticsInDebug") == "true").toString())
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Our cloud. Fixed in the app: customers never see or change it.
            buildConfigField("String", "API_BASE_URL", "\"https://stockanchor.sandalia.bd/api/\"")
            buildConfigField("boolean", "ALLOW_TEST_PURCHASES", "false")
            buildConfigField("boolean", "ALLOW_SERVER_OVERRIDE", "false")
            manifestPlaceholders["usesCleartextTraffic"] = "false"
            manifestPlaceholders["admobAppId"] = admobAppId
            buildConfigField("String", "ADMOB_BANNER_ID", "\"$admobBannerId\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"$admobInterstitialId\"")
            buildConfigField("boolean", "ANALYTICS_ENABLED", "true")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
        )
    }
    // The in-app language picker (Settings → Language) needs every language inside the installed app,
    // so Play must not split the bundle by language.
    bundle {
        language {
            enableSplit = false
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.01.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.core:core-splashscreen:1.2.0")
    // Play Services pulls in an old Fragment that breaks registerForActivityResult (permission prompt)
    implementation("androidx.fragment:fragment-ktx:1.8.5")

    // Room (Basic local database + Premium offline cache). 2.7+ is required by KSP2 (KSP 2.3+).
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    ksp("androidx.room:room-compiler:2.7.2")

    // Cloud API
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // Background work (low stock alerts)
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // Subscriptions
    implementation("com.android.billingclient:billing-ktx:8.3.0")

    // Banner ads for Basic users who haven't bought Remove Ads, with Google's consent form (GDPR/TCF)
    implementation("com.google.android.gms:play-services-ads:24.4.0")
    implementation("com.google.android.ump:user-messaging-platform:3.2.0")

    // Firebase Analytics (active only with google-services.json and consent; see the top of this file)
    implementation(platform("com.google.firebase:firebase-bom:34.0.0"))
    implementation("com.google.firebase:firebase-analytics")

    // Unit tests for money, payment status and currency rules (./gradlew testDebugUnitTest)
    testImplementation("junit:junit:4.13.2")

    // Barcode scanning (Google code scanner, no camera permission needed)
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
}
