package live.zerolag.match.calltest.hotspot

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.LinkProperties
import android.os.Handler
import android.os.Looper

/**
 * يُعلم عند تغيّر شبكة الواي فاي فقط (اتصال/قطع/تغيّر Gateway).
 * لا يعتمد الشبكة الافتراضية حتى لا يُعاد الإقلاع عند VPN أو التحقق من الإنترنت.
 */
class NetworkMonitor(
    context: Context,
    private val onNetworkChanged: () -> Unit,
) {
    private val appContext = context.applicationContext
    private val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val main = Handler(Looper.getMainLooper())
    private var registered = false
    private var lastGateway: String? = null
    private val debounce = Runnable { onNetworkChanged() }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = schedule()
        override fun onLost(network: Network) = schedule()
        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            val gw = GatewayResolver.resolve(appContext)?.gateway
            if (gw != lastGateway) {
                lastGateway = gw
                schedule()
            }
        }
    }

    fun start() {
        if (registered) return
        lastGateway = GatewayResolver.resolve(appContext)?.gateway
        runCatching {
            cm.registerNetworkCallback(WifiNetwork.request(), callback)
            registered = true
        }
    }

    fun stop() {
        if (!registered) return
        runCatching { cm.unregisterNetworkCallback(callback) }
        registered = false
        main.removeCallbacks(debounce)
    }

    private fun schedule() {
        main.removeCallbacks(debounce)
        main.postDelayed(debounce, 700)
    }
}
