package live.zerolag.match.calltest.ui.login

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import live.zerolag.match.calltest.AppPermissions
import live.zerolag.match.calltest.Prefs
import live.zerolag.match.calltest.content.LoginContentBundle
import live.zerolag.match.calltest.content.PublicLoginApi
import live.zerolag.match.calltest.databinding.ActivityHotspotLoginBinding
import live.zerolag.match.calltest.hotspot.CaptivePortalAck
import live.zerolag.match.calltest.hotspot.HotBlocker
import live.zerolag.match.calltest.hotspot.HotspotSession
import live.zerolag.match.calltest.hotspot.HotspotSessionClient
import live.zerolag.match.calltest.hotspot.MatchNetworkProbe
import live.zerolag.match.calltest.hotspot.MikroTikLoginContext
import live.zerolag.match.calltest.hotspot.NetworkMonitor
import live.zerolag.match.calltest.secure.L2tpSettings
import live.zerolag.match.calltest.secure.SecureLink
import live.zerolag.match.calltest.status.SessionNotify
import live.zerolag.match.calltest.ui.RtlActivity
import live.zerolag.match.calltest.ui.status.HomeActivity

/** شاشة الدخول — تركيب الأدوار فقط */
class HotspotLoginActivity : RtlActivity() {
    internal lateinit var binding: ActivityHotspotLoginBinding
    internal lateinit var prefs: Prefs
    internal lateinit var blocker: HotBlocker
    internal val sessionClient = HotspotSessionClient()
    internal val networkProbe = MatchNetworkProbe()
    internal val handler = Handler(Looper.getMainLooper())
    internal var gatewayBase: String = ""
    internal var gatewayLoginUrl: String = ""
    internal var api: PublicLoginApi? = null
    internal var content: LoginContentBundle = LoginContentBundle()
    internal var guestMode = false
    internal var pendingSecure: Triple<String, String, L2tpSettings>? = null
    internal var loginCtx: MikroTikLoginContext? = null
    internal var goingHome = false
    internal val blockTicker = object : Runnable {
        override fun run() {
            LoginFormUi.refreshBlock(this@HotspotLoginActivity)
            if (blocker.isBlocked()) handler.postDelayed(this, 1000)
        }
    }

    private var networkMonitor: NetworkMonitor? = null
    private var bootJob: Job? = null
    private var probing = false
    private val wifiTicker = object : Runnable {
        override fun run() {
            LoginPageContent.refreshNetworkBar(this@HotspotLoginActivity)
            handler.postDelayed(this, 2000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHotspotLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = Prefs(this)
        blocker = HotBlocker(prefs)
        binding.btnHotspotLogin.setOnClickListener { LoginSubmit.fromForm(this) }
        binding.btnRetryGateway.setOnClickListener { boot() }
        binding.btnRetryOffline.setOnClickListener { boot() }
        binding.guestLoginLink.setOnClickListener { LoginFormUi.toggleGuest(this) }
        binding.checkBlockUpdates.isChecked = prefs.blockUpdates
        binding.checkSecureLink.isChecked = prefs.secureLink
        LoginFormUi.bind(this)
        prefs.purgeExpiredCards()
        SessionNotify.sync(this)
        binding.cardLayout.setEndIconOnClickListener { LoginCardPicker.show(this) }
        LoginPageContent.bindFooter(this)
        CaptivePortalAck.capture(intent)
        AppPermissions.requestWifiIdentity(this)
        networkMonitor = NetworkMonitor(this) { boot() }
        networkMonitor?.start()
        handler.post(wifiTicker)
        boot()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        CaptivePortalAck.capture(intent)
        boot()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        LoginPageContent.refreshNetworkBar(this)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != SecureLink.VPN_PREPARE_REQ) return
        LoginSubmit.onVpnPrepared(this, resultCode == RESULT_OK)
    }

    override fun onDestroy() {
        networkMonitor?.stop()
        networkMonitor = null
        bootJob?.cancel()
        handler.removeCallbacks(blockTicker)
        handler.removeCallbacks(wifiTicker)
        super.onDestroy()
    }

    internal fun boot() {
        if (isFinishing || goingHome || probing) return
        probing = true
        bootJob?.cancel()
        LoginBoot.prepareBootUi(this)
        bootJob = lifecycleScope.launch {
            try {
                LoginBoot.run(this@HotspotLoginActivity)
            } finally {
                probing = false
            }
        }
    }

    internal fun goHome() {
        if (goingHome || isFinishing) return
        goingHome = true
        CaptivePortalAck.notifyInternetReady(this)
        val user = listOf(
            HotspotSession.username,
            prefs.hotspotUsername,
            binding.inputCard.text?.toString()?.trim().orEmpty(),
        ).firstOrNull { it.isNotBlank() }.orEmpty()
        startActivity(Intent(this, HomeActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(HomeActivity.EXTRA_USERNAME, user)
        })
        finish()
    }

    @Suppress("DEPRECATION")
    internal fun startVpnPrepare(prepare: Intent) {
        startActivityForResult(prepare, SecureLink.VPN_PREPARE_REQ)
    }
}
