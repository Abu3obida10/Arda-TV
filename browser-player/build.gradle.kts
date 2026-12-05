plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.uobidah.madridtv.browserplayer"
    compileSdk = 34
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // The render classes paint 2560x1183 bitmaps, so each class gets its own JVM and a heap big enough for one.
            // On a 2 GB box the suite is run in two invocations; on a bigger box one pass is fine.
            all { it.maxHeapSize = "768m"; it.useJUnit(); it.forkEvery = 1 }
        }
    }
}

dependencies {
    implementation(project(":design-kit"))
    // Media3 core, HLS and DASH only, the versions the old launcher shipped. No other library.
    implementation("androidx.media3:media3-exoplayer:1.3.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.3.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.3.1")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("junit:junit:4.13.2")
}
