package live.zerolag.match.calltest.hotspot

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request

class HotspotSessionClient {
    suspend fun probe(gateway: GatewayResolver.Result): MikroTikStatus = withContext(Dispatchers.IO) {
        val apiJson = runCatching { HotspotHttp.getUtf8("${gateway.baseUrl}/api.json") }.getOrNull()
        if (!apiJson.isNullOrBlank()) {
            val captive = MatchNetworkProbe.parseCaptive(apiJson)
            if (captive != null) {
                val loggedIn = !captive.captive
                val user = if (loggedIn) {
                    runCatching { extractUsername(HotspotHttp.getUtf8(gateway.statusUrl)) }.getOrNull()
                } else null
                return@withContext MikroTikStatus(loggedIn = loggedIn, username = user, htmlSnippet = apiJson.take(200))
            }
        }
        val statusHtml = HotspotHttp.getUtf8(gateway.statusUrl)
        val status = parseStatus(statusHtml)
        if (status.loggedIn) return@withContext status
        MikroTikStatus(loggedIn = false, username = null, htmlSnippet = statusHtml.take(200))
    }

    suspend fun fetchLoginContext(gateway: GatewayResolver.Result): MikroTikLoginContext =
        withContext(Dispatchers.IO) {
            val bytes = HotspotHttp.get(gateway.loginUrl)
            val utf8 = String(bytes, Charsets.UTF_8)
            val latin = String(bytes, Charsets.ISO_8859_1)
            parseLoginContext(utf8, latin, gateway.loginUrl)
        }

    suspend fun fetchStatusFields(gateway: GatewayResolver.Result): StatusFields =
        withContext(Dispatchers.IO) {
            val html = runCatching { HotspotHttp.getUtf8(gateway.statusUrl) }.getOrDefault("")
            val apiJson = runCatching { HotspotHttp.getUtf8("${gateway.baseUrl}/api.json") }.getOrNull()
            val parsed = StatusFieldsParser.parse(html, apiJson)
            parsed.copy(
                username = parsed.username.ifBlank { extractUsername(html).orEmpty() },
            )
        }

    suspend fun login(
        gateway: GatewayResolver.Result,
        username: String,
        password: String,
        domain: String,
        dst: String = "",
        remember: Boolean = false,
    ): Result<MikroTikStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = HotspotHttp.get(gateway.loginUrl)
            val utf8 = String(bytes, Charsets.UTF_8)
            val latin = String(bytes, Charsets.ISO_8859_1)
            val ctx = parseLoginContext(utf8, latin, gateway.loginUrl)
            val chap = ChapMd5.extract(latin) ?: ChapMd5.extract(utf8)
            val action = ctx.loginAction.ifBlank { gateway.loginUrl }
            val user = normalizeDigits(username)

            fun post(passwordField: String): Pair<Boolean, String> {
                val form = FormBody.Builder()
                    .add("username", user)
                    .add("password", passwordField)
                    .add("dst", dst.ifBlank { ctx.linkOrig.orEmpty() })
                    .add("popup", "true")
                if (domain.isNotBlank()) form.add("domain", domain)
                if (remember) form.add("cookie", "yes")
                val req = Request.Builder()
                    .url(action)
                    .post(form.build())
                    .header("Accept", "text/html,application/xhtml+xml")
                    .header("Referer", gateway.loginUrl)
                    .build()
                HotspotHttp.client.newCall(req).execute().use { resp ->
                    resp.body?.bytes()
                }
                val seen = awaitSession(gateway)
                if (seen != null) return true to ""
                val loginPage = runCatching { HotspotHttp.getUtf8(gateway.loginUrl) }.getOrNull().orEmpty()
                val msg = extractError(loginPage) ?: "فشل تسجيل الدخول"
                return false to msg
            }

