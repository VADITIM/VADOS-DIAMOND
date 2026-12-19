plugins {
    alias(libs.plugins.vados.android.library)
}

dependencies {
    implementation(project(":core:design"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)
}
