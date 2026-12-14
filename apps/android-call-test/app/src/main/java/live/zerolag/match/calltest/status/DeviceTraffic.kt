package live.zerolag.match.calltest.status

import android.net.TrafficStats
import android.os.Process
import android.os.SystemClock

/** سرعة النقل الحالية من عدّاد الجهاز (TrafficStats) */
object DeviceTraffic {
    private var lastBytes = -1L
    private var lastAt = 0L
    @Volatile var speedLabel: String = "0 KB/s"
        private set

    fun tick() {
        val now = SystemClock.elapsedRealtime()
        val bytes = sampleBytes()
        if (bytes < 0L) {
            speedLabel = "—"
            return
        }
        if (lastBytes >= 0L && lastAt > 0L && now > lastAt) {
            val bps = (bytes - lastBytes).coerceAtLeast(0L) * 1000.0 / (now - lastAt).coerceAtLeast(1L)
            speedLabel = format(bps)
        }
        lastBytes = bytes
        lastAt = now
    }

    private fun sampleBytes(): Long {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        if (rx >= 0L && tx >= 0L) return rx + tx
        val uidRx = TrafficStats.getUidRxBytes(Process.myUid())
        val uidTx = TrafficStats.getUidTxBytes(Process.myUid())
        if (uidRx >= 0L && uidTx >= 0L) return uidRx + uidTx
        return -1L
    }

    private fun format(bps: Double): String {
        if (bps < 1024) return "${bps.toInt()} B/s"
        if (bps < 1024 * 1024) return "%.0f KB/s".format(bps / 1024.0)
        return "%.1f MB/s".format(bps / (1024.0 * 1024))
    }
}
