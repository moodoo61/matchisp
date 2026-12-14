package live.zerolag.match.calltest.hotspot

import android.content.Context
import android.content.Intent
import android.net.CaptivePortal
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * يخبر أندرويد أن الشبكة صارت تملك إنترنت حتى تختفي علامة التعجب.
 */
object CaptivePortalAck {
    @Volatile private var portal: CaptivePortal? = null
    @Volatile private var network: Network? = null
    @Volatile private var acked = false

    fun capture(intent: Intent?) {
        if (intent == null) return
        extraPortal(intent)?.let { portal = it }
        extraNetwork(intent)?.let { network = it }
    }

    fun notifyInternetReady(context: Context, throughVpn: Boolean = false) {
        val app = context.applicationContext
        runCatching { portal?.reportCaptivePortalDismissed() }
        if (throughVpn) WifiNetwork.unbindProcess(app)
        reportValidated(app, throughVpn)
        if (acked && !throughVpn) return
        acked = true
        thread(name = "captive-ack", isDaemon = true) {
            probePublic204(app, throughVpn)
            reportValidated(app, throughVpn)
        }
    }

    fun reset() {
        acked = false
        portal = null
        network = null
    }

    private fun reportValidated(context: Context, throughVpn: Boolean) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        val net = if (throughVpn) vpnNetwork(cm) else (network ?: cm.activeNetwork)
        if (net != null) runCatching { cm.reportNetworkConnectivity(net, true) }
        if (throughVpn) {
            runCatching { cm.activeNetwork?.let { cm.reportNetworkConnectivity(it, true) } }
        }
    }

    private fun vpnNetwork(cm: ConnectivityManager): Network? {
        return cm.allNetworks.firstOrNull { net ->
            cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }
    }

    private fun probePublic204(context: Context, throughVpn: Boolean) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (throughVpn) {
            WifiNetwork.unbindProcess(context)
        } else {
            val net = network ?: cm?.activeNetwork
            if (net != null && cm != null) {
                runCatching { cm.bindProcessToNetwork(net) }
            }
        }
        val client = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()
        val urls = listOf(
            "http://connectivitycheck.gstatic.com/generate_204",
            "https://connectivitycheck.gstatic.com/generate_204",
            "http://www.google.com/gen_204",
            "http://connectivitycheck.android.com/generate_204",
            "http://clients3.google.com/generate_204",
            "https://www.google.com/generate_204",
        )
        try {
            for (url in urls) {
                runCatching {
                    client.newCall(
                        Request.Builder().url(url).header("Connection", "close").build(),
                    ).execute().use { }
                }
            }
        } finally {
            if (!throughVpn) WifiNetwork.bindProcess(context)
        }
    }

    private fun extraPortal(intent: Intent): CaptivePortal? {
        return if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(ConnectivityManager.EXTRA_CAPTIVE_PORTAL, CaptivePortal::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(ConnectivityManager.EXTRA_CAPTIVE_PORTAL)
        }
    }

    private fun extraNetwork(intent: Intent): Network? {
        return if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(ConnectivityManager.EXTRA_NETWORK, Network::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(ConnectivityManager.EXTRA_NETWORK)
        }
    }
}
