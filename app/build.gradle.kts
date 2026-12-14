import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

/**
 * Release signing is read from environment variables (CI) or ~/.gradle/gradle.properties.
 * Nothing secret is committed. When the values are missing the release APK is built unsigned.
 */
fun secret(name: String): String? =
    System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: (project.findProperty(name) as String?)?.takeIf { it.isNotBlank() }

val releaseKeystore = secret("LGBLACK_KEYSTORE_FILE")

// ---------------------------------------------------------------------------------------------
// sherpa-onnx native library (offline speech recognition).
// The prebuilt Android JNI library is downloaded at build time from the official HuggingFace
// mirror, verified against a pinned SHA-256, and only arm64-v8a is packaged (Galaxy Tab S9 Ultra).
// The Kotlin bindings in src/main/java/com/k2fsa/sherpa/onnx are copied from the SAME version.
// ---------------------------------------------------------------------------------------------
val sherpaVersion = "1.12.21"
val sherpaUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-libs/resolve/main/" +
    "$sherpaVersion/sherpa-onnx-v$sherpaVersion-android-static-link-onnxruntime.tar.bz2"
val sherpaSha256 = "bcac3714ba9520b97553504ef540adcd582fcf3fc83e27445d76ccbed15fc4aa"
val sherpaArchive = File(gradle.gradleUserHomeDir, "caches/lgblack/sherpa-onnx-v$sherpaVersion-android.tar.bz2")
val sherpaJniDir = layout.buildDirectory.dir("sherpa-onnx/jniLibs")

fun sha256Of(f: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    f.inputStream().use { input ->
        val buf = ByteArray(1 shl 16)
        while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

val downloadSherpaOnnx by tasks.registering {
    description = "Downloads and verifies the sherpa-onnx Android JNI library."
    outputs.file(sherpaArchive)
    doLast {
        if (sherpaArchive.isFile && sha256Of(sherpaArchive) == sherpaSha256) return@doLast
        sherpaArchive.parentFile.mkdirs()
        val tmp = File(sherpaArchive.path + ".part")
        logger.lifecycle("Downloading sherpa-onnx $sherpaVersion native library…")
        var lastError: Exception? = null
        for (attempt in 1..4) {
            try {
                val conn = URI(sherpaUrl).toURL().openConnection() as HttpURLConnection
                conn.connectTimeout = 30_000; conn.readTimeout = 60_000; conn.instanceFollowRedirects = true
                conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                lastError = null; break
            } catch (e: Exception) {
                lastError = e; logger.warn("Download attempt $attempt failed: ${e.message}"); Thread.sleep(3000L * attempt)
            }
        }
        lastError?.let { throw GradleException("Could not download $sherpaUrl", it) }
        val actual = sha256Of(tmp)
        if (actual != sherpaSha256) { tmp.delete(); throw GradleException("sherpa-onnx checksum mismatch: $actual") }
        tmp.renameTo(sherpaArchive)
    }
}

val extractSherpaOnnx by tasks.registering(Copy::class) {
    dependsOn(downloadSherpaOnnx)
    from(tarTree(resources.bzip2(sherpaArchive))) {
        include("jniLibs/arm64-v8a/*.so")
        eachFile { path = path.removePrefix("jniLibs/") }
        includeEmptyDirs = false
    }
    into(sherpaJniDir)
}

android {
    namespace = "com.lgblack.translate"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lgblack.translate"
        minSdk = 34 // Android 14+ (Galaxy Tab S9 Ultra ships Android 13 → upgradable to 14/15)
        targetSdk = 35
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1)
        versionName = "0.7.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            // Galaxy Tab S9 Ultra (Snapdragon 8 Gen 2) is arm64; other ABIs would only add size.
            abiFilters += "arm64-v8a"
        }
    }

    sourceSets["main"].jniLibs.srcDir(sherpaJniDir)

    signingConfigs {
        // Fixed, public debug key so CI debug APKs update in place (see app/signing/README.md).
        getByName("debug") {
            storeFile = file("signing/lgblack-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = secret("LGBLACK_KEYSTORE_PASSWORD")
                keyAlias = secret("LGBLACK_KEY_ALIAS")
                keyPassword = secret("LGBLACK_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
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
        buildConfig = true
    }
    lint {
        // arm64-only on purpose (target device: Galaxy Tab S9 Ultra); not a ChromeOS app.
        disable += "ChromeOsAbiSupport"
    }
    testOptions {
        // Lets JVM unit tests run code that logs via android.util.Log (calls become no-ops).
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.mlkit.translate)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    // Real org.json for JVM tests (android.jar only has stubs).
    testImplementation(libs.org.json)
}

tasks.named("preBuild") { dependsOn(extractSherpaOnnx) }
