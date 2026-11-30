package live.zerolag.match.calltest.hotspot

import org.json.JSONObject

/** حقول صفحة الحالة من متغيرات servlet MikroTik */
data class StatusFields(
    val username: String = "",
    val ip: String = "",
    val mac: String = "",
    val sessionTimeLeft: String = "",
    val uptime: String = "",
    val remainBytes: String = "",
    val bytesOut: String = "",
    val bytesIn: String = "",
) {
    fun displayOrDash(value: String): String {
        val v = value.trim()
        if (v.isEmpty() || v.startsWith("\$(") || v == "none" || v == "---") return "—"
        return v
    }
}

object StatusFieldsParser {
    fun parse(html: String, apiJson: String? = null): StatusFields {
        val fromComment = parseMatchStatusComment(html)
        val fromHtml = parseHtml(html)
        val fromData = parseDataAttrs(html)
        val fromApi = apiJson?.let { parseApiJson(it) } ?: StatusFields()
        return merge(fromComment, fromHtml, fromData, fromApi)
    }

    fun parseApiJson(json: String): StatusFields? {
        val fromObj = try {
            val o = JSONObject(sanitizeJson(json))
            if (!o.has("captive") && !o.has("ip") && !o.has("username")) null
            else StatusFields(
                username = clean(o.optString("username")),
                ip = clean(o.optString("ip")),
                mac = clean(o.optString("mac")),
                sessionTimeLeft = clean(o.optString("session-time-left")).ifBlank {
                    if (o.has("seconds-remaining")) formatMtDuration(o.optLong("seconds-remaining")) else ""
                },
                uptime = clean(o.optString("uptime")),
                remainBytes = clean(
                    o.optString("remain-bytes-total-nice").ifBlank {
                        o.optString("remain-bytes-total").ifBlank {
                            o.optLong("bytes-remaining").takeIf { it > 0L }?.let { formatBytes(it) }.orEmpty()
                        }
                    },
                ),
                bytesOut = clean(o.optString("bytes-out-nice").ifBlank { o.optString("bytes-out") }),
                bytesIn = clean(o.optString("bytes-in-nice").ifBlank { o.optString("bytes-in") }),
            )
        } catch (_: Exception) {
            null
        }
        if (fromObj != null) return fromObj
        return parseApiJsonLoose(json)
    }

