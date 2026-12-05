plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.uobidah.madridtv.radio"
    compileSdk = 34
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // No resources in this module: the screen draws from the kit's tokens. Turning resource processing off keeps
    // the generated R class out of the library jar, which otherwise lands in it twice and fails the bundle step.
    buildFeatures { androidResources = false }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.maxHeapSize = "700m"; it.useJUnit() }
        }
    }
}

dependencies {
    implementation(project(":design-kit"))
    // The player the launcher already ships (browser-player uses the same three artefacts).
    implementation("androidx.media3:media3-exoplayer:1.3.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.3.1")
    implementation("androidx.media3:media3-datasource:1.3.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.5.0")
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "700m"
    System.getenv("AM_RENDER_DIR")?.let { systemProperty("am.renderDir", it) }
}
