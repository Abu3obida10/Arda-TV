package com.uobidah.madridtv

import org.junit.Assert.assertEquals
import org.junit.Test

/** The dock's labels: a package name must never reach the screen as an app's name. */
class AppCatalogLabelTest {

    @Test
    fun aPackageNameIsNeverTheLabel() {
        assertEquals("bar", AppCatalog.packageLabel("com.example.bar"))
        assertEquals("my app", AppCatalog.packageLabel("com.example.my_app"))
        assertEquals("standalone", AppCatalog.packageLabel("standalone"))
    }
}
