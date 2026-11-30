package live.zerolag.match.calltest.hotspot

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import java.net.Inet4Address

/**
 * يقرأ عنوان الـ default gateway للشبكة النشطة (= راوتر MikroTik عادةً).
 */
object GatewayResolver {
    data class Result(
        val gateway: String,
        val baseUrl: String,
        val loginUrl: String,
        val statusUrl: String,
        val logoutUrl: String,
    )

    fun resolve(context: Context): Result? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        val network = cm.activeNetwork ?: return null
        val lp: LinkProperties = cm.getLinkProperties(network) ?: return null

        val gatewayAddr = lp.routes
            .asSequence()
            .filter { it.isDefaultRoute }
            .mapNotNull { it.gateway }
            .firstOrNull { it is Inet4Address }
            ?: lp.routes
                .asSequence()
                .filter { it.isDefaultRoute }
                .mapNotNull { it.gateway }
                .firstOrNull()
            ?: return null

        val host = gatewayAddr.hostAddress?.substringBefore('%')?.trim().orEmpty()
        if (host.isBlank() || host == "0.0.0.0" || host == "::") return null

        val base = "http://$host"
        return Result(
            gateway = host,
            baseUrl = base,
            loginUrl = "$base/login",
            statusUrl = "$base/status",
            logoutUrl = "$base/logout",
        )
    }
}
