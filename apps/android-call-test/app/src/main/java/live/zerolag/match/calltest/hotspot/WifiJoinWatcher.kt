package live.zerolag.match.calltest.hotspot

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.runBlocking
import live.zerolag.match.calltest.Prefs
import live.zerolag.match.calltest.log.AppLog
import live.zerolag.match.calltest.push.NetworkEventNotify
import live.zerolag.match.calltest.status.SessionNotify

/**
 * اتصال واي فاي بشبكة Match: ترحيب أو استعادة بكوكي الراوتر مرة واحدة.
 * لا يفتح الشاشات ولا يعيد إرسال كلمة المرور.
 */
object WifiJoinWatcher {
    private const val PI_CODE = 7101

    @Volatile private var started = false
    private val main = Handler(Looper.getMainLooper())
    private val joinLock = Any()

    fun start(context: Context) {
        val app = context.applicationContext
        if (started) return
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        var pending: Runnable? = null
        fun debounce(delayMs: Long, block: () -> Unit) {
            pending?.let { main.removeCallbacks(it) }
            val run = Runnable { block() }
            pending = run
            main.postDelayed(run, delayMs)
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) {
                debounce(900) {
                    if (WifiNetwork.find(app) != null) return@debounce
                    MatchPresence.onMatch = false
                    RememberGate.onWifiLost(app)
                    NetworkEventNotify.onWifiLost(app)
                    SessionNotify.sync(app)
                }
            }

            override fun onAvailable(network: Network) {
                debounce(700) {
                    Thread({ handleJoin(app) }, "wifi-join").start()
                }
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }

        val intent = Intent(app, WifiJoinReceiver::class.java)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val pi = PendingIntent.getBroadcast(app, PI_CODE, intent, flags)
        runCatching { cm.registerNetworkCallback(WifiNetwork.request(), pi) }

        started = true
        AppLog.i("wifi", "مراقبة الواي فاي جاهزة")
        Thread({ handleJoin(app) }, "wifi-join").start()
    }

    fun onBroadcast(context: Context) {
        val app = context.applicationContext
        start(app)
        Thread({ handleJoin(app) }, "wifi-join").start()
    }

    private fun handleJoin(app: Context) = synchronized(joinLock) {
        val wifi = WifiNetwork.find(app) ?: return
        HotspotHttp.bind(wifi)
        val first = runCatching {
            runBlocking { MatchNetworkProbe().probe(app, bindProcess = false) }
        }.getOrNull()
        if (first !is MatchNetworkState.OnMatchNetwork) {
            MatchPresence.onMatch = false
            SessionNotify.sync(app)
            return
        }
        if (RememberGate.held) {
            MatchPresence.onMatch = first.loggedIn
            if (first.loggedIn) mark(app, first)
            SessionNotify.sync(app)
            return
        }
        val prefs = Prefs(app)
        val gateway = first.gateway.gateway
        var state = first
        val canRestore = !first.loggedIn &&
            prefs.rememberHotspot &&
            HotspotCookies.has() &&
            !RememberGate.alreadyTried(app, gateway)
        if (canRestore) {
            RememberGate.markTried(app, gateway)
            runCatching { HotspotHttp.getUtf8(first.gateway.loginUrl) }
            state = runCatching {
                runBlocking { MatchNetworkProbe().probe(app, bindProcess = false) }
            }.getOrNull() ?: first
        }
        if (state !is MatchNetworkState.OnMatchNetwork) {
            MatchPresence.onMatch = false
            SessionNotify.sync(app)
            return
        }
        MatchPresence.onMatch = true
        if (state.loggedIn) mark(app, state)
        SessionNotify.sync(app)
        if (canRestore && state.loggedIn) {
            NetworkEventNotify.onRemembered(app, gateway)
        } else if (!state.loggedIn) {
            NetworkEventNotify.onJoinedMatch(app, state.config?.name, gateway)
        }
    }

    private fun mark(app: Context, state: MatchNetworkState.OnMatchNetwork) {
        HotspotSession.markLoggedIn(
            state.gateway.gateway,
            state.gateway.baseUrl,
            state.username?.takeIf { it.isNotBlank() } ?: Prefs(app).hotspotUsername,
        )
    }
}
