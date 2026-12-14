package live.zerolag.match.calltest.push

import live.zerolag.match.calltest.hotspot.HotspotHttp
import live.zerolag.match.calltest.log.AppLog
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class AndroidPushApi(
    apiBase: String,
    private val http: OkHttpClient = HotspotHttp.client,
) {
    private val root = publicRoot(apiBase)

    fun hello(): HelloResult? {
        val req = Request.Builder()
            .url("$root/android-push/hello")
            .get()
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache")
            .build()
        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                AppLog.e("push", "hello HTTP ${resp.code}")
                return null
            }
            val o = JSONObject(body.ifBlank { "{}" })
            val network = o.optString("network")
            val eventsObj = o.optJSONObject("events")
            val confirmed =
                o.optBoolean("ok", false) ||
                    network.equals("match", ignoreCase = true) ||
                    eventsObj != null
            if (!confirmed) {
                AppLog.e("push", "hello رفض التأكيد: $body")
                return null
            }
            val eventsJson = eventsObj ?: JSONObject()
            val events = mutableMapOf<String, EventTpl>()
            eventsJson.keys().forEach { key ->
                val e = eventsJson.optJSONObject(key) ?: return@forEach
                events[key] = EventTpl(
                    title = e.optString("title"),
                    body = e.optString("body"),
                    enabled = e.optBoolean("enabled", true),
                )
            }
            return HelloResult(
                brandName = o.optString("brandName", "Match"),
                events = events,
                raw = o.toString(),
            )
        }
    }

    fun register(deviceId: String, appVersion: String) {
        val json = JSONObject()
            .put("deviceId", deviceId)
            .put("appVersion", appVersion)
            .toString()
        val req = Request.Builder()
            .url("$root/android-push/register")
            .post(json.toRequestBody(JSON))
            .header("Accept", "application/json")
            .build()
        http.newCall(req).execute().use { }
    }

    fun pending(deviceId: String, after: String): List<PushItem> {
        val url = "$root/android-push/pending?deviceId=${enc(deviceId)}&after=${enc(after)}"
        val req = Request.Builder().url(url).get().header("Accept", "application/json").build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val arr = JSONArray(resp.body?.string().orEmpty().ifBlank { "[]" })
            return (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id")
                if (id.isBlank()) null
                else PushItem(
                    id = id,
                    title = o.optString("title"),
                    body = o.optString("body"),
                    createdAt = o.optString("createdAt"),
                )
            }
        }
    }

    fun ack(deviceId: String, after: String) {
        val json = JSONObject()
            .put("deviceId", deviceId)
            .put("after", after)
            .toString()
        val req = Request.Builder()
            .url("$root/android-push/ack")
            .post(json.toRequestBody(JSON))
            .build()
        http.newCall(req).execute().use { }
    }

    data class PushItem(
        val id: String,
        val title: String,
        val body: String,
        val createdAt: String,
    )

    data class EventTpl(
        val title: String,
        val body: String,
        val enabled: Boolean,
    )

    data class HelloResult(
        val brandName: String,
        val events: Map<String, EventTpl>,
        val raw: String,
    )

    private fun enc(raw: String): String = java.net.URLEncoder.encode(raw, "UTF-8")

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()

        private fun publicRoot(apiBase: String): String {
            val b = apiBase.trim().trimEnd('/')
            return when {
                b.endsWith("/api") -> "$b/public"
                b.contains("/api/public") -> b
                else -> "$b/api/public"
            }
        }
    }
}
