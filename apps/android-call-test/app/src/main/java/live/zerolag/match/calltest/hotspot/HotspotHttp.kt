package live.zerolag.match.calltest.hotspot

import android.net.Network
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

/** عميل HTTP على شبكة الواي فاي — ضروري لهوتسبوت MikroTik */
object HotspotHttp {
    private val jar = MemoryCookieJar()
    private val lock = Any()
    @Volatile private var bound: Network? = null
    @Volatile private var cached: OkHttpClient = build(null)

    val client: OkHttpClient
        get() = synchronized(lock) { cached }

    fun bind(network: Network?) {
        synchronized(lock) {
            if (bound === network) return
            bound = network
            cached = build(network)
        }
    }

    private fun build(network: Network?): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .cookieJar(jar)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
        if (network != null) {
            builder.socketFactory(network.socketFactory)
            builder.dns(WifiDns(network))
        } else {
            builder.socketFactory(SocketFactory.getDefault())
            builder.dns(Dns.SYSTEM)
        }
        return builder.build()
    }

    fun get(url: String, accept: String = "text/html,application/json;q=0.9,*/*;q=0.8"): ByteArray {
        val req = Request.Builder()
            .url(url)
            .get()
            .header("Accept", accept)
            .header("Cache-Control", "no-cache")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} من $url")
            return resp.body?.bytes() ?: byteArrayOf()
        }
    }

    fun getUtf8(url: String): String = String(get(url), Charsets.UTF_8)

    fun getLatin1(url: String): String = String(get(url), Charsets.ISO_8859_1)
}

private class WifiDns(private val network: Network) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val found = runCatching { network.getAllByName(hostname) }.getOrNull()
        if (!found.isNullOrEmpty()) return found.toList()
        return Dns.SYSTEM.lookup(hostname)
    }
}

private class MemoryCookieJar : CookieJar {
    private val lock = Any()
    private val stored = mutableListOf<Cookie>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        synchronized(lock) {
            cookies.forEach { incoming ->
                stored.removeAll { it.name == incoming.name && it.domain == incoming.domain && it.path == incoming.path }
                stored.add(incoming)
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
        stored.filter { it.matches(url) }
    }
}
