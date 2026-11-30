package live.zerolag.match.calltest.hotspot

import android.content.Context
import live.zerolag.match.calltest.Prefs

/**
 * يحدد عنوان هوتسبوت MikroTik من الدومين (match-config.hotspotHost) وليس من IP الـ Gateway.
 */
object GatewayResolver {
    const val DEFAULT_HOTSPOT_HOST = "hotspot.local"

    data class Result(
        val gateway: String,
        val baseUrl: String,
        val loginUrl: String,
        val statusUrl: String,
        val logoutUrl: String,
    ) {
        companion object {
            fun fromHost(host: String): Result {
                val h = normalizeHost(host)
                val base = "http://$h"
                return Result(
                    gateway = h,
                    baseUrl = base,
                    loginUrl = "$base/login",
                    statusUrl = "$base/status",
                    logoutUrl = "$base/logout",
                )
            }
        }
    }

    fun resolve(context: Context): Result? {
        val wifi = WifiNetwork.find(context) ?: return null
        HotspotHttp.bind(wifi)
        val prefs = Prefs(context)
        val host = prefs.hotspotHost.ifBlank { DEFAULT_HOTSPOT_HOST }
        if (host.isBlank()) return null
        return Result.fromHost(host)
    }

    fun candidateHosts(context: Context): List<String> {
        val prefs = Prefs(context)
        val out = linkedSetOf<String>()
        fun add(raw: String?) {
            val h = normalizeHost(raw.orEmpty())
            if (h.isBlank() || isIp(h)) return
            out += h
        }
        add(prefs.hotspotHost)
        add(DEFAULT_HOTSPOT_HOST)
        add(HotspotSession.gateway)
        add(HotspotSession.baseUrl)
        WifiNetwork.linkProperties(context)?.domains
            ?.split(',', ' ')
            ?.forEach { add(it) }
        return out.toList()
    }

    fun normalizeHost(raw: String): String =
        raw.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore('/')
            .trim()
            .lowercase()
            .removeSuffix(".")

    private val IPV4 = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")

    fun isIp(host: String): Boolean = IPV4.matches(host.trim())
}
