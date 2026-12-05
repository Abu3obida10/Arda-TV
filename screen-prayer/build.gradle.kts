plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.uobidah.madridtv.screenprayer"
    compileSdk = 34
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests.all { it.useJUnit() }
        unitTests { isIncludeAndroidResources = true }
    }
}

dependencies {
    // api, not implementation: the panel's constructor and the settings it edits are these modules' own types.
    api(project(":core-contracts"))
    api(project(":data-prayer-weather"))
    api(project(":design-kit"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
}
