plugins {
    id("com.android.application")
}

android {
    namespace = "sk.sochan.control705"
    compileSdk = 36

    defaultConfig {
        applicationId = "sk.sochan.control705"
        minSdk = 29
        targetSdk = 36
        versionCode = 14
        versionName = "1.1.0"
        // ONNX Runtime's native library is ~36 MB per ABI; 64-bit ARM covers current phones
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        create("release") {
            // Outside the project, never committed: KEYSTORE, KEY_ALIAS, KEY_PASS
            storeFile = System.getenv("KEYSTORE")?.let { file(it) }
            storePassword = System.getenv("KEY_PASS")
            keyAlias = System.getenv("KEY_ALIAS") ?: "matej"
            keyPassword = System.getenv("KEY_PASS")
        }
    }

    buildTypes {
        debug {
            // For the x86_64 emulator: ONNX Runtime crashes under its ARM translation
            ndk {
                abiFilters += "x86_64"
            }
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        // BuildConfig.VERSION_NAME in reports and logs
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// The APK says what it is: 705-Control-1.0-arm64-release.apk (only arm64 native code is packaged)
base {
    archivesName = "705-Control-${android.defaultConfig.versionName}-arm64"
}

dependencies {
    // Voice detection (Silero VAD model); MIT. Tests use the desktop build of the same Java API.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.32.0")
    testImplementation("junit:junit:4.13.2")
}
