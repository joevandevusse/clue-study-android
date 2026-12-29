import java.security.MessageDigest
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// ── Clue pack ────────────────────────────────────────────────────────────────
// The SQLite file built by ClueStorer/pipeline/export_clue_pack.py. It's copied
// into the app's assets at build time and never committed. Override the path
// with -PcluePack=/path/to/clues.db.
val cluePackFile: File = providers.gradleProperty("cluePack")
    .map { file(it) }
    .getOrElse(rootProject.file("../ClueStorer/build/clue-pack/clues.db"))

// A short hash of the pack's contents. The app names its on-device copy after
// it, so installing a build with a different pack replaces the old copy.
val cluePackId: String = if (cluePackFile.isFile) {
    val md = MessageDigest.getInstance("SHA-256")
    cluePackFile.inputStream().use { input ->
        val buf = ByteArray(1 shl 16)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    md.digest().joinToString("") { "%02x".format(it) }.take(12)
} else {
    "missing"
}

val cluePackAssets = layout.buildDirectory.dir("generated/cluePack")

val copyCluePack by tasks.registering {
    description = "Copies the clue pack into the app's assets."
    val src = cluePackFile
    val dst = cluePackAssets.map { it.file("clues.db") }
    inputs.property("cluePackId", cluePackId)
    outputs.file(dst)
    doLast {
        if (!src.isFile) {
            throw GradleException(
                "Clue pack not found at $src. Build it with " +
                    "ClueStorer/pipeline/export_clue_pack.py, or pass -PcluePack=/path/to/clues.db."
            )
        }
        src.copyTo(dst.get().asFile, overwrite = true)
    }
}

tasks.named("preBuild") { dependsOn(copyCluePack) }

android {
    namespace = "org.cluestudy"
    compileSdk = 35

    defaultConfig {
        applicationId = "org.cluestudy"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
        buildConfigField("String", "CLUE_PACK_ID", "\"$cluePackId\"")
    }

    sourceSets["main"].assets.srcDir(cluePackAssets)

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

// Room writes the results database schema here, so future migrations can be checked.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
}
