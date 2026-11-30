package live.zerolag.match.calltest.hotspot

import android.content.Context
import android.content.Intent
import android.net.CaptivePortal
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * يخبر أندرويد أن بوابة الهوتسبوت اكتملت حتى تختفي علامة التعجب
 * وإشعار «يلزم تسجيل الدخول إلى الشبكة».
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

    fun notifyInternetReady(context: Context) {
        val app = context.applicationContext
        runCatching { portal?.reportCaptivePortalDismissed() }
        reportValidated(app)
        if (acked) return
        acked = true
        thread(name = "captive-ack", isDaemon = true) {
            probePublic204(app)
            reportValidated(app)
        }
    }

    fun reset() {
        acked = false
        portal = null
        network = null
    }

    private fun reportValidated(context: Context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        val net = network ?: cm.activeNetwork ?: return
        runCatching { cm.reportNetworkConnectivity(net, true) }
    }

    private fun probePublic204(context: Context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val net = network ?: cm?.activeNetwork
        if (net != null && cm != null) {
            runCatching { cm.bindProcessToNetwork(net) }
        }
        val client = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()
        val urls = listOf(
            "http://connectivitycheck.gstatic.com/generate_204",
            "http://www.google.com/gen_204",
            "http://connectivitycheck.android.com/generate_204",
            "http://clients3.google.com/generate_204",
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
            if (cm != null) runCatching { cm.bindProcessToNetwork(null) }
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
