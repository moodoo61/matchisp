package live.zerolag.match.calltest.status

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import live.zerolag.match.calltest.Prefs
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.ui.status.HomeActivity

/** شريط معلومات مثبت في درج الإشعارات */
class SessionNotifyService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            val prefs = Prefs(this@SessionNotifyService)
            if (!prefs.notifyBarEnabled ||
                !live.zerolag.match.calltest.hotspot.MatchPresence.onMatch
            ) {
                stopSelf()
                return
            }
            SessionLive.tick()
            notifyBar()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        ServiceCompat.startForeground(
            this,
            NOTIF_ID,
            buildNotification(),
            if (Build.VERSION.SDK_INT >= 34) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            },
        )
        handler.post(ticker)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Prefs(this).notifyBarEnabled ||
            !live.zerolag.match.calltest.hotspot.MatchPresence.onMatch
        ) {
            stopSelf()
            return START_NOT_STICKY
        }
        notifyBar()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        super.onDestroy()
    }

    private fun notifyBar() {
        val mgr = getSystemService(NotificationManager::class.java)
        mgr.notify(NOTIF_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val prefs = Prefs(this)
        val bar = NotifyBarBinder.bind(this, prefs)
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_home)
            .setColor(0xFF0EA5E9.toInt())
            .setCustomContentView(bar)
            .setCustomBigContentView(bar)
            .setCustomHeadsUpContentView(bar)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(open)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "شريط المعلومات", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            },
        )
    }

    companion object {
        const val CHANNEL = "match_session_bar"
        const val NOTIF_ID = 7201
    }
}
