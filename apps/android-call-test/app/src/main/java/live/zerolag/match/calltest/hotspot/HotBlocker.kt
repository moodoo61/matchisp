package live.zerolag.match.calltest.hotspot

import live.zerolag.match.calltest.Prefs

/** حظر مؤقت بعد محاولات دخول فاشلة — مكافئ hotBlocker.js */
class HotBlocker(private val prefs: Prefs) {
    var enabled: Boolean = true
    var tryCount: Int = 10
    var blockMinutes: Int = 2

    fun applyConfig(enabled: Boolean, tryCount: Int, blockMinutes: Int) {
        this.enabled = enabled
        if (tryCount >= 1) this.tryCount = tryCount
        if (blockMinutes >= 1) this.blockMinutes = blockMinutes
    }

    fun isBlocked(now: Long = System.currentTimeMillis()): Boolean {
        if (!enabled) return false
        val until = prefs.blockUntilMs
        return until > now
    }

    fun remainingMs(now: Long = System.currentTimeMillis()): Long {
        return (prefs.blockUntilMs - now).coerceAtLeast(0)
    }

    fun registerFailure(now: Long = System.currentTimeMillis()) {
        if (!enabled) return
        val next = prefs.failCount + 1
        prefs.failCount = next
        if (next >= tryCount) {
            prefs.blockUntilMs = now + blockMinutes * 60_000L
            prefs.failCount = 0
        }
    }

    fun registerSuccess() {
        prefs.failCount = 0
        prefs.blockUntilMs = 0L
    }
}
