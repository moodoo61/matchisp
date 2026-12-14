package live.zerolag.match.calltest.status

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import live.zerolag.match.calltest.Prefs

/** تشغيل وإيقاف شريط معلومات الجلسة في الإشعارات */
object SessionNotify {
    const val PERM_REQ = 4301

    fun sync(context: Context) {
        val prefs = Prefs(context)
        val onMatch = live.zerolag.match.calltest.hotspot.MatchPresence.onMatch
        if (prefs.notifyBarEnabled && onMatch) start(context) else stop(context)
    }

    fun requestAndStart(activity: Activity) {
        Prefs(activity).notifyBarEnabled = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                activity,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                PERM_REQ,
            )
            Toast.makeText(activity, "يلزم السماح بالإشعارات لعرض الشريط", Toast.LENGTH_SHORT).show()
            return
        }
        start(activity)
    }

    fun start(context: Context) {
        val app = context.applicationContext
        val intent = Intent(app, SessionNotifyService::class.java)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                app.startForegroundService(intent)
            } else {
                app.startService(intent)
            }
        }
    }

    fun stop(context: Context) {
        context.applicationContext.stopService(
            Intent(context.applicationContext, SessionNotifyService::class.java),
        )
    }
}
