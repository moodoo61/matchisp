package live.zerolag.match.calltest

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("match_call_test", Context.MODE_PRIVATE)

    // —— SIP / Match discovery ——
    var extension: String
        get() = sp.getString("extension", "") ?: ""
        set(value) = sp.edit().putString("extension", value).apply()

    var password: String
        get() = sp.getString("password", "") ?: ""
        set(value) = sp.edit().putString("password", value).apply()

    var lastHost: String
        get() = sp.getString("host", "") ?: ""
        set(value) = sp.edit().putString("host", value).apply()

    var lastWsUrl: String
        get() = sp.getString("wsUrl", "") ?: ""
        set(value) = sp.edit().putString("wsUrl", value).apply()

    var lastSipDomain: String
        get() = sp.getString("sipDomain", "") ?: ""
        set(value) = sp.edit().putString("sipDomain", value).apply()

    var lastServerName: String
        get() = sp.getString("serverName", "") ?: ""
        set(value) = sp.edit().putString("serverName", value).apply()

    var lastApiBase: String
        get() = sp.getString("apiBase", "") ?: ""
        set(value) = sp.edit().putString("apiBase", value).apply()

    var hotspotHost: String
        get() = sp.getString("hs_host", "") ?: ""
        set(value) = sp.edit().putString("hs_host", value).apply()

    // —— Hotspot ——
    var hotspotUsername: String
        get() = sp.getString("hs_user", "") ?: ""
        set(value) = sp.edit().putString("hs_user", value).apply()

    var hotspotPassword: String
        get() = sp.getString("hs_pass", "") ?: ""
        set(value) = sp.edit().putString("hs_pass", value).apply()

    var hotspotSpeed: String
        get() = sp.getString("hs_speed", "") ?: ""
        set(value) = sp.edit().putString("hs_speed", value).apply()

    var rememberHotspot: Boolean
        get() = sp.getBoolean("hs_remember", false)
        set(value) = sp.edit().putBoolean("hs_remember", value).apply()

    var hotspotCookies: String
        get() = sp.getString("hs_cookies", "") ?: ""
        set(value) = sp.edit().putString("hs_cookies", value).apply()

    var cookieHold: Boolean
        get() = sp.getBoolean("hs_cookie_hold", false)
        set(value) = sp.edit().putBoolean("hs_cookie_hold", value).apply()

    var cookieTriedGateway: String
        get() = sp.getString("hs_cookie_tried", "") ?: ""
        set(value) = sp.edit().putString("hs_cookie_tried", value).apply()

    var notifyAnnounceKey: String
        get() = sp.getString("hs_notify_key", "") ?: ""
        set(value) = sp.edit().putString("hs_notify_key", value).apply()

    var blockUpdates: Boolean
        get() = sp.getBoolean("hs_block_updates", false)
        set(value) = sp.edit().putBoolean("hs_block_updates", value).apply()

    var secureLink: Boolean
        get() = sp.getBoolean("hs_secure_link", false)
        set(value) = sp.edit().putBoolean("hs_secure_link", value).apply()

    var l2tpHost: String
        get() = sp.getString("l2tp_host", "") ?: ""
        set(value) = sp.edit().putString("l2tp_host", value).apply()

    var l2tpPort: Int
        get() = sp.getInt("l2tp_port", 1701).takeIf { it in 1..65535 } ?: 1701
        set(value) = sp.edit().putInt("l2tp_port", value).apply()

    var failCount: Int
        get() = sp.getInt("hs_fail_count", 0)
        set(value) = sp.edit().putInt("hs_fail_count", value).apply()

    var blockUntilMs: Long
        get() = sp.getLong("hs_block_until", 0L)
        set(value) = sp.edit().putLong("hs_block_until", value).apply()

    var cardPurgeEnabled: Boolean
        get() = sp.getBoolean("card_purge_on", true)
        set(value) = sp.edit().putBoolean("card_purge_on", value).apply()

    var cardPurgeDays: Int
        get() = sp.getInt("card_purge_days", 7).coerceIn(1, 365)
        set(value) = sp.edit().putInt("card_purge_days", value.coerceIn(1, 365)).apply()

    var notifyBarEnabled: Boolean
        get() = sp.getBoolean("notify_bar_on", false)
        set(value) = sp.edit().putBoolean("notify_bar_on", value).apply()

    var notifyShowStatus: Boolean
        get() = sp.getBoolean("notify_show_status", true)
        set(value) = sp.edit().putBoolean("notify_show_status", value).apply()

    var notifyShowSsid: Boolean
        get() = sp.getBoolean("notify_show_ssid", true)
        set(value) = sp.edit().putBoolean("notify_show_ssid", value).apply()

    var notifyShowTime: Boolean
        get() = sp.getBoolean("notify_show_time", true)
        set(value) = sp.edit().putBoolean("notify_show_time", value).apply()

    var notifyShowBytes: Boolean
        get() = sp.getBoolean("notify_show_bytes", true)
        set(value) = sp.edit().putBoolean("notify_show_bytes", value).apply()

    var notifyShowRemainTime: Boolean
        get() = sp.getBoolean("notify_show_remain_time", true)
        set(value) = sp.edit().putBoolean("notify_show_remain_time", value).apply()

    var notifyShowRemainBytes: Boolean
        get() = sp.getBoolean("notify_show_remain_bytes", true)
        set(value) = sp.edit().putBoolean("notify_show_remain_bytes", value).apply()

    var notifyShowSpeed: Boolean
        get() = sp.getBoolean("notify_show_speed", true)
        set(value) = sp.edit().putBoolean("notify_show_speed", value).apply()

    var androidDeviceId: String
        get() {
            var id = sp.getString("android_device_id", "") ?: ""
            if (id.isBlank()) {
                id = java.util.UUID.randomUUID().toString()
                sp.edit().putString("android_device_id", id).apply()
            }
            return id
        }
        set(value) = sp.edit().putString("android_device_id", value).apply()

    var lastPushAt: String
        get() = sp.getString("android_push_after", "") ?: ""
        set(value) = sp.edit().putString("android_push_after", value).apply()

    var pushEventTemplates: String
        get() = sp.getString("android_push_event_templates", "") ?: ""
        set(value) = sp.edit().putString("android_push_event_templates", value).apply()

    fun hintSkipped(key: String): Boolean = sp.getBoolean("hint_skip_$key", false)

    fun skipHint(key: String) {
        sp.edit().putBoolean("hint_skip_$key", true).apply()
    }

    data class SavedCard(
        val username: String,
        val password: String,
        val lastLoginAt: Long,
        val via: String = "hotspot",
    ) {
        val secure: Boolean get() = via == "l2tp"
    }

    fun cardHistory(): List<SavedCard> {
        val raw = sp.getString("hs_cards", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val u = o.optString("u")
                if (u.isBlank()) null else SavedCard(
                    username = u,
                    password = o.optString("p"),
                    lastLoginAt = o.optLong("t", 0L),
                    via = o.optString("v").ifBlank { "hotspot" },
                )
            }.sortedByDescending { it.lastLoginAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCard(username: String, password: String, via: String = "hotspot") {
        val u = username.trim()
        if (u.isEmpty()) return
        purgeExpiredCards()
        val list = cardHistory().filterNot { it.username == u }.toMutableList()
        list.add(0, SavedCard(u, password, System.currentTimeMillis(), via))
        while (list.size > 12) list.removeAt(list.lastIndex)
        writeCards(list)
    }

    fun purgeExpiredCards(): Int {
        if (!cardPurgeEnabled) return 0
        val maxAge = cardPurgeDays * 86_400_000L
        val now = System.currentTimeMillis()
        val all = cardHistory()
        val kept = all.filter { it.lastLoginAt <= 0L || now - it.lastLoginAt <= maxAge }
        val removed = all.size - kept.size
        if (removed > 0) writeCards(kept)
        return removed
    }

    private fun writeCards(list: List<SavedCard>) {
        val arr = JSONArray()
        list.forEach { card ->
            arr.put(
                JSONObject()
                    .put("u", card.username)
                    .put("p", card.password)
                    .put("t", card.lastLoginAt)
                    .put("v", card.via),
            )
        }
        sp.edit().putString("hs_cards", arr.toString()).apply()
    }

    fun clearSession() {
        sp.edit()
            .remove("extension")
            .remove("password")
            .apply()
    }

    fun clearHotspotCredentials() {
        sp.edit()
            .remove("hs_user")
            .remove("hs_pass")
            .apply()
    }
}
