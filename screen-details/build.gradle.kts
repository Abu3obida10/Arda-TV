plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.uobidah.madridtv.screendetails"
    compileSdk = 34
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.useJUnit() } } }

    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":core-contracts"))
    implementation(project(":design-kit"))
    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.12.2")
    testImplementation("org.json:json:20240303")
    testImplementation("androidx.test:core:1.5.0")
}
