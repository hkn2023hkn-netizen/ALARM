plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.hkn.alarm"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.hkn.alarm"
        minSdk = 26
        targetSdk = 34
        versionCode = 5
        versionName = "1.4"
    }
    signingConfigs {
        create("hkn") {
            storeFile = file("alarm.jks")
            storePassword = "hkn12345"
            keyAlias = "alarm"
            keyPassword = "hkn12345"
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("hkn")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
