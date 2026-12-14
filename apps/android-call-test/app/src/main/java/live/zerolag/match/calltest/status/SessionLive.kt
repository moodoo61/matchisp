package live.zerolag.match.calltest.status

import android.content.Context
import live.zerolag.match.calltest.hotspot.HotspotSession
import live.zerolag.match.calltest.hotspot.StatusFields
import live.zerolag.match.calltest.secure.SecureSession
import live.zerolag.match.calltest.ui.widget.WifiMeterView

/** آخر قيم الجلسة لشريط الإشعارات — بالإنجليزية */
object SessionLive {
    @Volatile private var timeLeft = "-"
    @Volatile private var uptime = "-"
    @Volatile private var remainBytes = "-"
    @Volatile private var downloaded = "-"

    fun publish(fields: StatusFields) {
        timeLeft = englishTime(dash(fields.sessionTimeLeft))
        uptime = englishTime(dash(fields.uptime))
        remainBytes = englishBytes(dash(fields.remainBytes))
        downloaded = englishBytes(dash(fields.bytesOut.ifBlank { fields.bytesIn }))
    }

    fun tick() {
        DeviceTraffic.tick()
    }

    fun statusLabel(): String = when {
        SecureSession.connected -> "VPN"
        HotspotSession.authenticated -> "On"
        else -> "Off"
    }

    fun ssidLabel(context: Context): String =
        WifiMeterView.readSsid(context).ifBlank { "-" }

    fun durationLabel(): String = if (SecureSession.connected) {
        SecureSession.elapsedLabel()
    } else {
        uptime
    }

    fun remainTimeLabel(): String = if (SecureSession.connected) "-" else timeLeft

    fun downloadLabel(): String = if (SecureSession.connected) {
        englishBytes(SecureSession.downloadLabel())
    } else {
        downloaded
    }

    fun remainBytesLabel(): String = if (SecureSession.connected) "-" else remainBytes

    private fun dash(raw: String): String {
        val v = raw.trim()
        return if (v.isEmpty() || v.startsWith("\$(") || v == "none" || v == "---" || v == "—") "-" else v
    }

    private fun englishTime(raw: String): String {
        if (raw == "-") return raw
        return raw
            .replace("ساعة", "h")
            .replace("ساعات", "h")
            .replace("دقيقة", "m")
            .replace("دقائق", "m")
            .replace("ثانية", "s")
            .replace("ثواني", "s")
            .replace(" ", "")
    }

    private fun englishBytes(raw: String): String {
        if (raw == "-" || raw.isBlank()) return "-"
        val t = raw.trim().replace(',', '.')
        val m = Regex(
            """([\d.]+)\s*(جب|مب|كب|ب|Gi?B|Mi?B|Ki?B|TB|GB|MB|KB|B)""",
            RegexOption.IGNORE_CASE,
        ).find(t)
        if (m != null) {
            val n = m.groupValues[1]
            val unit = when (m.groupValues[2].lowercase()) {
                "جب", "gb", "gib" -> "GB"
                "مب", "mb", "mib" -> "MB"
                "كب", "kb", "kib" -> "KB"
                else -> "B"
            }
            return "$n $unit"
        }
        return t
            .replace(" كيبيبايت", " KB")
            .replace(" مبيبايت", " MB")
            .replace(" جيبيبايت", " GB")
            .replace(" كب", " KB")
            .replace(" مب", " MB")
            .replace(" جب", " GB")
            .replace(" ب", " B")
    }
}
