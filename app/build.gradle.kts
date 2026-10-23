plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.fonte"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.fonte"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        resValue("string", "app_name", "Fonte")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
        // « Fonte démo » : la même app sous un autre identifiant, installée à côté de la
        // vraie. On peut en vider le stockage pour montrer la première ouverture sans
        // toucher à ses propres données.
        create("demo") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".demo"
            resValue("string", "app_name", "Fonte démo")
            matchingFallbacks += listOf("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        resValues = true
    }
}

dependencies {
    implementation(project(":shared"))
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")

    implementation(platform("androidx.compose:compose-bom:2026.08.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
}
