plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.20"
}
android {
    namespace = "com.karrarai.companion"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.karrarai.companion"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
}
