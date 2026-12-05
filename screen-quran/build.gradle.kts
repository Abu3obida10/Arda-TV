plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.uobidah.madridtv.quran"
    compileSdk = 34
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    // The tafsir is opened by byte offset per verse. Deflated, a seek decompresses everything up to that offset, which is
    // the wrong trade on a 1 GB TV. Stored, the same seek is a real seek.
    androidResources { noCompress.add("json") }
}

dependencies {
    implementation(project(":core-contracts"))
    implementation(project(":design-kit"))
    implementation("androidx.media3:media3-exoplayer:1.3.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.5.0")
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "700m"   // the harness box has 2 GB: leave room for the Gradle daemon
    // Run ONE test class per JVM here: --tests "*QuranRenderTest*" and so on, one invocation each. This module draws
    // frames up to 2560x1183 for every state, and the whole module in a single test JVM is killed on a 2 GB box with
    // "Process 'Gradle Test Executor 1' finished with non-zero exit value 137" - an out-of-memory kill, not a test
    // failure. Per class, every class fits. Kill a resident Kotlin compile daemon before the run for the same reason:
    // pkill -f KotlinCompileDaemon. Measured on the harness box on 2026-12-05, screen-quran at 2d61c87 + 0025.
    System.getenv("AM_ARABIC_FONT")?.let { systemProperty("am.arabicFont", it) }
    System.getenv("AM_RENDER_DIR")?.let { systemProperty("am.renderDir", it) }
}
