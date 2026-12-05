import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Set when the alpha signing material resolved; read by the guard after the android block.
var alphaSigningReady = false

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

    // Signing material never lives in the repo. The keystore sits outside the tree and its passwords come from
    // local.properties (gitignored) or from the environment, so a clone has neither. Debug and test builds go
    // unsigned when the material is absent; a release build fails loudly instead of shipping an unsigned APK.
    val localSecrets = Properties().apply {
        val f = rootProject.file("local.properties")
        if (f.isFile) f.inputStream().use { load(it) }
    }
    fun secret(prop: String, env: String): String? =
        localSecrets.getProperty(prop)?.takeIf { it.isNotBlank() } ?: System.getenv(env)?.takeIf { it.isNotBlank() }
    signingConfigs {
        // One alpha key for this applicationId, so every box signs the same and an update never fails on a
        // signature mismatch. Alpha key, not a production one. The material is not in the repo.
        create("alpha") {
            val storePath = secret("arda.storeFile", "ARDA_KEYSTORE")
            val storePass = secret("arda.storePassword", "ARDA_STORE_PASSWORD")
            val keyPass = secret("arda.keyPassword", "ARDA_KEY_PASSWORD")
            val alias = secret("arda.keyAlias", "ARDA_KEY_ALIAS") ?: "arda"
            val f = storePath?.let { rootProject.file(it) }
            if (f != null && f.isFile && storePass != null && keyPass != null) {
                storeFile = f
                storePassword = storePass
                keyAlias = alias
                keyPassword = keyPass
                alphaSigningReady = true
            }
        }
        // The keystore never lives in the repo: CI decodes it from a secret and passes the passwords as env vars.
        // A committed debug key, the same one on every runner. Without it each CI run signs with a throwaway key,
        // Android sees a different signature and refuses the update, and the old copy has to be uninstalled first -
        // which is exactly what he complained about. Its password is the public one every Android tool uses, so it
        // protects nothing and is not a secret: the alpha key above still wins whenever it is present.
        create("debugFixed") {
            storeFile = rootProject.file("app/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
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
                ?: signingConfigs.getByName("debugFixed").takeIf { it.storeFile?.isFile == true }?.let { signingConfig = it }
            // The preview he installs is shrunk like a release: the debug dex alone is 8.6 MB of the 11.7 MB apk, and
            // most of it is code nothing reaches. The rules keep the manifest's own components and the media stack.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    androidResources {
        noCompress.add("json")
        // Already compressed by the build: a second pass would only cost install time.
        noCompress.add("gz")
    }
}

// A release build must never come out unsigned. Debug and test builds without the key are fine and stay unsigned,
// which is what lets a plain clone run the suite.
gradle.taskGraph.whenReady {
    val wantsRelease = allTasks.any { t ->
        (t.name.startsWith("assemble") || t.name.startsWith("bundle") || t.name.startsWith("package")) &&
            t.name.contains("Release")
    }
    if (wantsRelease && !alphaSigningReady) throw GradleException(
        "This build asked for a release APK but found no signing key. Put the keystore outside the repo and set " +
            "arda.storeFile, arda.storePassword and arda.keyPassword in local.properties, or set ARDA_KEYSTORE, " +
            "ARDA_STORE_PASSWORD and ARDA_KEY_PASSWORD in the environment. The keystore is not in the repo."
    )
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
    implementation(project(":match-notifications"))
    implementation(project(":tv-input"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    // The JVM unit-test classpath has only android.jar stubs for org.json, and the prayer parse reads JSON on the load
    // path. Without the real implementation a loader test dies inside the parser and reports it as the loader's own
    // failure: HomeLoaderKeepsAFailedTomorrowOutTest failed exactly that way, with "Method optJSONObject not mocked".
    // Same fix, same reason, as data-prayer-weather's own test classpath.
    testImplementation("org.json:json:20240303")
}
