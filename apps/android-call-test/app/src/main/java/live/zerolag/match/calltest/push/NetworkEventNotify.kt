package live.zerolag.match.calltest.push

import android.content.Context
import live.zerolag.match.calltest.Prefs
import live.zerolag.match.calltest.log.AppLog
import org.json.JSONObject

/**
 * إشعارات أحداث الشبكة من الملفات التعريفية المحلية — بلا انتظار لنقطة نهاية.
 */
object NetworkEventNotify {
    private const val ON_NETWORK = "on_network"
    private const val SWITCH_USER = "switch_user"
    private const val DISCONNECT = "disconnect"
    private const val REMEMBER = "remember_login"

    @Volatile private var wifiGeneration = 1
    @Volatile private var welcomeKey = ""

    fun onWifiLost(context: Context) {
        wifiGeneration++
        welcomeKey = ""
        Prefs(context.applicationContext).notifyAnnounceKey = ""
        AppLog.i("push", "انقطع الواي فاي — جلسة إشعار جديدة $wifiGeneration")
    }

    fun onJoinedMatch(context: Context, brandName: String?, connectionKey: String = ""): Boolean {
        val prefs = Prefs(context.applicationContext)
        if (prefs.notifyAnnounceKey.isNotBlank()) return false
        val key = "welcome|${connectionKey.ifBlank { "match" }}"
        prefs.notifyAnnounceKey = key
        welcomeKey = key
        val brand = brandName?.takeIf { it.isNotBlank() } ?: "Match"
        val tpl = template(context, ON_NETWORK) ?: fallback(ON_NETWORK, brand)
        if (!tpl.enabled) return true
        AndroidPushNotice.show(context.applicationContext, 7401, tpl.title, tpl.body, openHome = false)
        AppLog.i("push", "ترحيب الواي فاي $key: ${tpl.title}")
        return true
    }

    fun onRemembered(context: Context, gateway: String) {
        val prefs = Prefs(context.applicationContext)
        if (prefs.notifyAnnounceKey.isNotBlank()) return
        val key = "remember|${gateway.ifBlank { "match" }}"
        prefs.notifyAnnounceKey = key
        val tpl = template(context, REMEMBER) ?: fallback(REMEMBER, "Match")
        if (!tpl.enabled) return
        AndroidPushNotice.show(context.applicationContext, 7404, tpl.title, tpl.body, openHome = true)
        AppLog.i("push", "إشعار تذكرني: ${tpl.title}")
    }

    fun onSwitchUser(context: Context) {
        showCached(context.applicationContext, SWITCH_USER, 7402)
    }

    fun onDisconnect(context: Context) {
        showCached(context.applicationContext, DISCONNECT, 7403)
    }

    fun prefetch(context: Context, apiBase: String) {
        if (apiBase.isBlank()) return
        Thread({
            val hello = runCatching { AndroidPushApi(apiBase).hello() }.getOrNull() ?: return@Thread
            Prefs(context.applicationContext).pushEventTemplates = hello.raw
        }, "push-prefetch").start()
    }

    private fun showCached(app: Context, key: String, notifyId: Int) {
        val tpl = template(app, key) ?: fallback(key, "Match")
        if (!tpl.enabled) return
        AndroidPushNotice.show(app, notifyId, tpl.title, tpl.body)
    }

    private fun template(context: Context, key: String): AndroidPushApi.EventTpl? {
        val raw = Prefs(context.applicationContext).pushEventTemplates
        if (raw.isBlank()) return null
        return runCatching {
            val events = JSONObject(raw).optJSONObject("events") ?: return null
            val e = events.optJSONObject(key) ?: return null
            AndroidPushApi.EventTpl(
                title = e.optString("title"),
                body = e.optString("body"),
                enabled = e.optBoolean("enabled", true),
            )
        }.getOrNull()
    }

    private fun fallback(key: String, brand: String): AndroidPushApi.EventTpl {
        val name = brand.ifBlank { "Match" }
        return when (key) {
            ON_NETWORK -> AndroidPushApi.EventTpl(
                "شبكة $name",
                "أنت متصل بشبكة $name، يرجى تسجيل الدخول",
                true,
            )
            SWITCH_USER -> AndroidPushApi.EventTpl(
                "تبديل مستخدم",
                "تم تسجيل الخروج. يمكنك إدخال مستخدم أو كرت آخر على شبكة $name.",
                true,
            )
            REMEMBER -> AndroidPushApi.EventTpl(
                "تذكرني",
                "تم تسجيل دخولك تلقائياً وفق طلبك. أتمنى لك وقتاً رائعاً",
                true,
            )
            else -> AndroidPushApi.EventTpl(
                "إلى اللقاء",
                "شكراً لاستخدامك شبكتنا، ننتظر عودتك",
                true,
            )
        }
    }
}
