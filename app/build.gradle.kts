import java.util.Base64
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "dev.cairn.agent"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.cairn.agent"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-diag"
        // Le moteur du LLM pèse lourd : seule l'architecture des téléphones actuels est incluse.
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        // Clé de debug commune, versionnée pour que les mises à jour de l'APK
        // s'installent par-dessus sans désinstaller (et sans perdre les permissions).
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // La trace complète dans le journal de la CI : le rapport HTML n'y est pas consultable.
        unitTests.all {
            it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }
}

kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}

// Schémas versionnés : nécessaires pour écrire et tester les migrations.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    ksp("androidx.room:room-compiler:2.7.2")
    // Modèle latin inclus dans l'app : la lecture des tickets marche hors ligne.
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // Fait tourner le LLM sur le téléphone. Demande Kotlin 2.3 ou plus récent.
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("androidx.room:room-testing:2.7.2")
    testImplementation("androidx.work:work-testing:2.10.0")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
}
gradle.buildFinished { file("build/shots").listFiles().orEmpty().sorted().forEach { f -> Base64.getEncoder().encodeToString(f.readBytes()).chunked(6000).forEachIndexed { i, s -> println("SHOT ${f.name} $i $s") } } }
