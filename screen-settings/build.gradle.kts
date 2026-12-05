plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.uobidah.madridtv.screensettings"
    compileSdk = 34
    defaultConfig { minSdk = 26 }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":design-kit"))
    // Test-only: the prayer sounds picker is a finished module the host hands in as a panel, so the only way to check it
    // inside the panel's own box is to build the real one here. Nothing of this reaches the shipped module.
    testImplementation(project(":screen-prayer"))
    testImplementation(project(":data-prayer-weather"))
    testImplementation(project(":core-contracts"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
}
