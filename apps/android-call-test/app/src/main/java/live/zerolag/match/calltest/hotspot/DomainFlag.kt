package live.zerolag.match.calltest.hotspot

/** لاحقة بروفايل MikroTik لمنع التحديثات — نمط الملكي */
object DomainFlag {
    const val FLAG_ON = "*yes**"
    const val FLAG_OFF = "*no**"
    const val SPEED_CARDS = "cards"

    fun normalizeSpeed(speed: String): String {
        val speedOnly = speed.trim().substringBefore('|')
        return if (speedOnly.isEmpty() || speedOnly.equals(SPEED_CARDS, ignoreCase = true)) "" else speedOnly
    }

    fun isCards(speed: String): Boolean = normalizeSpeed(speed).isEmpty()

    fun buildDomain(speed: String, blockUpdates: Boolean): String {
        val speedOnly = normalizeSpeed(speed)
        if (speedOnly.isEmpty()) return ""
        return speedOnly + "|" + if (blockUpdates) FLAG_ON else FLAG_OFF
    }
}
