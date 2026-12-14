package live.zerolag.match.calltest.secure

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.log.AppLog
import live.zerolag.match.calltest.hotspot.CaptivePortalAck
import live.zerolag.match.calltest.hotspot.HotspotSession
import live.zerolag.match.calltest.hotspot.WifiNetwork
import live.zerolag.match.calltest.secure.l2tp.L2tpClient
import live.zerolag.match.calltest.ui.status.HomeActivity
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetAddress

class L2tpVpnService : VpnService() {
    private var tun: ParcelFileDescriptor? = null
    private var client: L2tpClient? = null
    private var worker: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                stopTunnel()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CONNECT -> startTunnel(intent)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopTunnel()
        super.onDestroy()
    }

    private fun startTunnel(intent: Intent) {
        val host = intent.getStringExtra(EXTRA_HOST).orEmpty()
        val port = intent.getIntExtra(EXTRA_PORT, 1701)
        val user = intent.getStringExtra(EXTRA_USER).orEmpty()
        val pass = intent.getStringExtra(EXTRA_PASS).orEmpty()
        startForeground(NOTIF_ID, notification("جارٍ الاتصال الآمن…"))
        worker?.interrupt()
        worker = Thread({
            try {
                AppLog.i("l2tp", "حل الدومين $host")
                val address = InetAddress.getByName(host)
                AppLog.i("l2tp", "العنوان ${address.hostAddress}:$port")
                val l2tp = L2tpClient(address, port, user, pass)
                l2tp.protect { protect(it) }
                l2tp.connectUdp()
                val ip = l2tp.handshake()
                val builder = Builder()
                    .setSession("Match L2TP")
                    .setMtu(1400)
                    .addAddress(ip, 32)
                    .addRoute("0.0.0.0", 0)
                    .addDnsServer("1.1.1.1")
                    .addDnsServer("8.8.8.8")
                if (Build.VERSION.SDK_INT >= 29) {
                    builder.setBlocking(true)
                    builder.setMetered(false)
                }
                val pfd = builder.establish()
                    ?: error("رفض النظام إنشاء واجهة النفق")
                tun = pfd
                client = l2tp
                l2tp.protect { protect(it) }
                val input = FileInputStream(pfd.fileDescriptor)
                val output = FileOutputStream(pfd.fileDescriptor)
                l2tp.attachTun(output)
                SecureSession.markConnected(host, ip, user)
                HotspotSession.markLoggedIn(host, "l2tp://$host", user)
                WifiNetwork.unbindProcess(this)
                SecureLink.complete(Result.success(ip))
                startForeground(NOTIF_ID, notification("اتصال آمن: $ip"))
                Thread({
                    try {
                        Thread.sleep(700)
                    } catch (_: InterruptedException) {
                        // نبلّغ أندرويد حتى لو قُوطع الانتظار
                    }
                    CaptivePortalAck.notifyInternetReady(this, throughVpn = true)
                }, "l2tp-captive").start()
                l2tp.pump(input, output)
            } catch (e: Exception) {
                AppLog.e("l2tp", "فشل النفق", e)
                SecureSession.markDisconnected()
                SecureLink.complete(Result.failure(e))
                stopTunnel()
                stopSelf()
            }
        }, "match-l2tp").apply { start() }
    }

    private fun stopTunnel() {
        client?.close()
        client = null
        runCatching { tun?.close() }
        tun = null
        SecureSession.markDisconnected()
        worker = null
    }

    private fun notification(text: String) = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_home)
        .setContentTitle("Match")
        .setContentText(text)
        .setOngoing(true)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, HomeActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        .build()
        .also { ensureChannel() }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "اتصال آمن", NotificationManager.IMPORTANCE_LOW),
        )
    }

    companion object {
        const val ACTION_CONNECT = "live.zerolag.match.calltest.secure.CONNECT"
        const val ACTION_DISCONNECT = "live.zerolag.match.calltest.secure.DISCONNECT"
        const val EXTRA_HOST = "host"
        const val EXTRA_PORT = "port"
        const val EXTRA_USER = "user"
        const val EXTRA_PASS = "pass"
        private const val CHANNEL = "match_l2tp"
        private const val NOTIF_ID = 42
    }
}
