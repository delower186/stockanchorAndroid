plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.android") version "2.2.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10" apply false
    id("com.google.devtools.ksp") version "2.3.6" apply false
    // Firebase Analytics config (applied in app/ only when a google-services.json is present)
    id("com.google.gms.google-services") version "4.4.3" apply false
}
