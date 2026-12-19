plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val debugKeystorePath: String? = System.getenv("DEBUG_KEYSTORE_FILE")

android {
    namespace = "io.github.irantsr.aether"
    compileSdk = 34

    defaultConfig {
        applicationId = "io.github.irantsr.aether"
        minSdk = 29
        targetSdk = 34
        versionCode = 7
        versionName = "tgir0-52e295c-app7"
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        getByName("debug") {
            if (debugKeystorePath != null) {
                storeFile = file(debugKeystorePath)
                storePassword = "aether-android-debug"
                keyAlias = "aetherdebug"
                keyPassword = "aether-android-debug"
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
        release {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { jniLibs { useLegacyPackaging = true } }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation(files("libs/hev-socks5-tunnel.aar"))
    implementation("com.google.android.material:material:1.12.0")
}
