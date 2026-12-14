package live.zerolag.match.calltest.secure

import android.content.Context
import android.content.Intent
import android.net.VpnService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** واجهة تشغيل نفق L2TP من شاشة الدخول */
object SecureLink {
    const val VPN_PREPARE_REQ = 4101
    private const val TIMEOUT_MS = 28_000L

    @Volatile
    private var pending: CompletableDeferred<Result<String>>? = null

    fun prepareIntent(context: Context): Intent? = VpnService.prepare(context)

    suspend fun connect(
        context: Context,
        settings: L2tpSettings,
        username: String,
        password: String,
    ): Result<String> = withContext(Dispatchers.Main) {
        pending?.cancel()
        val wait = CompletableDeferred<Result<String>>()
        pending = wait
        context.startService(
            Intent(context, L2tpVpnService::class.java).apply {
                action = L2tpVpnService.ACTION_CONNECT
                putExtra(L2tpVpnService.EXTRA_HOST, settings.host)
                putExtra(L2tpVpnService.EXTRA_PORT, settings.port)
                putExtra(L2tpVpnService.EXTRA_USER, username)
                putExtra(L2tpVpnService.EXTRA_PASS, password)
            },
        )
        runCatching {
            withTimeout(TIMEOUT_MS) { wait.await() }
        }.getOrElse {
            pending = null
            disconnect(context)
            Result.failure(IllegalStateException("انتهت مهلة الاتصال الآمن"))
        }
    }

    fun disconnect(context: Context) {
        context.startService(
            Intent(context, L2tpVpnService::class.java).setAction(L2tpVpnService.ACTION_DISCONNECT),
        )
    }

    internal fun complete(result: Result<String>) {
        pending?.complete(result)
        pending = null
    }
}
