plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.uobidah.madridtv"
    compileSdk = 34
    buildFeatures { buildConfig = true }
    testOptions { unitTests { isIncludeAndroidResources = true } }

    defaultConfig {
        applicationId = "com.uobidah.madridtv"
        minSdk = 26
        targetSdk = 34
        // One place to bump per cut: version.properties. Both APKs so far were versionCode 1.
        val versionLines = rootProject.file("version.properties").takeIf { it.isFile }?.readLines().orEmpty()
        fun vp(key: String): String? = versionLines.firstOrNull { it.startsWith(key + "=") }?.substringAfter("=")?.trim()
        versionCode = vp("versionCode")?.toIntOrNull() ?: 1
        versionName = vp("versionName") ?: "3.0.0-alpha"
    }

    signingConfigs {
        // One alpha key for this applicationId, committed in the private repo, so every box and CI sign the same
        // and an update never fails on a signature mismatch. Alpha key, not a production one.
        create("alpha") {
            val f = rootProject.file("keystore/arda-alpha.jks")
            if (f.isFile) {
                storeFile = f
                storePassword = "arda-alpha-2026"
                keyAlias = "arda"
                keyPassword = "arda-alpha-2026"
            }
        }
        // The keystore never lives in the repo: CI decodes it from a secret and passes the passwords as env vars.
        create("release") {
            val storePath = providers.gradleProperty("novaReleaseStore").getOrNull()
            if (storePath != null && file(storePath).isFile) {
                storeFile = file(storePath)
                keyAlias = providers.gradleProperty("novaReleaseAlias").get()
                storePassword = System.getenv("NOVA_STORE_PASSWORD") ?: ""
                keyPassword = System.getenv("NOVA_KEY_PASSWORD") ?: ""
            }
        }
    }
    buildTypes {
        debug {
            signingConfigs.getByName("alpha").takeIf { it.storeFile != null }?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfigs.getByName("alpha").takeIf { it.storeFile != null }?.let { signingConfig = it }
                ?: signingConfigs.getByName("release").takeIf { it.storeFile != null }?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    androidResources { noCompress.add("json") }
}

dependencies {
    implementation(project(":design-kit"))
    implementation(project(":core-contracts"))
    implementation(project(":data-feed"))
    implementation(project(":screen-home"))
    implementation(project(":screen-hisn"))
    implementation(project(":screen-quran"))
    implementation(project(":iptv-subscription"))
    implementation(project(":island"))
    implementation(project(":data-prayer-weather"))
    implementation(project(":screen-settings"))
    implementation(project(":screen-allmatches"))
    implementation(project(":screen-details"))
    implementation(project(":screen-prayer"))
    implementation(project(":screen-radio"))
    implementation(project(":tv-input"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
}
