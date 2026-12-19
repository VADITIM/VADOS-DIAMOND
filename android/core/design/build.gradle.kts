plugins {
    alias(libs.plugins.vados.android.library)
}

val bannerArt = tasks.register<Copy>("copyBannerArt") {
    from(rootProject.file("../ios/VadosNotes/Resources/background.txt"))
    into(layout.buildDirectory.dir("generated/banner"))
}

android {
    sourceSets["main"].assets.srcDir(rootProject.file("../shared"))
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/banner"))
}

tasks.named("preBuild") { dependsOn(bannerArt) }

dependencies {
    api(project(":core:vault"))
    api(libs.haze)
}
