package live.zerolag.match.calltest.content

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class PublicLoginApi(
    private var apiBase: String,
    private val http: OkHttpClient = defaultClient(),
) {
    fun setApiBase(base: String) {
        apiBase = base.trim().trimEnd('/')
    }

    fun currentApiBase(): String = apiBase

    private fun publicRoot(): String {
        val b = apiBase.trim().trimEnd('/')
        return when {
            b.endsWith("/api") -> "$b/public"
            b.contains("/api/public") -> b
            else -> "$b/api/public"
        }
    }

    private fun serverOrigin(): String {
        val b = apiBase.trim().trimEnd('/')
        return b
            .removeSuffix("/api/public")
            .removeSuffix("/api")
            .trimEnd('/')
    }

    fun resolveAssetUrl(pathOrUrl: String?): String {
        if (pathOrUrl.isNullOrBlank()) return ""
        val trimmed = pathOrUrl.trim()
        if (trimmed.startsWith("data:") || trimmed.startsWith("blob:")) return trimmed
        val origin = serverOrigin()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return try {
                val u = java.net.URI(trimmed)
                val path = u.rawPath + (u.rawQuery?.let { "?$it" } ?: "")
                if (path.startsWith("/api/")) origin + path else trimmed
            } catch (_: Exception) {
                trimmed
            }
        }
        val rel = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
        return origin + rel
    }

    suspend fun loadAll(): LoginContentBundle = withContext(Dispatchers.IO) {
        coroutineScope {
            val brand = async { runCatching { fetchBrand() }.getOrDefault(BrandInfo()) }
            val ads = async { runCatching { fetchAds() }.getOrDefault(emptyList()) }
            val ticker = async { runCatching { fetchTicker() }.getOrDefault(emptyList()) }
            val features = async { runCatching { fetchFeatures() }.getOrDefault(emptyList()) }
            val speeds = async { runCatching { fetchSpeeds() }.getOrDefault(emptyList()) }
            val packages = async { runCatching { fetchPackages() }.getOrDefault(emptyList()) }
            val services = async { runCatching { fetchServices() }.getOrDefault(emptyList()) }
            val contacts = async { runCatching { fetchContacts() }.getOrDefault(emptyList()) }
            val agents = async { runCatching { fetchAgents(null, null) }.getOrDefault(emptyList()) }
            val security = async { runCatching { fetchSecurity() }.getOrDefault(SecurityConfig()) }
            val external = async { runCatching { fetchExternalAuth() }.getOrDefault(ExternalAuthConfig()) }
            val statusServices = async { runCatching { fetchStatusServices() }.getOrDefault(emptyList()) }

            LoginContentBundle(
                brand = brand.await(),
                ads = ads.await(),
                ticker = ticker.await(),
                features = features.await(),
                speeds = speeds.await(),
                packages = packages.await(),
                services = services.await(),
                contacts = contacts.await(),
                agents = agents.await(),
                security = security.await(),
                externalAuth = external.await(),
                statusServices = statusServices.await(),
                morePageUrl = "${serverOrigin()}/more",
            )
        }
    }

    suspend fun subscriberLogin(
        loginUrl: String,
        username: String,
        password: String,
        linkLogin: String,
        linkOrig: String,
        mac: String?,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val form = FormBody.Builder()
                .add("username", username)
                .add("password", password)
                .add("link-login", linkLogin)
                .add("link-orig", linkOrig)
            if (!mac.isNullOrBlank()) form.add("mac", mac)
            val req = Request.Builder().url(loginUrl).post(form.build()).build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("فشل دخول المشترك (${resp.code})")
                body
            }
        }
    }

    private fun getJson(path: String): String {
        val url = if (path.startsWith("http")) path else "${publicRoot()}$path"
        val req = Request.Builder().url(url).get().header("Accept", "application/json").build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} for $path")
            return resp.body?.string().orEmpty()
        }
    }

    private fun fetchBrand(): BrandInfo {
        val o = JSONObject(getJson("/login/brand"))
        return BrandInfo(
            name = o.optString("name"),
            logoUrl = resolveAssetUrl(o.optString("logoUrl")),
        )
    }

    private fun fetchAds(): List<ImageAd> {
        val arr = JSONArray(getJson("/login/ads"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ImageAd(
                url = resolveAssetUrl(o.optString("url")),
                link = o.optString("link"),
            )
        }
    }

    private fun fetchTicker(): List<String> {
        val arr = JSONArray(getJson("/login/ticker"))
        return (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
    }

    private fun fetchFeatures(): List<FeatureItem> {
        val arr = JSONArray(getJson("/login/features"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            FeatureItem(
                id = o.optString("id"),
                title = o.optString("title"),
                icon = o.optString("icon"),
                imageUrl = resolveAssetUrl(o.optString("imageUrl")),
            )
        }
    }

    private fun fetchSpeeds(): List<SpeedOption> {
        val arr = JSONArray(getJson("/speed"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SpeedOption(
                id = o.optString("id"),
                value = o.optString("value"),
                name = o.optString("name"),
                default = o.optBoolean("default"),
            )
        }
    }

    private fun fetchPackages(): List<PackageItem> {
        val arr = JSONArray(getJson("/login/packages"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            PackageItem(
                id = o.optString("id"),
                name = o.optString("name"),
                price = o.optDouble("price"),
                time = o.optString("time"),
                download = o.optString("download"),
                validity = o.optString("validity"),
            )
        }
    }

    private fun fetchServices(): List<ServiceItem> {
        val arr = JSONArray(getJson("/login/services"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ServiceItem(
                name = o.optString("name").ifBlank { o.optString("title") },
                url = o.optString("url").ifBlank { o.optString("link") },
                icon = resolveAssetUrl(
                    o.optString("icon").ifBlank {
                        o.optString("icon_url").ifBlank { o.optString("image") }
                    },
                ),
            )
        }
    }

    private fun fetchContacts(): List<ContactItem> {
        val arr = JSONArray(getJson("/login/contacts"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ContactItem(
                contactType = o.optString("contact_type"),
                display = o.optString("contact_type_display"),
                value = o.optString("value"),
                notes = o.optString("notes"),
            )
        }
    }

    suspend fun loadAgents(lat: Double? = null, lng: Double? = null): List<AgentItem> =
        withContext(Dispatchers.IO) { fetchAgents(lat, lng) }

    private fun fetchAgents(lat: Double?, lng: Double?): List<AgentItem> {
        val q = if (lat != null && lng != null) "?lat=$lat&lng=$lng" else ""
        val raw = getJson("/login/agents$q")
        val arr = when {
            raw.trim().startsWith("{") -> {
                val o = JSONObject(raw)
                o.optJSONArray("items") ?: o.optJSONArray("agents") ?: JSONArray()
            }
            else -> JSONArray(raw)
        }
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            AgentItem(
                name = o.optString("name").ifBlank { o.optString("agentName") },
                shop = o.optString("shop").ifBlank { o.optString("shopName") },
                address = o.optString("address"),
                phone = o.optString("phone").ifBlank { o.optString("phoneNumber") },
                region = o.optString("region").ifBlank { o.optString("area") },
                latitude = finiteCoord(o, "latitude"),
                longitude = finiteCoord(o, "longitude"),
                regionLatitude = finiteCoord(o, "regionLatitude"),
                regionLongitude = finiteCoord(o, "regionLongitude"),
                distanceKm = finiteCoord(o, "distanceKm"),
                regionDistanceKm = finiteCoord(o, "regionDistanceKm"),
            )
        }
    }

    private fun fetchSecurity(): SecurityConfig {
        val o = JSONObject(getJson("/login/security"))
        return SecurityConfig(
            enabled = o.optBoolean("enabled", true),
            tryCount = o.optInt("tryCount", 10),
            blockMinutes = o.optInt("blockMinutes", 2),
        )
    }

    private fun fetchExternalAuth(): ExternalAuthConfig {
        val o = JSONObject(getJson("/login/external-auth"))
        return ExternalAuthConfig(
            enabled = o.optBoolean("enabled", false),
            mode = o.optString("mode"),
            loginUrl = o.optString("loginUrl"),
            remoteUrl = o.optString("remoteUrl"),
            linkLabel = o.optString("linkLabel").ifBlank { "الدخول كمشترك" },
        )
    }

    private fun fetchStatusServices(): List<ServiceItem> {
        val arr = JSONArray(getJson("/status/services"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ServiceItem(
                name = o.optString("name").ifBlank { o.optString("title") },
                url = o.optString("url").ifBlank { o.optString("link") },
                icon = resolveAssetUrl(
                    o.optString("image").ifBlank {
                        o.optString("icon").ifBlank { o.optString("icon_url") }
                    },
                ),
            )
        }
    }

    private fun finiteCoord(o: JSONObject, key: String): Double? {
        if (!o.has(key) || o.isNull(key)) return null
        val v = o.optDouble(key, Double.NaN)
        return v.takeIf { it.isFinite() }
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()

        fun fromHost(host: String): PublicLoginApi {
            val h = host.trim().removePrefix("http://").removePrefix("https://")
                .substringBefore('/').substringBefore(':')
            return PublicLoginApi("http://$h:3001")
        }
    }
}
