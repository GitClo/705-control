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
        versionCode = 10
        versionName = "0.9"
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
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
