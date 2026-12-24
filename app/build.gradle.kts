// "java" in this file is the project's Java settings, so the digest is named by its import.
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Given by the build on GitHub (.github/workflows/build.yml): the number of the build, which is the app's
// version (every build has a higher one than the build before), and the file that holds our signing key.
// A build made without them is version 1, signed with that machine's own debug key.
val buildNumber = (System.getenv("VERSION_CODE") ?: "").toIntOrNull() ?: 1
val keyFile = System.getenv("KEYSTORE_FILE") ?: ""

// Also given by the build on GitHub: the app's key (the repository's secret APP_KEY, copied from the panel) and
// the fingerprint of our signing certificate (CERT_SHA). The key goes into the app mixed, not as it is: Seal.kt
// undoes the mixing with the same seed. Without them the app asks for the list as before (Seal.kt).
val appKey = (System.getenv("APP_KEY") ?: "").trim().lowercase()
val certSha = (System.getenv("CERT_SHA") ?: "").trim().lowercase().replace(":", "")
fun mixed(k: String): String {
    if (!Regex("^[0-9a-f]{64}$").matches(k)) return ""
    val pad = MessageDigest.getInstance("SHA-256").digest("Hawez HD - Kurdistan".toByteArray(Charsets.UTF_8))
    return (0 until 32).joinToString("") { i -> "%02x".format(k.substring(2 * i, 2 * i + 2).toInt(16) xor (pad[i].toInt() and 0xff)) }
}

android {
    namespace = "com.hawez.iptv"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.hawez.iptv"
        minSdk = 21
        targetSdk = 34
        versionCode = buildNumber
        versionName = "1.$buildNumber"
        buildConfigField("String", "K", "\"${mixed(appKey)}\"")
        buildConfigField("String", "CERT", "\"${if (Regex("^[0-9a-f]{64}$").matches(certSha)) certSha else ""}\"")
    }
    buildFeatures { buildConfig = true }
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
    // Links of other kinds: rtsp:// (cameras, some channels), Smooth Streaming (.ism) and rtmp://.
    implementation("androidx.media3:media3-exoplayer-rtsp:1.3.1")
    implementation("androidx.media3:media3-exoplayer-smoothstreaming:1.3.1")
    implementation("androidx.media3:media3-datasource-rtmp:1.3.1")
    implementation("androidx.media3:media3-ui:1.3.1")
    // FFmpeg, for the sound that Android cannot play by itself (MP2, AC3, E-AC3): built by the workflow into
    // app/libs (build.yml). The player finds it there by itself (SoftDecode.kt); without it the app builds as before.
    if (file("libs/lib-decoder-ffmpeg-release.aar").exists()) {
        implementation(files("libs/lib-decoder-ffmpeg-release.aar"))
        implementation("androidx.media3:media3-decoder:1.3.1")
    }
    implementation("io.coil-kt:coil:2.6.0")
    // Gives Android the list of the app's own code (src/main/baseline-prof.txt), to be made ready beforehand: the app then
    // opens and answers sooner, a day or so after it was installed.
    implementation("androidx.profileinstaller:profileinstaller:1.3.1")
}
