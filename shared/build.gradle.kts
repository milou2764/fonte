import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi

plugins {
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
}

/**
 * Tout Fonte vit ici : données, calculs, écrans Compose. Android et iOS n'apportent
 * que leurs implémentations « actual » (base, notifications, partage…).
 */
kotlin {
    androidLibrary {
        namespace = "com.fonte.shared"
        compileSdk {
            version = release(37) { minorApiLevel = 1 }
        }
        minSdk = 26
        // L'icône de notification est une ressource Android classique.
        androidResources.enable = true
        withHostTestBuilder {}.configure {}
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation("org.jetbrains.compose.ui:ui-backhandler:1.12.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
            implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.8.0")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
            implementation("io.ktor:ktor-client-core:3.5.2")
            implementation("androidx.sqlite:sqlite:2.7.1")
            implementation("androidx.sqlite:sqlite-bundled:2.7.1")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        androidMain.dependencies {
            implementation("androidx.core:core-ktx:1.17.0")
            implementation("androidx.activity:activity-compose:1.12.4")
            implementation("io.ktor:ktor-client-okhttp:3.5.2")
            implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
        }
        // Les tests de la base tournent sur la JVM du Mac : il leur faut le SQLite natif
        // de la JVM, pas celui d'Android.
        getByName("androidHostTest").dependencies {
            implementation("androidx.sqlite:sqlite-bundled-jvm:2.7.1")
        }
        iosMain.dependencies {
            implementation("io.ktor:ktor-client-darwin:3.5.2")
        }
    }
}

compose.resources {
    packageOfResClass = "com.fonte.res"
    publicResClass = true
}
