package live.zerolag.match.calltest.secure

/** إعداد اتصال L2TP من match-config — دومين مستقل عن hotspotHost */
data class L2tpSettings(
    val host: String,
    val port: Int = 1701,
    /** مفتاح IPsec مخفي (zerolink) — لا يُعرض في الواجهة */
    val ipsecSecret: String = ZEROLINK,
) {
    val ready: Boolean get() = host.isNotBlank() && port in 1..65535

    companion object {
        const val ZEROLINK = "zerolink"

        fun parseHost(raw: String): String {
            return raw.trim()
                .removePrefix("http://")
                .removePrefix("https://")
                .removePrefix("l2tp://")
                .substringBefore('/')
                .substringBefore(':')
                .trim()
        }
    }
}
