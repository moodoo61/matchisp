package live.zerolag.match.calltest.hotspot

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest

/** شبكة الواي فاي فقط — لا يستخدم بيانات الجوال كـ Gateway */
object WifiNetwork {
    fun request(): NetworkRequest {
        val b = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        runCatching { b.removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
        return b.build()
    }

    fun find(context: Context): Network? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        @Suppress("DEPRECATION")
        return cm.allNetworks.firstOrNull { net ->
            val caps = cm.getNetworkCapabilities(net) ?: return@firstOrNull false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }
    }

    fun bindProcess(context: Context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        val net = find(context) ?: return
        runCatching { cm.bindProcessToNetwork(net) }
        HotspotHttp.bind(net)
    }

    /** يفك الربط حتى تُحمَّل الخرائط عبر أي شبكة لديها إنترنت */
    fun unbindProcess(context: Context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        runCatching { cm.bindProcessToNetwork(null) }
    }

    fun linkProperties(context: Context): LinkProperties? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        val net = find(context) ?: return null
        return cm.getLinkProperties(net)
    }
}