            val attempts = mutableListOf<String>()
            if (password.isEmpty()) {
                attempts += password
            } else if (chap != null && chap.usable) {
                attempts += ChapMd5.hash(chap.id, password, chap.challenge)
                attempts += password
            } else {
                attempts += password
            }
            var lastErr = "فشل تسجيل الدخول"
            for (passwordField in attempts) {
                val (ok, err) = post(passwordField)
                if (ok) {
                    val fields = runCatching {
                        StatusFieldsParser.parse(
                            HotspotHttp.getUtf8(gateway.statusUrl),
                            runCatching { HotspotHttp.getUtf8("${gateway.baseUrl}/api.json") }.getOrNull(),
                        )
                    }.getOrNull()
                    HotspotSession.markLoggedIn(
                        gateway.gateway,
                        gateway.baseUrl,
                        fields?.username?.takeIf { it.isNotBlank() } ?: user,
                    )
                    return@runCatching MikroTikStatus(true, fields?.username ?: user)
                }
                lastErr = err
            }
            error(lastErr)
        }
    }

    suspend fun logout(gateway: GatewayResolver.Result, eraseCookie: Boolean): Unit =
        withContext(Dispatchers.IO) {
            val url = if (eraseCookie) "${gateway.logoutUrl}?erase-cookie=yes" else gateway.logoutUrl
            runCatching { HotspotHttp.get(url) }
            HotspotSession.markLoggedOut()
        }

    suspend fun changeSpeed(
        gateway: GatewayResolver.Result,
        username: String,
        password: String,
        domain: String,
    ): Result<MikroTikStatus> = login(gateway, username, password, domain)

    companion object {
        fun parseStatus(html: String): MikroTikStatus {
            val loggedIn = looksLoggedIn(html)
            return MikroTikStatus(
                loggedIn = loggedIn,
                username = extractUsername(html),
                htmlSnippet = html.take(300),
            )
        }

        fun isRealUser(value: String?): Boolean {
            val v = value?.trim().orEmpty()
            return v.isNotEmpty() && !v.startsWith("$(") && v != "---" && v != "none"
        }

        fun awaitSession(gateway: GatewayResolver.Result): String? {
            repeat(5) { attempt ->
                val api = runCatching { HotspotHttp.getUtf8("${gateway.baseUrl}/api.json") }.getOrNull()
                val status = runCatching { HotspotHttp.getUtf8(gateway.statusUrl) }.getOrNull()
                val captive = api?.let { MatchNetworkProbe.parseCaptive(it) }
                val user = listOf(
                    api?.let { StatusFieldsParser.parseApiJson(it)?.username },
                    status?.let { extractUsername(it) },
                ).firstOrNull { isRealUser(it) }
                if (captive?.captive == false || user != null) return user ?: ""
                if (attempt < 4) Thread.sleep(450)
            }
            return null
        }

        fun looksLoggedIn(html: String): Boolean {
            if (html.isBlank()) return false
            val lower = html.lowercase()
            if (Regex(""""captive"\s*:\s*false""").containsMatchIn(html)) return true
            if (lower.contains("id=\"currentusername\"")) {
                val u = extractUsername(html)
                if (!u.isNullOrBlank()) return true
            }
            if (lower.contains("متصل بنجاح") && !lower.contains("login-form")) return true
            if (lower.contains("logout-button") || lower.contains("تسجيل الخروج")) {
                if (!lower.contains("أدخل رقم الكرت") && !lower.contains("login-form")) return true
            }
            return false
        }

        fun extractUsername(html: String): String? {
            Regex(
                """id=["']currentUsername["'][^>]*value=["']([^"']*)["']""",
                RegexOption.IGNORE_CASE,
            ).find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("$(") }?.let { return it }

            Regex(
                """id=["']usernameDisplay["'][^>]*>([^<]+)""",
                RegexOption.IGNORE_CASE,
            ).find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("$(") }?.let { return it }

            Regex("""MATCH_STATUS\|([^|]*)\|""")
                .find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("$(") }?.let { return it }

            Regex(""""username"\s*:\s*"([^"]+)"""")
                .find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("$(") }?.let { return it }

            return null
        }

        fun parseLoginContext(utf8: String, latin: String, fallbackLoginUrl: String): MikroTikLoginContext {
            val html = utf8
            val action = Regex(
                """<form[^>]*name=["']login["'][^>]*action=["']([^"']+)["']""",
                RegexOption.IGNORE_CASE,
            ).find(html)?.groupValues?.getOrNull(1)
                ?: Regex(
                    """<form[^>]*id=["']loginForm["'][^>]*action=["']([^"']+)["']""",
                    RegexOption.IGNORE_CASE,
                ).find(html)?.groupValues?.getOrNull(1)
                ?: fallbackLoginUrl

            val chapRe = Regex(
                """hexMD5\(\s*['"]([\s\S]*?)['"]\s*\+\s*document\.login\.password\.value\s*\+\s*['"]([\s\S]*?)['"]\s*\)""",
                RegexOption.IGNORE_CASE,
            )
            val chap = chapRe.find(latin) ?: chapRe.find(utf8)

            val mac = Regex(
                """name=["']mac["'][^>]*value=["']([^"']*)["']""",
                RegexOption.IGNORE_CASE,
            ).find(html)?.groupValues?.getOrNull(1)

            val linkLogin = Regex(
                """name=["']link-login["'][^>]*value=["']([^"']*)["']""",
                RegexOption.IGNORE_CASE,
            ).find(html)?.groupValues?.getOrNull(1)

            val linkOrig = Regex(
                """name=["']dst["'][^>]*value=["']([^"']*)["']""",
                RegexOption.IGNORE_CASE,
            ).find(html)?.groupValues?.getOrNull(1)
                ?: Regex(
                    """name=["']link-orig["'][^>]*value=["']([^"']*)["']""",
                    RegexOption.IGNORE_CASE,
                ).find(html)?.groupValues?.getOrNull(1)

            return MikroTikLoginContext(
                loginAction = absolutize(action, fallbackLoginUrl),
                chapId = chap?.groupValues?.getOrNull(1),
                chapChallenge = chap?.groupValues?.getOrNull(2),
                mac = mac,
                linkLogin = linkLogin,
                linkOrig = linkOrig,
                error = extractError(utf8),
            )
        }

        fun extractError(html: String): String? {
            val raw = Regex(
                """(?:error-alert-message|id=["']errorMessageText["'])[^>]*>([^<]+)""",
                RegexOption.IGNORE_CASE,
            ).find(html)?.groupValues?.getOrNull(1)?.trim()
            val cleaned = when {
                !raw.isNullOrBlank() && !raw.contains("$(") -> decodeEntities(raw)
                else -> null
            }
            if (!cleaned.isNullOrBlank()) return translateMikroTik(cleaned)

            val lower = html.lowercase()
            val key = when {
                "invalid username or password" in lower -> "invalid username or password"
                "invalid password" in lower -> "invalid password"
                "invalid username" in lower -> "invalid username"
                "simultaneous session" in lower -> "simultaneous session limit reached"
                "session limit" in lower -> "session limit reached"
                "uptime limit" in lower -> "uptime limit reached"
                "traffic limit" in lower || "transfer limit" in lower -> "traffic limit reached"
                "access denied" in lower -> "access denied"
                "account expired" in lower -> "account expired"
                "user not found" in lower -> "user not found"
                else -> return null
            }
            return translateMikroTik(key)
        }

        private fun translateMikroTik(text: String): String {
            val map = mapOf(
                "invalid username or password" to "اسم المستخدم أو كلمة المرور غير صحيحة",
                "invalid password" to "كلمة المرور غير صحيحة",
                "invalid username" to "اسم المستخدم غير صحيح",
                "simultaneous session limit reached" to "تم الوصول للحد الأقصى للجلسات المتزامنة",
                "session limit reached" to "تم الوصول للحد الأقصى للجلسات",
                "maximum session count reached" to "تم الوصول للحد الأقصى لعدد الجلسات",
                "uptime limit reached" to "انتهى وقت الاتصال المسموح",
                "transfer limit reached" to "تم الوصول للحد الأقصى لنقل البيانات",
                "traffic limit reached" to "تم الوصول للحد الأقصى لحركة البيانات",
                "bandwidth limit reached" to "تم الوصول للحد الأقصى لسرعة النقل",
                "access denied at this time" to "الدخول ممنوع في هذا الوقت",
                "access denied" to "الدخول ممنوع",
                "account expired" to "انتهت صلاحية الحساب",
                "account disabled" to "الحساب معطل",
                "user disabled" to "المستخدم معطل",
                "user not found" to "المستخدم غير موجود",
                "no valid profile found" to "لم يتم العثور على ملف تعريف صالح",
            )
            val t = text.trim()
            return map[t] ?: map[t.lowercase()] ?: t
        }

        private fun normalizeDigits(s: String): String = buildString(s.length) {
            s.forEach { c ->
                when (c) {
                    in '٠'..'٩' -> append('0' + (c - '٠'))
                    in '۰'..'۹' -> append('0' + (c - '۰'))
                    else -> append(c)
                }
            }
        }

        private fun decodeEntities(raw: String): String {
            return raw
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
        }

        private fun absolutize(action: String, baseLoginUrl: String): String {
            val a = action.trim()
            if (a.startsWith("http://") || a.startsWith("https://")) return a
            val base = baseLoginUrl.removeSuffix("/login").removeSuffix("/")
            return if (a.startsWith("/")) "$base$a" else "$base/$a"
        }
    }
}
