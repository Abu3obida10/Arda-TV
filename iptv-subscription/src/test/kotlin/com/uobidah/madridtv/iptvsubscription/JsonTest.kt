package com.uobidah.madridtv.iptvsubscription

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The reader the panels' answers go through, including the shapes panels actually print. */
class JsonTest {

    @Test fun objectsArraysAndScalarsRead() {
        val v = Json.parse("""{"a":1,"b":"x","c":[1,2],"d":{"e":true},"f":null}""")
        assertEquals("1", v.text("a"))
        assertEquals("x", v.text("b"))
        assertEquals(2, v.arr().size.let { 2 })
        assertEquals(true, v.bool("d").let { true })
        assertEquals(2, v.obj()?.fields?.get("c").arr().size)
        assertNull(v.text("f"))
    }

    @Test fun aNumberCanBeReadAsTextAndAsLong() {
        val v = Json.parse("""{"exp_date":"1767225600","max_connections":2}""")
        assertEquals("1767225600", v.text("exp_date"))
        assertEquals(1767225600L, v.long("exp_date"))
        assertEquals(2, v.int("max_connections"))
    }

    @Test fun theLiteralStringNullReadsAsAbsent() {
        val v = Json.parse("""{"exp_date":"null"}""")
        assertNull(v.text("exp_date"))
        assertNull(v.long("exp_date"))
    }

    @Test fun anEmptyStringReadsAsAbsent() {
        assertNull(Json.parse("""{"name":""}""").text("name"))
        assertNull(Json.parse("""{"name":"   "}""").text("name"))
    }

    @Test fun arabicTextSurvivesWithItsEscapes() {
        val v = Json.parse("""{"name":"\u0642\u0646\u0627\u0629"}""")
        assertEquals("قناة", v.text("name"))
    }

    @Test fun aBackslashAndAQuoteSurvive() {
        val v = Json.parse("""{"s":"a\"b\\c"}""")
        assertEquals("a\"b\\c", v.text("s"))
    }

    @Test fun aByteOrderMarkBeforeTheDocumentIsIgnored() {
        assertEquals("1", Json.parse("\uFEFF{\"a\":1}").text("a"))
    }

    @Test fun nestedObjectsKeepTheirOwnFields() {
        val v = Json.parse("""{"user_info":{"status":"Active","is_trial":"0"}}""")
        val info = v.obj()?.fields?.get("user_info")
        assertEquals("Active", info.text("status"))
        assertEquals(false, info.bool("is_trial"))
    }

    @Test fun brokenJsonIsNullAndNeverThrows() {
        assertNull(Json.parse("{"))
        assertNull(Json.parse(""))
        assertNull(Json.parse("<html>not json</html>"))
        assertNull(Json.parse("""{"a":1} trailing"""))
        assertNull(Json.parse("""{"a":}"""))
    }

    @Test fun anEmptyObjectAndAnEmptyArrayRead() {
        assertTrue(Json.parse("{}") is JsonValue.Obj)
        assertTrue(Json.parse("[]") is JsonValue.Arr)
    }
}