    private fun parseApiJsonLoose(json: String): StatusFields? {
        if (!json.contains("username") && !json.contains("captive") && !json.contains("uptime")) return null
        fun quoted(name: String): String {
            val re = Regex(""""$name"\s*:\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
            return clean(re.find(json)?.groupValues?.getOrNull(1).orEmpty())
        }
        fun number(name: String): Long? {
            val re = Regex(""""$name"\s*:\s*(-?\d+)""", RegexOption.IGNORE_CASE)
            return re.find(json)?.groupValues?.getOrNull(1)?.toLongOrNull()
        }
        return StatusFields(
            username = quoted("username"),
            ip = quoted("ip"),
            mac = quoted("mac"),
            sessionTimeLeft = quoted("session-time-left").ifBlank {
                number("seconds-remaining")?.let { formatMtDuration(it) }.orEmpty()
            },
            uptime = quoted("uptime"),
            remainBytes = quoted("remain-bytes-total-nice").ifBlank {
                quoted("remain-bytes-total").ifBlank {
                    number("bytes-remaining")?.let { formatBytes(it) }.orEmpty()
                }
            },
            bytesOut = quoted("bytes-out-nice").ifBlank { quoted("bytes-out") },
            bytesIn = quoted("bytes-in-nice").ifBlank { quoted("bytes-in") },
        )
    }

    private fun sanitizeJson(json: String): String =
        json.replace(Regex(",\\s*([}\\]])"), "$1")

    private fun parseMatchStatusComment(html: String): StatusFields {
        val m = Regex(
            """MATCH_STATUS\|([^|]*)\|([^|]*)\|([^|]*)\|([^|]*)\|([^|]*)\|([^|]*)\|([^|]*)""",
        ).find(html) ?: return StatusFields()
        val g = m.groupValues
        return StatusFields(
            username = clean(g[1]),
            ip = clean(g[2]),
            uptime = clean(g[3]),
            sessionTimeLeft = clean(g[4]),
            bytesOut = clean(g[5]),
            remainBytes = clean(g[6]),
            bytesIn = clean(g[7]),
        )
    }

    private fun parseDataAttrs(html: String): StatusFields {
        fun attr(name: String): String {
            val re = Regex(
                """id=["']mtStatus["'][\s\S]*?data-$name=["']([^"']*)["']""",
                RegexOption.IGNORE_CASE,
            )
            return clean(re.find(html)?.groupValues?.getOrNull(1).orEmpty())
        }
        return StatusFields(
            username = attr("username"),
            ip = attr("ip"),
            mac = attr("mac"),
            sessionTimeLeft = attr("session-time-left"),
            uptime = attr("uptime"),
            remainBytes = attr("remain-bytes-total-nice").ifBlank { attr("remain-bytes-total") },
            bytesOut = attr("bytes-out-nice"),
            bytesIn = attr("bytes-in-nice"),
        )
    }

    private fun parseHtml(html: String): StatusFields {
        val username = HotspotSessionClient.extractUsername(html).orEmpty()
            .ifBlank { byId(html, "usernameDisplay").orEmpty() }
            .ifBlank { byId(html, "currentUsername", attr = true).orEmpty() }
            .ifBlank { statusValueAfter(html, "اسم المستخدم").orEmpty() }
        val ip = statusValueAfter(html, "عنوان IP")
            ?.takeIf { IPV4.matches(it) }
            ?: firstIpv4After(html, "عنوان IP")
            ?: firstIpv4After(html, "IP address")
            ?: ""
        val timePair = splitPair(
            statusValueAfter(html, "مدة الاتصال")
                ?: statusValueAfter(html, "الوقت المتبقي")
                ?: statusValueAfter(html, "connected"),
        )
        val bytesPair = splitPair(
            statusValueAfter(html, "البيانات المحملة")
                ?: statusValueAfter(html, "bytes"),
        )
        val timeLeft = byId(html, "sessionTimeLeft").orEmpty()
            .ifBlank { timePair.first }
            .ifBlank { mtDurationNear(html, "session-time-left") }
        val uptime = uptimeFrom(html)
            .ifBlank { timePair.second }
            .ifBlank { mtDurationNear(html, "uptime") }
        val remain = byId(html, "remainBytesDisplay").orEmpty()
            .ifBlank { bytesPair.first }
        val bytesOut = bytesOutFrom(html)
            .ifBlank { bytesPair.second }
            .ifBlank { niceBytesNear(html, "bytes-out-nice") }
        val card = sliceAround(html, "status-card")
            ?: sliceAround(html, "مدة الاتصال")
            ?: html
        val durations = DURATION.findAll(card).map { it.value }.distinct().toList()
        val byteVals = BYTES.findAll(card).map { it.value }.distinct().toList()
        return StatusFields(
            username = username,
            ip = ip,
            sessionTimeLeft = timeLeft.ifBlank { durations.getOrNull(0).orEmpty() },
            uptime = uptime.ifBlank { durations.getOrNull(1) ?: durations.getOrNull(0).orEmpty() },
            remainBytes = remain.ifBlank { byteVals.getOrNull(0).orEmpty() },
            bytesOut = bytesOut.ifBlank { byteVals.getOrNull(1) ?: byteVals.getOrNull(0).orEmpty() },
        )
    }

    private val DURATION = Regex("""\b\d+[wdhms](?:\d+[wdhms])*\b""", RegexOption.IGNORE_CASE)
    private val BYTES = Regex("""\b\d+(?:\.\d+)?\s*[KMGT]i?B\b""", RegexOption.IGNORE_CASE)

    private fun sliceAround(html: String, marker: String, window: Int = 4000): String? {
        val idx = html.indexOf(marker, ignoreCase = true)
        if (idx < 0) return null
        return html.substring(idx, (idx + window).coerceAtMost(html.length))
    }

    private fun splitPair(raw: String?): Pair<String, String> {
        if (raw.isNullOrBlank()) return "" to ""
        val parts = raw.split("/").map { clean(it) }.filter { it.isNotEmpty() }
        return (parts.getOrNull(0) ?: "") to (parts.getOrNull(1) ?: "")
    }

    private val IPV4 = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")

    private fun merge(vararg parts: StatusFields): StatusFields {
        fun pick(sel: (StatusFields) -> String) =
            parts.map(sel).firstOrNull { it.isNotBlank() && !it.startsWith("\$(") }.orEmpty()
        return StatusFields(
            username = pick { it.username },
            ip = pick { it.ip },
            mac = pick { it.mac },
            sessionTimeLeft = pick { it.sessionTimeLeft },
            uptime = pick { it.uptime },
            remainBytes = pick { it.remainBytes },
            bytesOut = pick { it.bytesOut },
            bytesIn = pick { it.bytesIn },
        )
    }

    private fun byId(html: String, id: String, attr: Boolean = false): String? {
        val inner = if (attr) {
            Regex(
                """id=["']$id["'][^>]*value=["']([^"']*)["']""",
                RegexOption.IGNORE_CASE,
            ).find(html)?.groupValues?.getOrNull(1)
        } else {
            Regex(
                """id=["']$id["'][^>]*>([^<]*)""",
                RegexOption.IGNORE_CASE,
            ).find(html)?.groupValues?.getOrNull(1)
        }
        return inner?.let { clean(it) }?.takeIf { it.isNotEmpty() }
    }

    private fun statusValueAfter(html: String, label: String): String? {
        val idx = html.indexOf(label)
        if (idx < 0) return null
        val slice = html.substring(idx, (idx + 1200).coerceAtMost(html.length))
        val raw = Regex(
            """class=["']status-value["'][^>]*>([\s\S]*?)</div>""",
            RegexOption.IGNORE_CASE,
        ).find(slice)?.groupValues?.getOrNull(1) ?: return null
        return clean(stripTags(raw)).takeIf { it.isNotEmpty() }
    }

    private fun firstIpv4After(html: String, label: String): String? {
        val idx = html.indexOf(label)
        val slice = if (idx >= 0) {
            html.substring(idx, (idx + 1200).coerceAtMost(html.length))
        } else html
        return Regex("""\b(\d{1,3}(?:\.\d{1,3}){3})\b""").find(slice)?.groupValues?.getOrNull(1)
            ?.takeIf { it != "0.0.0.0" && !it.startsWith("127.") }
    }

    private fun uptimeFrom(html: String): String {
        val fromSpan = Regex(
            """id=["']sessionTimeLeft["'][^>]*>[\s\S]*?</span>\s*<span[^>]*>\s*/\s*([^<]+)""",
            RegexOption.IGNORE_CASE,
        ).find(html)?.groupValues?.getOrNull(1)?.let { clean(it) }.orEmpty()
        if (fromSpan.isNotBlank()) return fromSpan
        return Regex(
            """/\$\(uptime\)|/ (\d+[wdhms](?:\d+[wdhms])*)""",
            RegexOption.IGNORE_CASE,
        ).find(html)?.groupValues?.getOrNull(1)?.let { clean(it) }.orEmpty()
    }

    private fun bytesOutFrom(html: String): String {
        return Regex(
            """id=["']remainBytesDisplay["'][^>]*>[\s\S]*?</span>\s*/\s*([^<]+)""",
            RegexOption.IGNORE_CASE,
        ).find(html)?.groupValues?.getOrNull(1)?.let { clean(it) }.orEmpty()
    }

    private fun mtDurationNear(html: String, key: String): String {
        return Regex(
            """$key["'\s:>]+(\d+[wdhms](?:\d+[wdhms])*)""",
            RegexOption.IGNORE_CASE,
        ).find(html)?.groupValues?.getOrNull(1).orEmpty()
    }

    private fun niceBytesNear(html: String, key: String): String {
        return Regex(
            """$key["'\s:>]+([0-9.]+\s*[KMGT]?i?B|[0-9]{2,})""",
            RegexOption.IGNORE_CASE,
        ).find(html)?.groupValues?.getOrNull(1).orEmpty()
    }

    private fun stripTags(html: String): String =
        html.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()

    private fun clean(raw: String): String {
        val v = raw.trim()
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
        if (v.isEmpty() || v.startsWith("\$(") || v == "none" || v == "---") return ""
        return v
    }

    fun formatMtDuration(secs: Long): String {
        if (secs <= 0L) return ""
        val d = secs / 86400
        val h = (secs % 86400) / 3600
        val m = (secs % 3600) / 60
        val s = secs % 60
        return buildString {
            if (d > 0) append("${d}d")
            if (h > 0) append("${h}h")
            if (m > 0) append("${m}m")
            if (s > 0 || isEmpty()) append("${s}s")
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0) return ""
        val units = arrayOf("B", "KiB", "MiB", "GiB", "TiB")
        var v = bytes.toDouble()
        var i = 0
        while (v >= 1024 && i < units.lastIndex) {
            v /= 1024
            i++
        }
        return if (i == 0) "${bytes}${units[i]}" else "%.1f%s".format(v, units[i])
    }
}
