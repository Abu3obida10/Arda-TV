plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.uobidah.madridtv.scorers"
    compileSdk = 34
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests { isIncludeAndroidResources = true } }
}

dependencies {
    implementation(project(":core-contracts"))
    implementation(project(":design-kit"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20231013") // android.jar in unit tests carries org.json as a stub only
    testImplementation("org.robolectric:robolectric:4.13")
}
