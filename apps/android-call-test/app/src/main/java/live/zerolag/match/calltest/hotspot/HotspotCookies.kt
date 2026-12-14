package live.zerolag.match.calltest.hotspot

import android.content.Context
import live.zerolag.match.calltest.Prefs
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import org.json.JSONArray
import org.json.JSONObject

/**
 * كوكي الهوتسبوت كما يحفظه المتصفح: يُرسل مع طلب البوابة، ويبقى بعد إغلاق التطبيق.
 * أثناء قفل قطع الاتصال لا تُرسل النسخة المحفوظة حتى لا تُعاد الجلسة على نفس الواي فاي.
 */
object HotspotCookies {
    val jar: CookieJar = StoreJar()

    fun install(context: Context) {
        val prefs = Prefs(context.applicationContext)
        RememberGate.held = prefs.cookieHold
        val loaded = decode(prefs.hotspotCookies)
        (jar as StoreJar).replace(loaded, blockLoaded = prefs.cookieHold)
    }

    fun has(): Boolean = (jar as StoreJar).any()

    fun persist(context: Context) {
        val prefs = Prefs(context.applicationContext)
        prefs.hotspotCookies = encode((jar as StoreJar).snapshot())
        prefs.rememberHotspot = true
    }

    fun clear(context: Context) {
        val prefs = Prefs(context.applicationContext)
        (jar as StoreJar).replace(emptyList(), blockLoaded = false)
        prefs.hotspotCookies = ""
        prefs.rememberHotspot = false
        prefs.cookieTriedGateway = ""
    }

    private fun encode(cookies: List<Cookie>): String {
        val arr = JSONArray()
        cookies.forEach { c ->
            arr.put(
                JSONObject()
                    .put("n", c.name)
                    .put("v", c.value)
                    .put("exp", c.expiresAt)
                    .put("d", c.domain)
                    .put("p", c.path)
                    .put("s", c.secure)
                    .put("h", c.httpOnly)
                    .put("o", c.hostOnly),
            )
        }
        return arr.toString()
    }

    private fun decode(raw: String): List<Cookie> {
        if (raw.isBlank()) return emptyList()
        val now = System.currentTimeMillis()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val cookie = runCatching {
                    val o = arr.getJSONObject(i)
                    val exp = o.optLong("exp")
                    if (exp <= now) return@runCatching null
                    val name = o.optString("n")
                    val domain = o.optString("d")
                    if (name.isBlank() || domain.isBlank()) return@runCatching null
                    val b = Cookie.Builder()
                        .name(name)
                        .value(o.optString("v"))
                        .expiresAt(exp)
                        .path(o.optString("p").ifBlank { "/" })
                    if (o.optBoolean("o")) b.hostOnlyDomain(domain) else b.domain(domain)
                    if (o.optBoolean("s")) b.secure()
                    if (o.optBoolean("h")) b.httpOnly()
                    b.build()
                }.getOrNull()
                if (cookie != null) add(cookie)
            }
        }
    }

    private class StoreJar : CookieJar {
        private val lock = Any()
        private val stored = mutableListOf<Cookie>()
        private val blocked = mutableSetOf<String>()

        fun snapshot(): List<Cookie> = synchronized(lock) { stored.toList() }

        fun any(): Boolean = synchronized(lock) { stored.isNotEmpty() }

        fun replace(cookies: List<Cookie>, blockLoaded: Boolean) {
            synchronized(lock) {
                stored.clear()
                stored.addAll(cookies)
                blocked.clear()
                if (blockLoaded) blocked.addAll(cookies.map { key(it) })
            }
        }

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            synchronized(lock) {
                cookies.forEach { incoming ->
                    val id = key(incoming)
                    stored.removeAll { key(it) == id }
                    val kept = if (incoming.persistent) incoming else keep(incoming)
                    stored.add(kept)
                    blocked.remove(id)
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
            val now = System.currentTimeMillis()
            stored.filter { key(it) !in blocked && it.expiresAt > now && it.matches(url) }
        }

        private fun keep(cookie: Cookie): Cookie {
            val exp = System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000
            val b = Cookie.Builder()
                .name(cookie.name)
                .value(cookie.value)
                .expiresAt(exp)
                .path(cookie.path)
            if (cookie.hostOnly) b.hostOnlyDomain(cookie.domain) else b.domain(cookie.domain)
            if (cookie.secure) b.secure()
            if (cookie.httpOnly) b.httpOnly()
            return b.build()
        }

        private fun key(cookie: Cookie) = "${cookie.name}|${cookie.domain}|${cookie.path}"
    }
}
