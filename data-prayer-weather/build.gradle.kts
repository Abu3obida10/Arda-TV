plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.uobidah.madridtv.dataprayerweather"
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
    sourceSets.getByName("test").resources.srcDir("src/test/resources")
}

dependencies {
    implementation(project(":core-contracts"))
    testImplementation("junit:junit:4.13.2")
    // The JVM unit-test classpath has only android.jar stubs for org.json; the real implementation goes first.
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.13")
}
