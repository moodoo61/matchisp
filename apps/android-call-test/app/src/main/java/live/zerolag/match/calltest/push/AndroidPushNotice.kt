package live.zerolag.match.calltest.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.ui.login.HotspotLoginActivity
import live.zerolag.match.calltest.ui.status.HomeActivity

/** عرض إشعار محلي لقناة Match — الضغط يفتح التطبيق */
object AndroidPushNotice {
    const val CHANNEL = "match_admin_push"

    fun show(
        context: Context,
        id: Int,
        title: String,
        body: String,
        openHome: Boolean = false,
    ) {
        val app = context.applicationContext
        ensureChannel(app)
        val target = if (openHome) HomeActivity::class.java else HotspotLoginActivity::class.java
        val open = PendingIntent.getActivity(
            app,
            id,
            Intent(app, target).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_home)
            .setContentTitle(title.ifBlank { "Match" })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setColor(0xFF0EA5E9.toInt())
            .setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        app.getSystemService(NotificationManager::class.java).notify(id, n)
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "إشعارات Match", NotificationManager.IMPORTANCE_DEFAULT),
        )
    }
}
