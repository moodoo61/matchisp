package live.zerolag.match.calltest.hotspot

import live.zerolag.match.calltest.secure.L2tpSettings

/**
 * ملف على الراوتر: http://&lt;gateway&gt;/match-config.json
 * يميّز شبكة Match ويمدّ التطبيق بـ apiBase.
 */
data class MatchConfig(
    val service: String,
    val version: Int,
    val name: String,
    val apiBase: String,
    val adminBase: String,
    val hotspotHost: String = "",
    val l2tpHost: String = "",
    val l2tpPort: Int = 1701,
) {
    fun l2tpSettings() = L2tpSettings(
        host = L2tpSettings.parseHost(l2tpHost),
        port = if (l2tpPort in 1..65535) l2tpPort else 1701,
    )
    val isMatch: Boolean get() = service.equals("match", ignoreCase = true) && apiBase.isNotBlank()

    fun hotspotBase(): String? {
        val h = hotspotHost.trim().removePrefix("http://").removePrefix("https://").substringBefore('/').trim()
        if (h.isBlank()) return null
        return "http://$h"
    }
}

/** حالة جلسة الهوتسبوت من api.json على الراوتر */
data class CaptiveStatus(
    val captive: Boolean,
    val userPortalUrl: String? = null,
    val secondsRemaining: Long? = null,
    val rawOk: Boolean = true,
)

sealed class MatchNetworkState {
    data object NoNetwork : MatchNetworkState()
    data class GatewayOnly(
        val gateway: GatewayResolver.Result,
        val reason: String,
    ) : MatchNetworkState()

    data class OnMatchNetwork(
        val gateway: GatewayResolver.Result,
        val config: MatchConfig?,
        val captive: CaptiveStatus,
        val username: String?,
    ) : MatchNetworkState() {
        val loggedIn: Boolean get() = !captive.captive
    }
}
