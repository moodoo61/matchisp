package live.zerolag.match.calltest.secure

import java.util.concurrent.atomic.AtomicLong

/** حالة نفق L2TP داخل عملية التطبيق — مستقلة عن جلسة الهوتسبوت */
object SecureSession {
    @Volatile var connected: Boolean = false
        private set
    @Volatile var host: String = ""
        private set
    @Volatile var assignedIp: String = ""
        private set
    @Volatile var username: String = ""
        private set
    @Volatile var connectedAt: Long = 0L
        private set
    private val bytesDown = AtomicLong(0)
    private val bytesUp = AtomicLong(0)

    fun markConnected(host: String, assignedIp: String, username: String) {
        this.connected = true
        this.host = host
        this.assignedIp = assignedIp
        this.username = username
        this.connectedAt = System.currentTimeMillis()
        bytesDown.set(0)
        bytesUp.set(0)
    }

    fun addTraffic(down: Int, up: Int) {
        if (down > 0) bytesDown.addAndGet(down.toLong())
        if (up > 0) bytesUp.addAndGet(up.toLong())
    }

    fun elapsedLabel(): String {
        if (!connected || connectedAt <= 0L) return "—"
        val sec = ((System.currentTimeMillis() - connectedAt) / 1000L).coerceAtLeast(0)
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    fun downloadedBytes(): Long = bytesDown.get()

    fun downloadLabel(): String = formatBytes(bytesDown.get())

    private fun formatBytes(n: Long): String {
        if (n < 1024) return "$n ب"
        if (n < 1024 * 1024) return "%.1f كب".format(n / 1024.0)
        if (n < 1024L * 1024 * 1024) return "%.1f مب".format(n / (1024.0 * 1024))
        return "%.2f جب".format(n / (1024.0 * 1024 * 1024))
    }

    fun markDisconnected() {
        connected = false
        host = ""
        assignedIp = ""
        username = ""
        connectedAt = 0L
        bytesDown.set(0)
        bytesUp.set(0)
    }
}
