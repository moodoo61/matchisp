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
        get() = sp.getBoolean("hs_remember", true)
        set(value) = sp.edit().putBoolean("hs_remember", value).apply()

    var blockUpdates: Boolean
        get() = sp.getBoolean("hs_block_updates", false)
        set(value) = sp.edit().putBoolean("hs_block_updates", value).apply()

    var failCount: Int
        get() = sp.getInt("hs_fail_count", 0)
        set(value) = sp.edit().putInt("hs_fail_count", value).apply()

    var blockUntilMs: Long
        get() = sp.getLong("hs_block_until", 0L)
        set(value) = sp.edit().putLong("hs_block_until", value).apply()

    data class SavedCard(
        val username: String,
        val password: String,
        val lastLoginAt: Long,
    )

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
                )
            }.sortedByDescending { it.lastLoginAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCard(username: String, password: String) {
        val u = username.trim()
        if (u.isEmpty()) return
        val list = cardHistory().filterNot { it.username == u }.toMutableList()
        list.add(0, SavedCard(u, password, System.currentTimeMillis()))
        while (list.size > 12) list.removeAt(list.lastIndex)
        val arr = JSONArray()
        list.forEach { card ->
            arr.put(
                JSONObject()
                    .put("u", card.username)
                    .put("p", card.password)
                    .put("t", card.lastLoginAt),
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
