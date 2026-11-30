package live.zerolag.match.calltest.hotspot

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * يفحص Gateway + match-config.json + api.json لتحديد الشبكة وحالة الدخول.
 */
class MatchNetworkProbe(
    private val http: OkHttpClient = HotspotHttp.client,
) {
    suspend fun probe(context: Context): MatchNetworkState = withContext(Dispatchers.IO) {
        val gw = GatewayResolver.resolve(context)
            ?: return@withContext MatchNetworkState.NoNetwork

        val config = fetchMatchConfig(gw.baseUrl)
        val apiJson = runCatching { getBody("${gw.baseUrl}/api.json") }.getOrNull()
        val captive = apiJson?.let { parseCaptive(it) }
        val htmlFallback = if (captive == null) {
            runCatching {
                HotspotSessionClient.parseStatus(getBody("${gw.baseUrl}/status"))
            }.getOrNull()
        } else null

        val status = when {
            captive != null -> captive
            htmlFallback != null -> CaptiveStatus(
                captive = !htmlFallback.loggedIn,
                rawOk = true,
            )
            else -> null
        }

        // شبكة Match: وجود match-config أو api.json صالح من هوتسبوت MikroTik
        val onMatch = config?.isMatch == true || status?.rawOk == true
        if (!onMatch) {
            return@withContext MatchNetworkState.GatewayOnly(
                gateway = gw,
                reason = "البوابة ${gw.gateway} ليست شبكة Match (لا match-config.json ولا api.json)",
            )
        }

        val username = if (status?.captive == false) {
            StatusFieldsParser.parseApiJson(apiJson.orEmpty())?.username?.takeIf { it.isNotBlank() }
                ?: runCatching {
                    HotspotSessionClient.extractUsername(getBody("${gw.baseUrl}/status"))
                }.getOrNull()
        } else null

        val resolved = status ?: CaptiveStatus(captive = true, rawOk = false)
        MatchNetworkState.OnMatchNetwork(
            gateway = gw,
            config = config,
            captive = resolved,
            username = username,
        ).also { state ->
            if (state.loggedIn) {
                val user = username?.takeIf { it.isNotBlank() }
                    ?: HotspotSession.username.takeIf { it.isNotBlank() }
                    ?: ""
                HotspotSession.markLoggedIn(gw.gateway, gw.baseUrl, user)
            } else {
                HotspotSession.applyProbe(
                    gw,
                    MikroTikStatus(loggedIn = false, username = null),
                )
            }
        }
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
                MatchConfig(
                    service = o.optString("service"),
                    version = o.optInt("v", 1),
                    name = o.optString("name", "Match"),
                    apiBase = o.optString("apiBase").trim().trimEnd('/'),
                    adminBase = o.optString("adminBase").trim().trimEnd('/'),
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
