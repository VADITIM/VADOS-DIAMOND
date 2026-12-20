plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val appVersion = rootProject.file("../VERSION").readText().trim()
val versionParts = appVersion.split('.').map { it.toInt() }

val signingFromEnvironment = System.getenv("DIAMOND_KEYSTORE")?.takeIf { it.isNotBlank() }?.let(::file)
val signingStore = signingFromEnvironment ?: rootProject.file("signing/diamond.keystore").takeIf { it.exists() }
val signingSecret = if (signingFromEnvironment != null) "android" else "diamond-signing"
val signingAlias = if (signingFromEnvironment != null) "androiddebugkey" else "diamond"

android {
    namespace = "com.vaditim.notes"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.vaditim.notes"
        minSdk = 30
        targetSdk = 36
        versionCode = versionParts[0] * 10000 + versionParts[1] * 100 + versionParts[2]
        versionName = appVersion
    }

    signingConfigs {
        if (signingStore != null) {
            create("diamond") {
                storeFile = signingStore
                storePassword = System.getenv("DIAMOND_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() } ?: signingSecret
                keyAlias = System.getenv("DIAMOND_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: signingAlias
                keyPassword = System.getenv("DIAMOND_KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: System.getenv("DIAMOND_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() } ?: signingSecret
            }
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("diamond")?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("diamond") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core:vault"))
    implementation(project(":core:design"))
    implementation(project(":core:ui"))
    implementation(project(":feature:explorer"))
    implementation(project(":feature:markdown"))
    implementation(project(":feature:canvas"))
    implementation(project(":feature:graph"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
