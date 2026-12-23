plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}

tasks.test {
    systemProperty("tokens.path", rootProject.file("../shared/tokens.json").absolutePath)
}

tasks.register<JavaExec>("migrateNotebooks") {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.vaditim.notes.vault.NotebookMigration")
}
