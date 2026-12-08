plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Given by the build on GitHub (.github/workflows/build.yml): the number of the build, which is the app's
// version (every build has a higher one than the build before), and the file that holds our signing key.
// A build made without them is version 1, signed with that machine's own debug key.
val buildNumber = (System.getenv("VERSION_CODE") ?: "").toIntOrNull() ?: 1
val keyFile = System.getenv("KEYSTORE_FILE") ?: ""

android {
    namespace = "com.hawez.iptv"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.hawez.iptv"
        minSdk = 21
        targetSdk = 34
        versionCode = buildNumber
        versionName = "1.$buildNumber"
    }
    // Every version is signed with the same key, so that a new one installs over the one before it.
    signingConfigs {
        if (keyFile.isNotEmpty()) {
            create("hawez") {
                storeFile = file(keyFile)
                storeType = "pkcs12"
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = "hawez"
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }
    buildTypes {
        getByName("debug") {
            if (keyFile.isNotEmpty()) signingConfig = signingConfigs.getByName("hawez")
            // The build that is handed out is this one. It is not open to a debugger: with one, the files
            // the app keeps (the channel list among them) could be read over adb.
            isDebuggable = false
        }
    }
    // A build that is not open to a debugger would be put through lint first; ours is built as before.
    lint { checkReleaseBuilds = false }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.media3:media3-exoplayer:1.3.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.3.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.3.1")
    implementation("androidx.media3:media3-ui:1.3.1")
    implementation("io.coil-kt:coil:2.6.0")
}
