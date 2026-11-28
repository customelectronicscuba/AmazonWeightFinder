plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.cec.amazonweightfinder"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cec.amazonweightfinder"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
}

dependencies {
    implementation("org.jsoup:jsoup:1.18.3")
}
