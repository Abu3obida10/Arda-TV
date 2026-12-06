package com.uobidah.madridtv.iptv

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.uobidah.madridtv.iptvsubscription.HttpPort
import com.uobidah.madridtv.iptvsubscription.IptvHost
import com.uobidah.madridtv.iptvsubscription.SecretPort
import com.uobidah.madridtv.iptvsubscription.StorePort

/**
 * What the IPTV module needs from the app. The store is the app's own SharedPreferences and the network is
 * [ArdaHttpPort]. There is no secrets store on this build, so [NoSecrets] says so instead of pretending to seal.
 */
class ArdaIptvHost(context: Context) : IptvHost {
    private val prefs = context.applicationContext.getSharedPreferences("madrid_iptv", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())

    override val http: HttpPort = ArdaHttpPort()
    override val secrets: SecretPort = NoSecrets
    override val store: StorePort = object : StorePort {
        override fun get(key: String): String? = prefs.getString(key, null)
        override fun put(key: String, value: String?) {
            prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
        }
    }

    override fun io(task: Runnable) { Thread(task, "iptv-io").apply { isDaemon = true }.start() }
    override fun main(task: Runnable) { main.post(task) }
    override fun nowMs(): Long = System.currentTimeMillis()
}

/**
 * No keystore on this build, and none is invented here. [seal] returns an empty blob and [open] returns null for
 * everything, which the module already treats as "the saved login can no longer be opened". A pasted playlist address is
 * not a secret and never goes through this. An Xtream login can be checked with what is typed; if it is saved, the
 * panel address and username are kept and the password is not, so reopening it says so.
 */
object NoSecrets : SecretPort {
    override fun seal(plain: String): String = ""
    override fun open(sealed: String): String? = null
}
