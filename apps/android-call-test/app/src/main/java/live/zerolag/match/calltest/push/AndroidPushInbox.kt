package live.zerolag.match.calltest.push

import android.content.Context
import android.os.Handler
import android.os.Looper
import live.zerolag.match.calltest.Prefs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** جلب إشعارات إدارة الصفحة وعرضها محلياً */
object AndroidPushInbox {
    private const val INTERVAL_MS = 60_000L
    private var handler: Handler? = null
    private lateinit var app: Context
    private val ticker = object : Runnable {
        override fun run() {
            Thread({ poll() }, "android-push").start()
            handler?.postDelayed(this, INTERVAL_MS)
        }
    }

    fun start(context: Context) {
        app = context.applicationContext
        if (handler == null) {
            handler = Handler(Looper.getMainLooper())
            handler?.post(ticker)
        } else {
            Thread({ poll() }, "android-push").start()
        }
    }

    private fun poll() {
        val prefs = Prefs(app)
        val base = prefs.lastApiBase
        if (base.isBlank()) return
        val api = AndroidPushApi(base)
        val device = prefs.androidDeviceId
        val ver = runCatching {
            app.packageManager.getPackageInfo(app.packageName, 0).versionName
        }.getOrDefault("")
        runCatching { api.register(device, ver.orEmpty()) }
        if (prefs.lastPushAt.isBlank()) {
            prefs.lastPushAt = nowIso()
            return
        }
        val items = runCatching { api.pending(device, prefs.lastPushAt) }.getOrDefault(emptyList())
        if (items.isEmpty()) return
        items.forEach { item ->
            AndroidPushNotice.show(
                app,
                7300 + (item.id.hashCode() and 0xffff),
                item.title,
                item.body,
            )
        }
        val last = items.last().createdAt.ifBlank { nowIso() }
        prefs.lastPushAt = last
        runCatching { api.ack(device, last) }
    }

    private fun nowIso(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }
}
