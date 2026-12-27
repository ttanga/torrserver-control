plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.ttanga.torrservercontrol"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.ttanga.torrservercontrol"
        minSdk = 26
        targetSdk = 35
        val releaseVersion = providers.gradleProperty("appVersion").orElse("0.2.0").get()
        val versionParts = releaseVersion.split(".").map { it.toInt() }
        require(versionParts.size == 3 && versionParts.all { it >= 0 }) {
            "appVersion must use MAJOR.MINOR.PATCH, for example 1.0.0"
        }
        require(versionParts[1] <= 999 && versionParts[2] <= 999) {
            "MINOR and PATCH components must not exceed 999"
        }
        versionCode = versionParts[0] * 1_000_000 + versionParts[1] * 1_000 + versionParts[2] + 1
        versionName = releaseVersion
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // Temporary CI signing. Configure a persistent private key before distributing upgrades.
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}
dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
