package com.uobidah.madridtv.iptvsubscription

/** The host the tests hand the module: direct executors, memory storage, a reversible fake keystore. */
class FakeHost(
    override val http: HttpPort,
    private val clock: Long = 1_767_225_600_000L
) : IptvHost {
    val storage = HashMap<String, String>()
    override val secrets: SecretPort = object : SecretPort {
        override fun seal(plain: String): String = "sealed:" + plain.reversed()
        override fun open(sealed: String): String? =
            if (sealed.startsWith("sealed:")) sealed.removePrefix("sealed:").reversed() else null
    }
    override val store: StorePort = object : StorePort {
        override fun get(key: String): String? = storage[key]
        override fun put(key: String, value: String?) { if (value == null) storage.remove(key) else storage[key] = value }
    }
    override fun io(task: Runnable) = task.run()
    override fun main(task: Runnable) = task.run()
    override fun nowMs(): Long = clock
}
