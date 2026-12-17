plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "vn.langxeko.servermanager"
    compileSdk = 35

    defaultConfig {
        applicationId = "vn.langxeko.servermanager"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
}
