package com.uobidah.madridtv

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Build 81 died on manifest components that pointed at classes that did not exist. Every one must resolve. */
class ManifestClassesExistTest {
    @Test fun everyManifestComponentClassExists() {
        val f = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.exists() }
        val xml = f.readText()
        val names = Regex("""android:name="(\.[A-Za-z0-9_.]+)"""").findAll(xml).map { "com.uobidah.madridtv" + it.groupValues[1] }.toList()
        assertTrue("no components found", names.isNotEmpty())
        names.forEach { n -> Class.forName(n) }
    }

    @Test fun applicationIdIsTheNewOne() {
        assertTrue(BuildConfig.APPLICATION_ID == "com.uobidah.madridtv")
    }
}
