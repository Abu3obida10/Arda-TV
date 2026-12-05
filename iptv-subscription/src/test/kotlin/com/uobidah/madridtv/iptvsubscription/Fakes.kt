package com.uobidah.madridtv.iptvsubscription

/** A network that answers from a table, keyed by the start of the address. Records what was asked for. */
class FakeHttp(private val routes: List<Pair<String, HttpAnswer?>>) : HttpPort {
    val calls = ArrayList<String>()

    override fun get(url: String, accept: String?, maxBytes: Long): HttpAnswer? {
        calls += url
        for ((prefix, answer) in routes) if (url.startsWith(prefix)) return answer
        return null
    }
}

fun json(body: String): HttpAnswer = HttpAnswer(200, body)
fun page(body: String): HttpAnswer = HttpAnswer(200, body)
