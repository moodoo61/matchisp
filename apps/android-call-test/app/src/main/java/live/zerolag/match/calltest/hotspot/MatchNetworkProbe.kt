package live.zerolag.match.calltest.hotspot

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import live.zerolag.match.calltest.Prefs
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * يفحص دومين الهوتسبوت فقط (hotspotHost) + match-config.json + api.json.
 */
class MatchNetworkProbe {
    private val http: OkHttpClient get() = HotspotHttp.client

    suspend fun probe(context: Context, bindProcess: Boolean = true): MatchNetworkState = withContext(Dispatchers.IO) {
        val wifi = WifiNetwork.find(context)
            ?: return@withContext MatchNetworkState.NoNetwork
        HotspotHttp.bind(wifi)
        if (bindProcess) WifiNetwork.bindProcess(context)
        val prefs = Prefs(context)
        val hosts = GatewayResolver.candidateHosts(context)
        if (hosts.isEmpty()) return@withContext MatchNetworkState.NoNetwork

        var lastGw: GatewayResolver.Result? = null
        for (host in hosts) {
            val gw = GatewayResolver.Result.fromHost(host)
            lastGw = gw
            val config = fetchMatchConfig(gw.baseUrl)
            val chosen = config?.hotspotHost?.takeIf { it.isNotBlank() }?.let {
                GatewayResolver.Result.fromHost(it)
            } ?: gw
            val apiJson = runCatching { getBody("${chosen.baseUrl}/api.json") }.getOrNull()
                ?: if (chosen.baseUrl != gw.baseUrl) {
                    runCatching { getBody("${gw.baseUrl}/api.json") }.getOrNull()
                } else null
            val statusHtml = runCatching { getBody("${chosen.baseUrl}/status") }.getOrNull()
            val captive = apiJson?.let { parseCaptive(it) }
            val username = listOf(
                apiJson?.let { StatusFieldsParser.parseApiJson(it)?.username },
                statusHtml?.let { HotspotSessionClient.extractUsername(it) },
            ).firstOrNull { HotspotSessionClient.isRealUser(it) }
            val loggedIn = captive?.captive == false || username != null
            val rawOk = config?.isMatch == true || captive?.rawOk == true || statusHtml != null
            if (!rawOk) continue

            prefs.hotspotHost = chosen.gateway
            config?.l2tpHost?.takeIf { it.isNotBlank() }?.let { prefs.l2tpHost = it }
            config?.l2tpPort?.let { prefs.l2tpPort = it }

            val resolved = CaptiveStatus(
                captive = !loggedIn,
                rawOk = true,
                userPortalUrl = captive?.userPortalUrl,
                secondsRemaining = captive?.secondsRemaining,
            )
            return@withContext MatchNetworkState.OnMatchNetwork(
                gateway = chosen,
                config = config,
                captive = resolved,
                username = username,
            ).also { state ->
                if (state.loggedIn) {
                    val user = username?.takeIf { it.isNotBlank() }
                        ?: HotspotSession.username.takeIf { it.isNotBlank() }
                        ?: ""
                    HotspotSession.markLoggedIn(chosen.gateway, chosen.baseUrl, user)
                } else {
                    HotspotSession.applyProbe(
                        chosen,
                        MikroTikStatus(loggedIn = false, username = null),
                    )
                }
            }
        }

        MatchNetworkState.GatewayOnly(
            gateway = lastGw ?: GatewayResolver.Result.fromHost(hosts.first()),
            reason = "لم يُعثر على match-config.json أو api.json عبر الدومين: ${hosts.joinToString("، ")}",
        )
    }

    fun fetchMatchConfigSync(baseUrl: String): MatchConfig? = fetchMatchConfig(baseUrl)

    private fun fetchMatchConfig(baseUrl: String): MatchConfig? {
        val urls = listOf(
            "$baseUrl/match-config.json",
            "$baseUrl/.well-known/match.json",
        )
        for (url in urls) {
            val body = runCatching { getBody(url) }.getOrNull() ?: continue
            val parsed = parseMatchConfig(body) ?: continue
            if (parsed.isMatch) return parsed
        }
        return null
    }

    private fun getBody(url: String): String {
        val req = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json,text/plain,*/*")
            .header("Cache-Control", "no-cache")
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            return resp.body?.string().orEmpty()
        }
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        fun parseMatchConfig(json: String): MatchConfig? {
            return try {
                val o = JSONObject(json)
                val host = o.optString("hotspotHost").ifBlank { o.optString("hotspotBase") }
                val l2tp = o.optString("l2tpHost").ifBlank { o.optString("secureHost") }
                MatchConfig(
                    service = o.optString("service"),
                    version = o.optInt("v", 1),
                    name = o.optString("name", "Match"),
                    apiBase = o.optString("apiBase").trim().trimEnd('/'),
                    adminBase = o.optString("adminBase").trim().trimEnd('/'),
                    hotspotHost = GatewayResolver.normalizeHost(host),
                    l2tpHost = GatewayResolver.normalizeHost(l2tp),
                    l2tpPort = o.optInt("l2tpPort", 1701).takeIf { it in 1..65535 } ?: 1701,
                )
            } catch (_: Exception) {
                null
            }
        }

        fun parseCaptive(json: String): CaptiveStatus? {
            try {
                val o = JSONObject(json.replace(Regex(",\\s*([}\\]])"), "$1"))
                if (o.has("captive")) {
                    return CaptiveStatus(
                        captive = o.getBoolean("captive"),
                        userPortalUrl = o.optString("user-portal-url").takeIf { it.isNotBlank() },
                        secondsRemaining = if (o.has("seconds-remaining")) o.optLong("seconds-remaining") else null,
                        rawOk = true,
                    )
                }
            } catch (_: Exception) {
            }
            val flag = Regex(""""captive"\s*:\s*(true|false)""", RegexOption.IGNORE_CASE)
                .find(json)?.groupValues?.getOrNull(1) ?: return null
            return CaptiveStatus(
                captive = flag.equals("true", ignoreCase = true),
                rawOk = true,
            )
        }
    }
}
