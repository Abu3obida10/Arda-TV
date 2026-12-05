plugins {
    id("com.android.library") version "8.5.2" apply false
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
    kotlin("jvm") version "1.9.24" apply false
}

// Warnings fail the build in shipping code of every module: a dead property is a defect, not noise.
subprojects {
    plugins.withId("org.jetbrains.kotlin.android") {
        tasks.withType(org.jetbrains.kotlin.gradle.tasks.KotlinCompile::class.java).configureEach {
            if (!name.contains("UnitTest")) kotlinOptions { allWarningsAsErrors = true }
        }
    }
}
