package live.zerolag.match.calltest.content

import live.zerolag.match.calltest.Prefs
import live.zerolag.match.calltest.ServerConfig
import live.zerolag.match.calltest.discovery.DiscoveryClient
import live.zerolag.match.calltest.hotspot.MatchConfig

/** يحدّد apiBase: match-config على Gateway ثم الاكتشاف ثم التفضيلات */
object MatchApiLocator {
    suspend fun resolve(prefs: Prefs, matchConfig: MatchConfig? = null): String {
        matchConfig?.apiBase?.takeIf { it.isNotBlank() }?.let {
            prefs.lastApiBase = it.trim().trimEnd('/')
            return prefs.lastApiBase
        }
        if (prefs.lastApiBase.isNotBlank()) return prefs.lastApiBase.trim().trimEnd('/')

        val found = runCatching { DiscoveryClient().discover() }.getOrDefault(emptyList())
        val first = found.firstOrNull()
        if (first != null) {
            prefs.lastHost = first.host
            prefs.lastWsUrl = first.wsUrl
            prefs.lastSipDomain = first.sipDomain
            prefs.lastServerName = first.name
            prefs.lastApiBase = first.apiBase.trim().trimEnd('/')
            return prefs.lastApiBase
        }

        val host = prefs.lastHost.ifBlank { "172.18.1.2" }
        val fallback = ServerConfig.fromHost(host)?.apiBase ?: "http://$host:3001"
        prefs.lastApiBase = fallback.trim().trimEnd('/')
        return prefs.lastApiBase
    }
}
