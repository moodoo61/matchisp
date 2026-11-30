package live.zerolag.match.calltest.hotspot

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** عميل HTTP مشترك مع كوكي الراوتر — ضروري لجلسة MikroTik */
object HotspotHttp {
    private val jar = MemoryCookieJar()

    val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(jar)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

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
