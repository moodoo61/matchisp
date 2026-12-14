package live.zerolag.match.calltest.hotspot

import android.content.Context
import live.zerolag.match.calltest.Prefs

/** قفل قطع الاتصال ومحاولة الكوكي: مرة واحدة لكل بوابة حتى ينقطع الواي فاي */
object RememberGate {
    @Volatile var held: Boolean = false

    fun hold(context: Context) {
        held = true
        val prefs = Prefs(context.applicationContext)
        prefs.cookieHold = true
        HotspotCookies.install(context)
    }

    fun onWifiLost(context: Context) {
        held = false
        val prefs = Prefs(context.applicationContext)
        prefs.cookieHold = false
        prefs.cookieTriedGateway = ""
        prefs.notifyAnnounceKey = ""
        HotspotCookies.install(context)
    }

    fun alreadyTried(context: Context, gateway: String): Boolean =
        Prefs(context.applicationContext).cookieTriedGateway == gateway

    fun markTried(context: Context, gateway: String) {
        Prefs(context.applicationContext).cookieTriedGateway = gateway
    }
}
