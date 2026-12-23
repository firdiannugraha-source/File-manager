plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.firdian.winfilemanager"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.firdian.winfilemanager"
        minSdk = 26
        targetSdk = 34
        // Otomatis naik tiap build GitHub Actions (1, 2, 3, dst.)
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        // Sinkronkan versionName dengan tag rilis GitHub (mis. v1.1.4 -> 1.1.4)
        val rawRef = System.getenv("GITHUB_REF_NAME")?.trim().orEmpty()
        val tagVersion = if ((rawRef.startsWith("v") || rawRef.startsWith("V")) && rawRef.length > 1 && rawRef[1].isDigit()) {
            rawRef.substring(1)
        } else null
        versionName = tagVersion ?: "1.0.${versionCode}"
    }

    signingConfigs {
        create("release") {
            val keystoreFile = file("${rootDir}/keystore.jks")
            if (keystoreFile.exists() && keystoreFile.length() > 0L) {
                storeFile = keystoreFile
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            val keystoreFile = file("${rootDir}/keystore.jks")
            if (keystoreFile.exists() && keystoreFile.length() > 0L) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        getByName("release") {
            isDebuggable = false
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val keystoreFile = file("${rootDir}/keystore.jks")
            if (keystoreFile.exists() && keystoreFile.length() > 0L) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("net.lingala.zip4j:zip4j:2.11.5")

    // Library untuk ekstrak .7z, .tar, .gz, .rar
    implementation("org.apache.commons:commons-compress:1.26.2")
    implementation("org.tukaani:xz:1.9")
    implementation("com.github.junrar:junrar:7.5.5")
    implementation("com.caverock:androidsvg-aar:1.4")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("com.google.android.gms:play-services-auth:21.2.0")
}
